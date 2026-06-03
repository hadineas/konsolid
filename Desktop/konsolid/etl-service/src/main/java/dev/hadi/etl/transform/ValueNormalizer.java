package dev.hadi.etl.transform;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * The "Transform" heart of the pipeline: turns inconsistently-formatted raw strings
 * into normalized Java types.
 *
 * <p>Handles the two classic messiness cases the brief calls out:
 * <ul>
 *   <li>dates as {@code 2026-06-01} (ISO) vs {@code 01.06.2026} (German)</li>
 *   <li>numbers as {@code 1234.56} vs {@code 1.234,56} (German grouping/decimal)</li>
 * </ul>
 */
@Component
public class ValueNormalizer {

    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,            // 2026-06-01
            DateTimeFormatter.ofPattern("dd.MM.yyyy"),   // 01.06.2026
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),   // 01/06/2026
            DateTimeFormatter.ofPattern("M/d/yyyy")      // 6/1/2026
    );

    /** Parse a date string from any of the supported source formats. */
    public LocalDate parseDate(String raw) {
        String v = require(raw, "date");
        for (DateTimeFormatter fmt : DATE_FORMATS) {
            try {
                return LocalDate.parse(v, fmt);
            } catch (Exception ignored) {
                // try the next known format
            }
        }
        throw new IllegalArgumentException("Unrecognized date format: '" + raw + "'");
    }

    /**
     * Parse a numeric string that may use either US ({@code 1234.56}) or
     * German ({@code 1.234,56}) conventions.
     */
    public BigDecimal parseNumber(String raw) {
        String v = require(raw, "number");
        boolean hasComma = v.indexOf(',') >= 0;
        boolean hasDot = v.indexOf('.') >= 0;

        if (hasComma && hasDot) {
            // The right-most separator is the decimal separator.
            if (v.lastIndexOf(',') > v.lastIndexOf('.')) {
                // German: '.' groups, ',' decimal  ->  1.234,56
                v = v.replace(".", "").replace(',', '.');
            } else {
                // US: ',' groups, '.' decimal  ->  1,234.56
                v = v.replace(",", "");
            }
        } else if (hasComma) {
            // Only a comma -> treat as decimal separator (1234,56)
            v = v.replace(',', '.');
        }
        // Only a dot, or plain integer -> already valid

        try {
            return new BigDecimal(v.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Unrecognized number format: '" + raw + "'", e);
        }
    }

    private static String require(String raw, String what) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Missing " + what + " value");
        }
        return raw.trim();
    }
}
