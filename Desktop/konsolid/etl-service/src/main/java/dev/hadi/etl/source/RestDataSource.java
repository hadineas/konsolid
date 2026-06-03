package dev.hadi.etl.source;

import dev.hadi.etl.model.MetricRecord;
import dev.hadi.etl.transform.ValueNormalizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Source #3 — pulls metrics from an external JSON REST API.
 *
 * <p>Field mapping handled here: the API returns camelCase JSON
 * ({@code userId}, {@code metricName}, {@code value}, {@code date}), which is mapped
 * onto the internal model. Jackson (via {@link RestClient}) deserializes the body.
 */
@Component
public class RestDataSource implements DataSource {

    private static final Logger log = LoggerFactory.getLogger(RestDataSource.class);

    private final RestClient restClient;
    private final ValueNormalizer normalizer;
    private final String path;

    public RestDataSource(RestClient.Builder builder,
                          ValueNormalizer normalizer,
                          @Value("${etl.rest.base-url:http://localhost:8081}") String baseUrl,
                          @Value("${etl.rest.path:/api/metrics}") String path) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.normalizer = normalizer;
        this.path = path;
    }

    @Override
    public String name() {
        return "rest";
    }

    @Override
    public List<MetricRecord> extract(LocalDate day) {
        // Each element is a loosely-typed JSON object; we read fields defensively
        // because external APIs love to send numbers as strings.
        List<Map<String, Object>> rows = restClient.get()
                .uri(uriBuilder -> uriBuilder.path(path).queryParam("date", day).build())
                .retrieve()
                .body(new org.springframework.core.ParameterizedTypeReference<>() {});

        if (rows == null || rows.isEmpty()) {
            log.info("REST source returned no rows for {}", day);
            return List.of();
        }

        return rows.stream()
                .map(row -> new MetricRecord(
                        normalizer.parseDate(String.valueOf(row.get("date"))),
                        String.valueOf(row.get("userId")),
                        String.valueOf(row.get("metricName")),
                        normalizer.parseNumber(String.valueOf(row.get("value"))),
                        name()))
                .toList();
    }
}
