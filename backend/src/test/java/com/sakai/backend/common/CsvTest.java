package com.sakai.backend.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** RFC 4180 quoting and parsing edge cases for the hand-rolled CSV codec. */
class CsvTest {

    @Test
    void quotesFieldsContainingDelimiterQuoteOrNewline() {
        String line = Csv.line(List.of("plain", "has,comma", "has\"quote", "has\nnewline"));
        assertThat(line).isEqualTo("plain,\"has,comma\",\"has\"\"quote\",\"has\nnewline\"");
    }

    @Test
    void parsesQuotedFieldsWithEmbeddedCommasAndEscapedQuotes() {
        List<List<String>> rows = Csv.parse("a,\"b,c\",\"she said \"\"hi\"\"\"\n1,2,3\n");
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0)).containsExactly("a", "b,c", "she said \"hi\"");
        assertThat(rows.get(1)).containsExactly("1", "2", "3");
    }

    @Test
    void roundTripsThroughLineAndParse() {
        List<String> original = List.of("SKU-1", "Big, Red Shirt", "colour=red;size=L", "19.90");
        List<List<String>> parsed = Csv.parse(Csv.line(original));
        assertThat(parsed).hasSize(1);
        assertThat(parsed.get(0)).isEqualTo(original);
    }

    @Test
    void handlesQuotedFieldSpanningNewlines() {
        List<List<String>> rows = Csv.parse("name,note\n\"Line one\nline two\",ok\n");
        assertThat(rows).hasSize(2);
        assertThat(rows.get(1)).containsExactly("Line one\nline two", "ok");
    }
}
