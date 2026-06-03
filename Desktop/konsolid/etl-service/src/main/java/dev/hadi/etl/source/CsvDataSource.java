package dev.hadi.etl.source;

import dev.hadi.etl.model.MetricRecord;
import dev.hadi.etl.transform.ValueNormalizer;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Source #2 — reads an exported {@code .csv} drop (e.g. from a partner system).
 *
 * <p>Field mapping handled here: the export header is {@code Datum;Benutzer;Kennzahl;Wert}
 * (German, semicolon-delimited, German number/date formats). Everything is normalized
 * via {@link ValueNormalizer}.
 *
 * <p>The file for a given day is expected at {@code <input-dir>/usage-YYYY-MM-DD.csv}.
 */
@Component
public class CsvDataSource implements DataSource {

    private static final Logger log = LoggerFactory.getLogger(CsvDataSource.class);

    private final ValueNormalizer normalizer;
    private final Path inputDir;

    public CsvDataSource(ValueNormalizer normalizer,
                         @Value("${etl.csv.input-dir:./data/in}") String inputDir) {
        this.normalizer = normalizer;
        this.inputDir = Path.of(inputDir);
    }

    @Override
    public String name() {
        return "csv";
    }

    @Override
    public List<MetricRecord> extract(LocalDate day) {
        Path file = inputDir.resolve("usage-" + day + ".csv");
        if (!Files.exists(file)) {
            log.warn("No CSV drop found for {} at {} — treating as empty", day, file);
            return List.of();
        }

        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setDelimiter(';')
                .setHeader()
                .setSkipHeaderRecord(true)
                .setTrim(true)
                .build();

        List<MetricRecord> out = new ArrayList<>();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8);
             CSVParser parser = format.parse(reader)) {
            for (CSVRecord row : parser) {
                out.add(new MetricRecord(
                        normalizer.parseDate(row.get("Datum")),
                        row.get("Benutzer"),
                        row.get("Kennzahl"),
                        normalizer.parseNumber(row.get("Wert")),
                        name()
                ));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed reading CSV source " + file, e);
        }
        log.info("CSV source produced {} records for {}", out.size(), day);
        return out;
    }
}
