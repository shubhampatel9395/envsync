package com.envsync.core;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EnvFileUpdateTest {
    @TempDir Path root;

    @Test void editPreservesExpressionsCommentsAndLineEndings() throws Exception {
        String input = "# notes\r\nexport A=old # retain\r\nURL=${A}\r\n";
        String result = EnvFileUpdate.edit(input, Map.of("A","old","URL","old","OTHER","canary"),
                Map.of("A","new","URL","old","OTHER","canary","B","test # text"),
                Map.of("A",".env","URL",".env","OTHER",".env.local"), ".env");
        assertEquals(input.replace("A=old", "A=\"new\"") + "B=\"test # text\"\r\n", result);
        assertEquals("test # text", EnvFileParser.parse(new StringReader(result)).get("B"));
    }

    @Test void hashesInsideQuotesAreNotComments() throws Exception {
        var values = EnvFileParser.parse(new StringReader("A=\"text \\\" # x\" # c\nB='x # y' # c\nC=value # c"));
        assertEquals(Map.of("A","text \" # x","B","x # y","C","value"), values);
    }

    @Test void deletionPreservesOtherLinesAndInlineNotes() throws Exception {
        assertEquals(" # notes\nB=ok", EnvFileUpdate.edit("A=old # notes\nB=ok",
                Map.of("A","old","B","ok"), Map.of("B","ok"), Map.of("A",".env"), ".env"));
    }

    @Test void rejectsInheritedDuplicateComputedAndContinuedChanges() {
        for (String original : new String[]{"A=old\nA=other", "A=${B}", "A=old\\\nother"}) {
            assertThrows(IOException.class, () -> EnvFileUpdate.edit(original, Map.of("A","old"),
                    Map.of("A","new"), Map.of("A",".env"), ".env"));
        }
        assertThrows(IOException.class, () -> EnvFileUpdate.edit("", Map.of("A","old"),
                Map.of(), Map.of("A",".env.local"), ".env"));
    }

    @Test void saveRejectsStaleOrUnexpectedTarget() throws Exception {
        Path path = root.resolve(".env");
        EnvFileUpdate.save(path, null, "A=initial");
        assertThrows(IOException.class, () -> EnvFileUpdate.save(path, null, "A=new"));
        assertThrows(IOException.class, () -> EnvFileUpdate.save(path, "A=stale", "A=new"));
        assertEquals("A=initial", Files.readString(path));
        EnvFileUpdate.save(path, "A=initial", "A=new");
        assertEquals("A=new", Files.readString(path));
        try (var files = Files.list(root)) { assertEquals(1, files.count()); }
    }

    @Test void newBaseFileDoesNotCopyLocalValues() throws Exception {
        String result = EnvFileUpdate.edit("", Map.of("LOCAL", "synthetic"),
                Map.of("LOCAL", "synthetic", "ADDED", "one\ntwo\\three"),
                Map.of("LOCAL", ".env.local"), ".env");
        assertEquals(Map.of("ADDED", "one\ntwo\\three"), EnvFileParser.parse(new StringReader(result)));
    }

    @Test void rejectsNonRegularTarget() throws Exception {
        assertThrows(IOException.class, () -> EnvFileUpdate.save(root, "", "A=value"));
        assertTrue(Files.isDirectory(root));
    }
}
