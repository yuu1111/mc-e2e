package dev.mce2e.runner.execution;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class JsonMatcherTest {
    @Test
    void matchesSubsetIncludingNestedObjectsAndNulls() {
        assertTrue(JsonMatcher.matches(
                JsonParser.parseString("{\"inWorld\":true,\"weather\":{\"raining\":false}}"),
                JsonParser.parseString("{\"inWorld\":true,\"integratedServer\":true,\"weather\":{\"raining\":false,\"thundering\":false}}")));
        assertTrue(JsonMatcher.matches(
                JsonParser.parseString("{\"screen\":null}"),
                JsonParser.parseString("{\"inWorld\":true}")));
        assertTrue(JsonMatcher.matches(
                JsonParser.parseString("{\"tick\":1}"),
                JsonParser.parseString("{\"tick\":1.0}")));
    }

    @Test
    void rejectsDifferentValuesTypesAndArrays() {
        assertFalse(JsonMatcher.matches(
                JsonParser.parseString("{\"inWorld\":true}"),
                JsonParser.parseString("{\"inWorld\":false}")));
        assertFalse(JsonMatcher.matches(
                JsonParser.parseString("{\"screen\":null}"),
                JsonParser.parseString("{\"screen\":\"TitleScreen\"}")));
        assertFalse(JsonMatcher.matches(
                JsonParser.parseString("{\"players\":[1,2]}"),
                JsonParser.parseString("{\"players\":[1]}")));
        assertFalse(JsonMatcher.matches(
                JsonParser.parseString("{\"value\":\"1\"}"),
                JsonParser.parseString("{\"value\":1}")));
    }
}
