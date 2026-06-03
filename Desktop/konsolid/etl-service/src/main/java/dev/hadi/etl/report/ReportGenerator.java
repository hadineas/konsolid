package dev.hadi.etl.report;

import dev.hadi.etl.load.MetricRepository;
import dev.hadi.etl.model.MetricRecord;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the daily "system utilization" report as a CSV file.
 *
 * <p>Rows are aggregated per (user, metric) so the report answers "how heavily is the
 * system being used" rather than dumping raw events. The file is written to
 * {@code <output-dir>/report-YYYY-MM-DD.csv} and the path is returned so callers
 * (the REST endpoint) can stream it.
 */
@Component
public class ReportGenerator {

    private static final Logger log = LoggerFactory.getLogger(ReportGenerator.class);

    private final MetricRepository repository;
    private final Path outputDir;

    public ReportGenerator(MetricRepository repository,
                           @Value("${etl.report.output-dir:./data/out}") String outputDir) {
        this.repository = repository;
        this.outputDir = Path.of(outputDir);
    }

    /** Build (or rebuild) the report for {@code day}; returns the written file path. */
    public Path generate(LocalDate day) {
        List<MetricRecord> rows = repository.findByDay(day);

        // Aggregate: sum values per (user, metric) across all sources.
        Map<String, BigDecimal> totals = new LinkedHashMap<>();
        Map<String, String> users = new LinkedHashMap<>();
        Map<String, String> metrics = new LinkedHashMap<>();
        for (MetricRecord r : rows) {
            String key = r.userId() + "|" + r.metricName();
            totals.merge(key, r.value(), BigDecimal::add);
            users.putIfAbsent(key, r.userId());
            metrics.putIfAbsent(key, r.metricName());
        }

        Path file = locate(day);
        try {
            Files.createDirectories(outputDir);
            try (var writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8);
                 CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                         .setHeader("day", "user_id", "metric_name", "total_value")
                         .build())) {
                for (String key : totals.keySet()) {
                    printer.printRecord(day, users.get(key), metrics.get(key),
                            totals.get(key).toPlainString());
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed writing report " + file, e);
        }
        log.info("Wrote report for {} ({} aggregated rows) to {}", day, totals.size(), file);
        return file;
    }

    /** The deterministic location of a day's report (whether or not it exists yet). */
    public Path locate(LocalDate day) {
        return outputDir.resolve("report-" + day + ".csv");
    }
}
