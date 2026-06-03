package dev.hadi.etl.job;

import dev.hadi.etl.load.MetricRepository;
import dev.hadi.etl.model.MetricRecord;
import dev.hadi.etl.report.ReportGenerator;
import dev.hadi.etl.source.DataSource;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Orchestrates the full Extract → Transform → Load → Report run for one day.
 *
 * <p>Resilience: each source is extracted independently. If one source fails (e.g. the
 * REST API is down at 06:00), the others still load and the run is reported as
 * <i>partial</i> rather than aborting entirely — a deliberate operational choice for a
 * daily utilization report where stale-but-present beats absent.
 *
 * <p>Triggering: a Spring {@code @Scheduled} cron fires the daily run. The same
 * {@link #runFor(LocalDate)} method is also exposed via the admin REST endpoint so an
 * external systemd timer / OS cron can trigger it, and so re-runs are trivial.
 */
@Service
public class EtlJob {

    private static final Logger log = LoggerFactory.getLogger(EtlJob.class);

    private final List<DataSource> sources;
    private final MetricRepository repository;
    private final ReportGenerator reportGenerator;
    private final MeterRegistry meters;

    public EtlJob(List<DataSource> sources,
                  MetricRepository repository,
                  ReportGenerator reportGenerator,
                  MeterRegistry meters) {
        this.sources = sources;
        this.repository = repository;
        this.reportGenerator = reportGenerator;
        this.meters = meters;
    }

    /**
     * Daily trigger. Default {@code 0 0 6 * * *} = 06:00 every day; override via
     * {@code etl.schedule.cron}. Set to {@code -} to disable Spring scheduling entirely
     * and rely solely on an external systemd timer / cron hitting the admin endpoint.
     */
    @Scheduled(cron = "${etl.schedule.cron:0 0 6 * * *}", zone = "${etl.schedule.zone:UTC}")
    public void scheduledRun() {
        runFor(LocalDate.now());
    }

    /** Run the pipeline for an arbitrary day. Returns a summary of what happened. */
    public EtlResult runFor(LocalDate day) {
        log.info("=== ETL run starting for {} ===", day);
        long start = System.nanoTime();

        List<MetricRecord> consolidated = new ArrayList<>();
        List<String> failedSources = new ArrayList<>();

        for (DataSource source : sources) {
            try {
                List<MetricRecord> extracted = source.extract(day);
                consolidated.addAll(extracted);
                meters.counter("etl.records.extracted", "source", source.name())
                        .increment(extracted.size());
                log.info("Source '{}' contributed {} records", source.name(), extracted.size());
            } catch (Exception e) {
                failedSources.add(source.name());
                meters.counter("etl.source.failures", "source", source.name()).increment();
                log.error("Source '{}' failed for {} — continuing with remaining sources",
                        source.name(), day, e);
            }
        }

        int written = repository.upsertAll(consolidated);
        Path report = reportGenerator.generate(day);

        double seconds = (System.nanoTime() - start) / 1_000_000_000.0;
        meters.counter("etl.runs.total").increment();
        if (!failedSources.isEmpty()) {
            meters.counter("etl.runs.partial").increment();
        }

        EtlResult result = new EtlResult(day, consolidated.size(), written, report.toString(),
                failedSources, seconds);
        log.info("=== ETL run finished: {} ===", result);
        return result;
    }

    /** Summary of one ETL run, returned by the admin endpoint. */
    public record EtlResult(
            LocalDate day,
            int extracted,
            int written,
            String reportPath,
            List<String> failedSources,
            double durationSeconds
    ) {}
}
