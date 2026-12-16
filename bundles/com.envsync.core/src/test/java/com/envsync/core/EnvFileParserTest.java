package com.envsync.core;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.*;

class EnvFileParserTest {

    private Path tempDir;

    @BeforeEach
    void setup() throws IOException {
        tempDir = Files.createTempDirectory("envsync-test-");
    }

    @AfterEach
    void cleanup() throws IOException {
        Files.walk(tempDir)
            .sorted(Comparator.reverseOrder())
            .forEach(p -> p.toFile().delete());
    }

    // ==================== Basic Parsing ====================

    @Test
    void parseSimpleKeyValue() throws IOException {
        Path file = writeFile("KEY=value\n");
        Map<String, String> result = EnvFileParser.parse(file);

        assertThat(result).containsEntry("KEY", "value");
    }

    @Test
    void parseMultiplePairs() throws IOException {
        Path file = writeFile("KEY1=value1\nKEY2=value2\n");
        Map<String, String> result = EnvFileParser.parse(file);

        assertThat(result).containsExactly(
            entry("KEY1", "value1"),
            entry("KEY2", "value2")
        );
    }

    @Test
    void parseWithExportKeyword() throws IOException {
        Path file = writeFile("export KEY=value\n");
        Map<String, String> result = EnvFileParser.parse(file);

        assertThat(result).containsEntry("KEY", "value");
    }

    @Test
    void parseIgnoresComments() throws IOException {
        Path file = writeFile("# This is a comment\nKEY=value\n");
        Map<String, String> result = EnvFileParser.parse(file);

        assertThat(result).containsEntry("KEY", "value");
    }

    @Test
    void parseIgnoresInlineComments() throws IOException {
        Path file = writeFile("KEY=value # inline comment\n");
        Map<String, String> result = EnvFileParser.parse(file);

        assertThat(result).containsEntry("KEY", "value");
    }

    @Test
    void parseIgnoresEmptyLines() throws IOException {
        Path file = writeFile("\n\nKEY=value\n\n");
        Map<String, String> result = EnvFileParser.parse(file);

        assertThat(result).containsEntry("KEY", "value");
    }

    // ==================== Quoted Values ====================

    @Test
    void parseDoubleQuotedValue() throws IOException {
        Path file = writeFile("KEY=\"quoted value\"\n");
        Map<String, String> result = EnvFileParser.parse(file);

        assertThat(result).containsEntry("KEY", "quoted value");
    }

    @Test
    void parseSingleQuotedValue() throws IOException {
        Path file = writeFile("KEY='single quoted'\n");
        Map<String, String> result = EnvFileParser.parse(file);

        assertThat(result).containsEntry("KEY", "single quoted");
    }

    @Test
    void parseQuotedValueWithSpaces() throws IOException {
        Path file = writeFile("KEY=\"value with spaces\"\n");
        Map<String, String> result = EnvFileParser.parse(file);

        assertThat(result).containsEntry("KEY", "value with spaces");
    }

    @Test
    void parseQuotedValueWithEquals() throws IOException {
        Path file = writeFile("KEY=\"a=b=c\"\n");
        Map<String, String> result = EnvFileParser.parse(file);

        assertThat(result).containsEntry("KEY", "a=b=c");
    }

    // ==================== Escape Sequences ====================

    static Stream<Arguments> escapeSequences() {
        return Stream.of(
            Arguments.of("newline", "KEY=\"line1\\nline2\"", "line1\nline2"),
            Arguments.of("tab", "KEY=\"col1\\tcol2\"", "col1\tcol2"),
            Arguments.of("carriage", "KEY=\"a\\rb\"", "a\rb"),
            Arguments.of("backslash", "KEY=\"path\\\\to\\\\file\"", "path\\to\\file"),
            Arguments.of("doubleQuote", "KEY=\"he said \\\"hello\\\"\"", "he said \"hello\""),
            Arguments.of("singleQuote", "KEY='it\\'s working'", "it's working")
        );
    }

    @ParameterizedTest
    @MethodSource("escapeSequences")
    void parseEscapeSequences(String name, String input, String expected) throws IOException {
        Path file = writeFile(input + "\n");
        Map<String, String> result = EnvFileParser.parse(file);

        assertThat(result).containsEntry("KEY", expected);
    }

    // ==================== Line Continuation ====================

    @Test
    void parseLineContinuation() throws IOException {
        Path file = writeFile("KEY=part1 \\\npart2 \\\npart3\n");
        Map<String, String> result = EnvFileParser.parse(file);

        assertThat(result).containsEntry("KEY", "part1\npart2\npart3");
    }

