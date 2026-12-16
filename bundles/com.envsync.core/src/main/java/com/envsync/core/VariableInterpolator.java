package com.envsync.core;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Advanced variable interpolation with support for:
 * - ${VAR} - simple reference
 * - ${VAR:-default} - default if unset/empty
 * - ${VAR:+alternative} - alternative if set (inverse of default)
 * - ${VAR:?error} - error if unset
 * - ${VAR:=default} - assign default if unset (mutates)
 * - Recursive resolution with cycle detection
 */
public final class VariableInterpolator {

    private static final Pattern VAR_PATTERN = Pattern.compile(
        "\\$\\{([^}:?+]+)(?::([-+?=]))?([^}]*)\\}"
    );

    private VariableInterpolator() {}

    /**
     * Interpolate a single value using the environment map.
     * Does NOT mutate the environment.
     */
    public static String interpolate(String value, Map<String, String> env) {
        return interpolateRecursive(value, env, env, new HashSet<>());
    }

    private static String interpolateRecursive(String value, Map<String, String> originalEnv, Map<String, String> resolvedEnv, Set<String> resolving) {
        if (value == null || !value.contains("${")) {
            return value;
        }

        StringBuilder result = new StringBuilder();
        Matcher matcher = VAR_PATTERN.matcher(value);
        int lastEnd = 0;
        boolean hasReplacements = false;

        while (matcher.find()) {
            hasReplacements = true;
            result.append(value, lastEnd, matcher.start());

            String varName = matcher.group(1);
            String operator = matcher.group(2); // -, +, ?, =
            String operand = matcher.group(3);  // default/alternative/error message

            String resolved = resolveVariable(varName, operator, operand, originalEnv, resolvedEnv, resolving);
            result.append(resolved);

            lastEnd = matcher.end();
        }
        result.append(value.substring(lastEnd));

        String finalResult = result.toString();
        // If we made replacements and result still has variables, recurse
        if (hasReplacements && finalResult.contains("${")) {
            return interpolateRecursive(finalResult, originalEnv, resolvedEnv, resolving);
        }
        return finalResult;
    }

    /**
     * Interpolate all values in the map, resolving recursively.
     * Returns a new map with all values fully resolved.
     * Iteration order matters for dependency resolution - use LinkedHashMap.
     */
    public static Map<String, String> interpolateAll(Map<String, String> env) {
        Map<String, String> result = new LinkedHashMap<>();
        Set<String> resolving = new HashSet<>(); // Shared across all keys for cycle detection

        for (String key : env.keySet()) {
            resolveRecursive(key, env, result, resolving);
        }

        return Collections.unmodifiableMap(result);
    }

    private static String resolveRecursive(
            String key, Map<String, String> originalEnv,
            Map<String, String> resolved, Set<String> resolving) {

        if (resolved.containsKey(key)) {
            return resolved.get(key);
        }

        if (resolving.contains(key)) {
            throw new InterpolationException("Circular reference detected: " + key);
        }

        resolving.add(key);
        try {
            String rawValue = originalEnv.get(key);
            if (rawValue == null) {
                resolved.put(key, "");
                return "";
            }
            // Interpolate with cycle detection, using original env for raw lookups
            String interpolated = interpolateRecursive(rawValue, originalEnv, resolved, resolving);
            resolved.put(key, interpolated);
            return interpolated;
        } finally {
            resolving.remove(key);
        }
    }

    private static String resolveVariable(
            String varName, String operator, String operand,
            Map<String, String> originalEnv, Map<String, String> resolvedEnv, Set<String> resolving) {

        // Check for cycle before resolving
        if (resolving.contains(varName)) {
            throw new InterpolationException("Circular reference detected: " + varName);
        }

        // Look up raw value in original env first, then fall back to resolved
        String value = originalEnv.get(varName);
        if (value == null) {
            value = resolvedEnv.get(varName);
        }
        boolean isSet = value != null && !value.isEmpty();

        switch (operator) {
            case null -> { // ${VAR}
                if (value == null) return "";
                // Recursively interpolate the value
                return interpolateRecursive(value, originalEnv, resolvedEnv, resolving);
            }
            case "-" -> { // ${VAR:-default}
                return isSet ? interpolateRecursive(value, originalEnv, resolvedEnv, resolving) : (operand != null ? operand : "");
            }
            case "+" -> { // ${VAR:+alternative}
                return isSet ? (operand != null ? operand : "") : "";
            }
            case "?" -> { // ${VAR:?error}
                if (!isSet) {
                    throw new InterpolationException(
                        "Required variable '" + varName + "' not set: " +
                        (operand != null ? operand : "missing")
                    );
                }
                return interpolateRecursive(value, originalEnv, resolvedEnv, resolving);
            }
            case "=" -> { // ${VAR:=default} - assign default (would mutate, not supported here)
                // Read-only: behave like :-default
                return isSet ? interpolateRecursive(value, originalEnv, resolvedEnv, resolving) : (operand != null ? operand : "");
            }
            default -> {
                return value != null ? value : "";
            }
        }
    }

    /**
     * Check if a string contains unresolved variable references.
     */
    public static boolean hasUnresolvedReferences(String value, Map<String, String> env) {
        if (value == null) return false;
        Matcher matcher = VAR_PATTERN.matcher(value);
        while (matcher.find()) {
            String varName = matcher.group(1);
            if (!env.containsKey(varName)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Extract all variable references from a value.
     */
    public static Set<String> extractReferences(String value) {
        Set<String> refs = new LinkedHashSet<>();
        if (value == null) return refs;

        Matcher matcher = VAR_PATTERN.matcher(value);
        while (matcher.find()) {
            refs.add(matcher.group(1));
        }
        return refs;
    }

    public static class InterpolationException extends RuntimeException {
        private static final long serialVersionUID = 131427729837052789L;

		public InterpolationException(String message) {
            super(message);
        }
    }
}