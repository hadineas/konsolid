package dev.hadi.etl.load;

import dev.hadi.etl.model.MetricRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

/**
 * The "Load" stage — writes consolidated records into PostgreSQL.
 *
 * <p>Writes are <b>idempotent</b>: the table has a unique constraint on
 * {@code (day, user_id, metric_name)} and we {@code ON CONFLICT ... DO UPDATE}. Running
 * the daily job twice (a retry, a manual re-run) therefore overwrites rather than
 * duplicates — a hard requirement for any scheduled pipeline.
 */
@Repository
public class MetricRepository {

    private final JdbcTemplate jdbc;

    public MetricRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public int upsertAll(List<MetricRecord> records) {
        if (records.isEmpty()) {
            return 0;
        }
        int[] results = jdbc.batchUpdate(
                """
                INSERT INTO consolidated_metric (day, user_id, metric_name, value, source)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (day, user_id, metric_name)
                DO UPDATE SET value  = EXCLUDED.value,
                              source = EXCLUDED.source
                """,
                records,
                records.size(),
                (ps, r) -> {
                    ps.setDate(1, Date.valueOf(r.day()));
                    ps.setString(2, r.userId());
                    ps.setString(3, r.metricName());
                    ps.setBigDecimal(4, r.value());
                    ps.setString(5, r.source());
                });
        int total = 0;
        for (int[] batch : results) {
            for (int n : batch) {
                // Statement.SUCCESS_NO_INFO (-2) is returned by some drivers; count it as 1.
                total += (n < 0) ? 1 : n;
            }
        }
        return total;
    }

    /** Read the consolidated rows for a day back out, e.g. to build the report. */
    public List<MetricRecord> findByDay(LocalDate day) {
        return jdbc.query(
                """
                SELECT day, user_id, metric_name, value, source
                FROM consolidated_metric
                WHERE day = ?
                ORDER BY user_id, metric_name
                """,
                (rs, rowNum) -> new MetricRecord(
                        rs.getDate("day").toLocalDate(),
                        rs.getString("user_id"),
                        rs.getString("metric_name"),
                        rs.getBigDecimal("value"),
                        rs.getString("source")),
                day);
    }
}
