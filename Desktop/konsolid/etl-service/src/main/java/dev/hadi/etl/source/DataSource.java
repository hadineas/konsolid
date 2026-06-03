package dev.hadi.etl.source;

import dev.hadi.etl.model.MetricRecord;

import java.time.LocalDate;
import java.util.List;

/**
 * Adapter interface — the contract every input connector implements.
 *
 * <p>This is the seam that keeps the pipeline open for extension: adding a fourth
 * source (Kafka, S3, another API) means writing one more implementation, with no
 * change to the orchestrator. Each implementation is responsible for its own
 * extract + transform; it returns already-normalized {@link MetricRecord}s.
 */
public interface DataSource {

    /** Short identifier of this source, e.g. {@code sql}, {@code csv}, {@code rest}. */
    String name();

    /**
     * Extract the raw rows for {@code day} and map them onto the internal model.
     *
     * <p>Implementations must not throw for an empty result — return an empty list.
     * A thrown exception signals the source is genuinely unavailable (e.g. the REST
     * API is down at 06:00) and the orchestrator decides how to degrade.
     *
     * @param day the business day to extract metrics for
     * @return normalized records (possibly empty), never {@code null}
     */
    List<MetricRecord> extract(LocalDate day);
}
