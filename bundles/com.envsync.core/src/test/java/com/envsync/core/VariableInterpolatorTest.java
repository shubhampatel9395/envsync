package com.envsync.core;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.util.*;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.*;

class VariableInterpolatorTest {

    // ==================== Basic Interpolation ====================

    @Test
    void interpolateSimpleReference() {
        Map<String, String> env = Map.of("VAR", "value");
        String result = VariableInterpolator.interpolate("${VAR}", env);

        assertThat(result).isEqualTo("value");
    }

    @Test
    void interpolateUnknownVariableReturnsEmpty() {
        Map<String, String> env = Map.of();
        String result = VariableInterpolator.interpolate("${UNKNOWN}", env);

        assertThat(result).isEqualTo("");
    }

    @Test
    void interpolateNoVariables() {
        String result = VariableInterpolator.interpolate("plain text", Map.of());

        assertThat(result).isEqualTo("plain text");
    }

    @Test
    void interpolateMultipleReferences() {
        Map<String, String> env = Map.of("A", "1", "B", "2");
        String result = VariableInterpolator.interpolate("${A}-${B}", env);

        assertThat(result).isEqualTo("1-2");
    }

    // ==================== Default Operator (:-) ====================

    static Stream<Arguments> defaultOperatorCases() {
        return Stream.of(
            Arguments.of("set", Map.of("VAR", "value"), "default", "value"),
            Arguments.of("empty", Map.of("VAR", ""), "default", "default"),
            Arguments.of("unset", Map.of(), "default", "default")
        );
    }

    @ParameterizedTest
    @MethodSource("defaultOperatorCases")
    void interpolateWithDefault(String name, Map<String, String> env, String defaultValue, String expected) {
        String result = VariableInterpolator.interpolate("${VAR:-" + defaultValue + "}", env);
        assertThat(result).isEqualTo(expected);
    }

    // ==================== Alternative Operator (:+) ====================

    static Stream<Arguments> alternativeOperatorCases() {
        return Stream.of(
            Arguments.of("set", Map.of("VAR", "value"), "alt", "alt"),
            Arguments.of("empty", Map.of("VAR", ""), "alt", ""),
            Arguments.of("unset", Map.of(), "alt", "")
        );
    }

    @ParameterizedTest
    @MethodSource("alternativeOperatorCases")
    void interpolateWithAlternative(String name, Map<String, String> env, String altValue, String expected) {
        String result = VariableInterpolator.interpolate("${VAR:+" + altValue + "}", env);
        assertThat(result).isEqualTo(expected);
    }

    // ==================== Error Operator (:?) ====================

    @Test
    void interpolateWithErrorWhenSet() {
        Map<String, String> env = Map.of("VAR", "value");
        String result = VariableInterpolator.interpolate("${VAR:?error message}", env);

        assertThat(result).isEqualTo("value");
    }

    @Test
    void interpolateWithErrorWhenUnset() {
        Map<String, String> env = Map.of();

        assertThatThrownBy(() -> VariableInterpolator.interpolate("${VAR:?required}", env))
            .isInstanceOf(VariableInterpolator.InterpolationException.class)
            .hasMessageContaining("required");
    }

    @Test
    void interpolateWithErrorWhenEmpty() {
        Map<String, String> env = Map.of("VAR", "");

        assertThatThrownBy(() -> VariableInterpolator.interpolate("${VAR:?required}", env))
            .isInstanceOf(VariableInterpolator.InterpolationException.class);
    }

    // ==================== Assign Operator (:=) ====================

    @Test
    void interpolateAssignOperatorBehavesLikeDefault() {
        Map<String, String> env = Map.of();
        String result = VariableInterpolator.interpolate("${VAR:=default}", env);

        assertThat(result).isEqualTo("default");
    }

    // ==================== interpolateAll ====================

    @Test
    void interpolateAllResolvesAllVariables() {
        Map<String, String> env = new LinkedHashMap<>();
        env.put("BASE", "/home");
        env.put("BIN", "${BASE}/bin");
        env.put("PATH", "${BIN}:${BASE}/scripts");
        Map<String, String> result = VariableInterpolator.interpolateAll(env);

        assertThat(result).containsExactly(
            entry("BASE", "/home"),
            entry("BIN", "/home/bin"),
            entry("PATH", "/home/bin:/home/scripts")
        );
    }

    @Test
    void interpolateAllThrowsOnCycle() {
        Map<String, String> env = new LinkedHashMap<>();
        env.put("A", "${B}");
        env.put("B", "${A}");

        assertThatThrownBy(() -> VariableInterpolator.interpolateAll(env))
            .isInstanceOf(VariableInterpolator.InterpolationException.class)
            .hasMessageContaining("Circular reference");
    }

    @Test
    void interpolateAllHandlesSelfReference() {
        Map<String, String> env = new LinkedHashMap<>();
        env.put("A", "${A}");

        assertThatThrownBy(() -> VariableInterpolator.interpolateAll(env))
            .isInstanceOf(VariableInterpolator.InterpolationException.class);
    }

    // ==================== Helper Methods ====================

    @Test
    void hasUnresolvedReferences() {
        Map<String, String> env = Map.of("A", "1");
        assertThat(VariableInterpolator.hasUnresolvedReferences("${A}", env)).isFalse();
        assertThat(VariableInterpolator.hasUnresolvedReferences("${B}", env)).isTrue();
        assertThat(VariableInterpolator.hasUnresolvedReferences("plain", env)).isFalse();
    }

    @Test
    void extractReferences() {
        Set<String> refs = VariableInterpolator.extractReferences("${A} and ${B:-def} and ${C:?err}");

        assertThat(refs).containsExactly("A", "B", "C");
    }

    @Test
    void extractReferencesEmpty() {
        Set<String> refs = VariableInterpolator.extractReferences("no variables here");

        assertThat(refs).isEmpty();
    }
}