package dev.hadi.etl.source;

import dev.hadi.etl.model.MetricRecord;
import dev.hadi.etl.transform.ValueNormalizer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Source #1 — reads raw metrics straight out of an operational PostgreSQL table.
 *
 * <p>Field mapping handled here: the legacy table uses {@code uid} / {@code event_date}
 * / {@code metric} / {@code amount}, which are mapped onto the internal model.
 */
@Component
public class SqlDataSource implements DataSource {

    private final JdbcTemplate jdbc;
    private final ValueNormalizer normalizer;

    public SqlDataSource(JdbcTemplate jdbc, ValueNormalizer normalizer) {
        this.jdbc = jdbc;
        this.normalizer = normalizer;
    }

    @Override
    public String name() {
        return "sql";
    }

    @Override
    public List<MetricRecord> extract(LocalDate day) {
        // The raw_usage table is the "messy" operational source we read from.
        return jdbc.query(
                """
                SELECT uid, metric, amount
                FROM raw_usage
                WHERE event_date = ?
                """,
                (rs, rowNum) -> new MetricRecord(
                        day,
                        rs.getString("uid"),
                        rs.getString("metric"),
                        // amount arrives as a clean NUMERIC here, but route it through the
                        // normalizer anyway so every source shares one code path.
                        normalizer.parseNumber(rs.getBigDecimal("amount") == null
                                ? "0"
                                : rs.getBigDecimal("amount").toPlainString()),
                        name()
                ),
                day
        );
    }
}
