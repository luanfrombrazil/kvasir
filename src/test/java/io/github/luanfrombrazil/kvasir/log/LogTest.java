package io.github.luanfrombrazil.kvasir.log;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class LogTest {

    @TempDir
    Path folder;

    @Test
    void anErrorLeavesItsTraceInTheFile() throws IOException {
        Log.toFile(folder);
        Log.error("Deck not read: x.yaml", new IOException("broken"));
        String text = Files.readString(folder.resolve("kvasir.log.0"), StandardCharsets.UTF_8);
        assertTrue(text.contains("Deck not read: x.yaml"), text);
        assertTrue(text.contains("java.io.IOException: broken"), text);
    }
}