    @Test
    void parseLineContinuationWithQuotes() throws IOException {
        Path file = writeFile("KEY=\"part1 \\\npart2\"\n");
        Map<String, String> result = EnvFileParser.parse(file);

        assertThat(result).containsEntry("KEY", "part1\npart2");
    }

    // ==================== Variable Interpolation ====================

    @Test
    void interpolateSimpleReference() {
        Map<String, String> env = Map.of("BASE", "/home/user", "PATH", "${BASE}/bin");
        Map<String, String> result = EnvFileParser.interpolateAll(env);

        assertThat(result).containsEntry("PATH", "/home/user/bin");
    }

    @Test
    void interpolateWithDefault() {
        Map<String, String> env = Map.of("PORT", "8080", "URL", "http://localhost:${PORT:-3000}");
        Map<String, String> result = EnvFileParser.interpolateAll(env);

        assertThat(result).containsEntry("URL", "http://localhost:8080");
    }

    @Test
    void interpolateDefaultWhenUnset() {
        Map<String, String> env = Map.of("URL", "http://localhost:${PORT:-3000}");
        Map<String, String> result = EnvFileParser.interpolateAll(env);

        assertThat(result).containsEntry("URL", "http://localhost:3000");
    }

    @Test
    void interpolateMultipleReferences() {
        Map<String, String> env = new LinkedHashMap<>();
        env.put("HOST", "localhost");
        env.put("PORT", "8080");
        env.put("URL", "http://${HOST}:${PORT}/api");
        Map<String, String> result = EnvFileParser.interpolateAll(env);

        assertThat(result).containsEntry("URL", "http://localhost:8080/api");
    }

    @Test
    void interpolateRecursiveReferences() {
        Map<String, String> env = new LinkedHashMap<>();
        env.put("A", "hello");
        env.put("B", "${A} world");
        env.put("C", "${B}!");
        Map<String, String> result = EnvFileParser.interpolateAll(env);

        assertThat(result).containsEntry("C", "hello world!");
    }

    @Test
    void interpolateThrowsOnCycle() {
        Map<String, String> env = new LinkedHashMap<>();
        env.put("A", "${B}");
        env.put("B", "${A}");

        assertThatThrownBy(() -> EnvFileParser.interpolateAll(env))
            .isInstanceOf(EnvFileParser.EnvParseException.class)
            .hasMessageContaining("Circular reference");
    }

    // ==================== First-Win Semantics ====================

    @Test
    void firstOccurrenceWins() throws IOException {
        Path file = writeFile("KEY=first\nKEY=second\n");
        Map<String, String> result = EnvFileParser.parse(file);

        assertThat(result).containsEntry("KEY", "first");
    }

    // ==================== Edge Cases ====================

    @Test
    void parseEmptyValue() throws IOException {
        Path file = writeFile("KEY=\n");
        Map<String, String> result = EnvFileParser.parse(file);

        assertThat(result).containsEntry("KEY", "");
    }

    @Test
    void parseValueWithOnlySpaces() throws IOException {
        Path file = writeFile("KEY=   \n");
        Map<String, String> result = EnvFileParser.parse(file);

        assertThat(result).containsEntry("KEY", "   ");
    }

    @Test
    void parseUnicodeCharacters() throws IOException {
        Path file = writeFile("KEY=café naïve résumé 🎉\n");
        Map<String, String> result = EnvFileParser.parse(file);

        assertThat(result).containsEntry("KEY", "café naïve résumé 🎉");
    }

    @Test
    void parseThrowsOnInvalidLine() throws IOException {
        Path file = writeFile("INVALID LINE\n");

        assertThatThrownBy(() -> EnvFileParser.parse(file))
            .isInstanceOf(EnvFileParser.EnvParseException.class);
    }

    @Test
    void parseFromReader() throws IOException {
        String content = "KEY1=value1\nKEY2=value2\n";
        try (Reader reader = new StringReader(content)) {
            Map<String, String> result = EnvFileParser.parse(reader);

            assertThat(result).containsExactly(
                entry("KEY1", "value1"),
                entry("KEY2", "value2")
            );
        }
    }

    // ==================== Helpers ====================

    private Path writeFile(String content) throws IOException {
        Path file = tempDir.resolve(".env");
        Files.writeString(file, content, StandardCharsets.UTF_8);
        return file;
    }
}