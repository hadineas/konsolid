package dev.hadi.etl.transform;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Covers the format-unification rules — the messy part of the Transform stage. */
class ValueNormalizerTest {

    private final ValueNormalizer normalizer = new ValueNormalizer();

    @Test
    void parsesIsoAndGermanDates() {
        LocalDate expected = LocalDate.of(2026, 6, 1);
        assertThat(normalizer.parseDate("2026-06-01")).isEqualTo(expected);
        assertThat(normalizer.parseDate("01.06.2026")).isEqualTo(expected);
        assertThat(normalizer.parseDate("01/06/2026")).isEqualTo(expected);
    }

    @Test
    void rejectsUnknownDateFormat() {
        assertThatThrownBy(() -> normalizer.parseDate("June 1st"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void parsesGermanNumber() {
        // 1.234,56 -> 1234.56
        assertThat(normalizer.parseNumber("1.234,56")).isEqualByComparingTo("1234.56");
    }

    @Test
    void parsesUsNumber() {
        // 1,234.56 -> 1234.56
        assertThat(normalizer.parseNumber("1,234.56")).isEqualByComparingTo("1234.56");
    }

    @Test
    void parsesCommaOnlyDecimal() {
        assertThat(normalizer.parseNumber("12,5")).isEqualByComparingTo("12.5");
    }

    @Test
    void parsesPlainNumbers() {
        assertThat(normalizer.parseNumber("42")).isEqualByComparingTo(new BigDecimal("42"));
        assertThat(normalizer.parseNumber("3.1415")).isEqualByComparingTo("3.1415");
    }

    @Test
    void rejectsGarbage() {
        assertThatThrownBy(() -> normalizer.parseNumber("abc"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
