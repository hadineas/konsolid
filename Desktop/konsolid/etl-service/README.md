# ETL Service — daily metrics consolidation

A Java / Spring Boot **ETL pipeline** that extracts business metrics from three
differently-shaped sources (**PostgreSQL**, **CSV**, **REST**), transforms them onto one
common model, loads them back into PostgreSQL **idempotently**, and emits a daily
**system-utilization report** as CSV. The run is scheduled (Spring `@Scheduled`) and can
also be triggered by an external **systemd timer** or **cron**.

```
 ┌────────────┐   ┌────────────┐   ┌────────────┐
 │ PostgreSQL │   │   CSV drop │   │  REST API  │   (3 messy sources)
 └─────┬──────┘   └─────┬──────┘   └─────┬──────┘
       │  SqlDataSource │ CsvDataSource  │ RestDataSource     ← Extract + per-source map
       └────────────────┴───────┬────────┘
                                 ▼
                      MetricRecord (one model)               ← Transform / normalize
                                 │
                    MetricRepository.upsertAll               ← Load (idempotent upsert)
                                 │
                  ┌──────────────┴───────────────┐
                  ▼                               ▼
        consolidated_metric (PG)        report-YYYY-MM-DD.csv  ← Report
```

## Layout

| Path | Role |
|------|------|
| `source/DataSource.java` | Adapter interface — one contract per input |
| `source/{Sql,Csv,Rest}DataSource.java` | The three connectors (Extract + field mapping) |
| `transform/ValueNormalizer.java` | Format unification (ISO vs German dates/numbers) |
| `model/MetricRecord.java` | The single internal model every source maps onto |
| `load/MetricRepository.java` | Idempotent `ON CONFLICT` upsert into PostgreSQL |
| `report/ReportGenerator.java` | Aggregates a day into a CSV report |
| `report/ReportController.java` | `GET /reports/latest`, `POST /reports/run` |
| `job/EtlJob.java` | Orchestrator + `@Scheduled` daily trigger |
| `ops/` | systemd unit, systemd timer, cron, for the Linux/DevOps layer |

## Run it

### Option A — Docker (no local toolchain needed)

The build image bundles Maven + JDK 21, so you only need Docker:

```bash
cd etl-service
docker compose up --build
# trigger a run for the bundled sample day:
curl -X POST "http://localhost:8080/reports/run?day=2026-06-01"
# fetch the report:
curl "http://localhost:8080/reports/latest?day=2026-06-01"
```

### Option B — local

Requires **JDK 21** and **Maven** (your machine currently has JDK 11 — install 21 first,
e.g. `sdk install java 21-tem`, or just use Docker). Then:

```bash
# start a Postgres
docker run -d --name pg -e POSTGRES_DB=metrics -e POSTGRES_USER=metrics \
  -e POSTGRES_PASSWORD=metrics -p 5432:5432 postgres:16-alpine

mvn spring-boot:run
```

## HTTP API

| Method | Path | Purpose |
|--------|------|---------|
| `POST` | `/reports/run?day=YYYY-MM-DD` | Trigger the ETL run for a day (defaults to today) |
| `GET`  | `/reports/latest?day=YYYY-MM-DD` | Download the CSV report for a day |
| `GET`  | `/actuator/health` | Health check |
| `GET`  | `/actuator/prometheus` | Metrics for Prometheus/Grafana |

## Scheduling — three ways (pick one)

1. **Spring `@Scheduled`** (default): `ETL_CRON=0 0 6 * * *` runs in-process at 06:00.
2. **systemd timer**: set `ETL_CRON=-` to disable the in-app scheduler, then install the
   units in `ops/` — `etl-trigger.timer` fires `etl-trigger.service` daily.
3. **cron**: `ops/etl.cron` → `/etc/cron.d/etl-service`.

```bash
sudo cp ops/etl-service.service ops/etl-trigger.service ops/etl-trigger.timer /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now etl-service.service etl-trigger.timer
journalctl -u etl-service -f
```

## Idempotency

`consolidated_metric` has `UNIQUE (day, user_id, metric_name)` and the load does
`ON CONFLICT ... DO UPDATE`. Re-running the same day overwrites instead of duplicating —
safe for retries and manual re-runs.

## Configuration (env vars)

| Var | Default | Meaning |
|-----|---------|---------|
| `DB_URL` / `DB_USER` / `DB_PASSWORD` | local Postgres | datasource |
| `ETL_CRON` | `0 0 6 * * *` | Spring schedule; `-` disables it |
| `ETL_ZONE` | `UTC` | schedule time zone |
| `ETL_CSV_IN` | `./data/in` | where `usage-YYYY-MM-DD.csv` drops land |
| `ETL_REPORT_OUT` | `./data/out` | where reports are written |
| `ETL_REST_URL` / `ETL_REST_PATH` | `http://localhost:8081` / `/api/metrics` | REST source |

## Source formats (what the connectors normalize)

- **SQL** (`raw_usage`): columns `uid, metric, amount, event_date`.
- **CSV** (`usage-YYYY-MM-DD.csv`, semicolon, German): header `Datum;Benutzer;Kennzahl;Wert`,
  e.g. `01.06.2026;alice;requests;1.234,50`.
- **REST** (`GET /api/metrics?date=YYYY-MM-DD`): JSON array of
  `{ "date", "userId", "metricName", "value" }`.
