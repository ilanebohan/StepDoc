package com.exodius_software.stepdoc.core.publish;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class JsonTest {

    @Test
    void parsesNestedObjectsArraysAndScalars() {
        Object value = Json.parse(" {\"id\":\"7\",\"version\":{\"number\":3},\"ratio\":-1.5e2,"
                + "\"tags\":[true,false,null],\"empty\":{},\"none\":[]} ");

        assertThat(value).isEqualTo(Map.of("id", "7", "version", Map.of("number", 3L), "ratio", -150.0,
                "tags", Arrays.asList(true, false, null), "empty", Map.of(), "none", List.of()));
    }

    @Test
    void decodesEscapesInStrings() {
        assertThat(Json.parse("\"a\\\"b\\\\c\\/d\\n\\t\\r\\b\\f\\u00e9\"")).isEqualTo("a\"b\\c/d\n\t\r\b\f\u00e9");
    }

    @Test
    void quotesStringsSoThatTheyParseBack() {
        String original = "Say \"hi\"\\ to\nthe\tcart\u0001";

        String quoted = Json.quote(original);

        assertThat(quoted).isEqualTo("\"Say \\\"hi\\\"\\\\ to\\nthe\\tcart\\u0001\"");
        assertThat(Json.parse(quoted)).isEqualTo(original);
    }

    @Test
    void rejectsWhatIsNotJson() {
        assertThatThrownBy(() -> Json.parse("<html>")).hasMessage("Invalid JSON at position 0: unexpected character");
        assertThatThrownBy(() -> Json.parse("{\"a\":1")).hasMessage("Invalid JSON at position 6: expected '}'");
        assertThatThrownBy(() -> Json.parse("{1:2}")).hasMessage("Invalid JSON at position 1: expected a member name");
        assertThatThrownBy(() -> Json.parse("\"open")).hasMessage("Invalid JSON at position 5: unterminated string");
        assertThatThrownBy(() -> Json.parse("\"\\x\"")).hasMessage("Invalid JSON at position 3: invalid escape \\x");
        assertThatThrownBy(() -> Json.parse("\"\\u12zz\"")).hasMessage("Invalid JSON at position 3: invalid \\u escape");
        assertThatThrownBy(() -> Json.parse("[1] 2")).hasMessage("Invalid JSON at position 4: unexpected content after the value");
        assertThatThrownBy(() -> Json.parse("")).hasMessage("Invalid JSON at position 0: unexpected end");
        assertThatThrownBy(() -> Json.parse("nul")).hasMessage("Invalid JSON at position 0: unexpected character");
    }
}
