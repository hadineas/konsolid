package dev.hadi.etl.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * The single internal model every source is mapped onto.
 *
 * <p>This is the "common format" the brief asks for: regardless of whether a row
 * arrived as {@code user_id}/{@code userId}/{@code UID} or with German-formatted
 * numbers and dates, by the time it becomes a {@code MetricRecord} it is normalized.
 *
 * @param day        the day the metric belongs to (normalized to ISO {@link LocalDate})
 * @param userId     the user the metric belongs to
 * @param metricName logical metric name, e.g. {@code requests}, {@code cpu_seconds}
 * @param value      the metric value, normalized to a {@link BigDecimal} with a '.' decimal
 * @param source     which connector produced the row ({@code sql}, {@code csv}, {@code rest})
 */
public record MetricRecord(
        LocalDate day,
        String userId,
        String metricName,
        BigDecimal value,
        String source
) {
    public MetricRecord {
        Objects.requireNonNull(day, "day");
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(metricName, "metricName");
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(source, "source");
        userId = userId.trim();
        metricName = metricName.trim().toLowerCase();
        source = source.trim().toLowerCase();
    }

    /** Business key used for idempotent upserts: one value per (day, user, metric). */
    public String businessKey() {
        return day + "|" + userId + "|" + metricName;
    }
}
