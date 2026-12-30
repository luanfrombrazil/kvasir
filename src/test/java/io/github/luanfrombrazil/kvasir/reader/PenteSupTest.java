package io.github.luanfrombrazil.kvasir.reader;

import org.junit.jupiter.api.Test;
import java.nio.file.*;

class PenteSupTest {
    @Test
    void sup() throws Exception {
        Path f = Path.of("/tmp/claude-1000/s/044485149695/scratchpad/livros/O Alienista.epub");
        if (!Files.exists(f)) return;
        for (var c : EpubBook.read(f)) for (var b : c.blocks()) {
            if (b.text().matches("(?s).*TERROR.*")) System.out.println("SUP: " + b.text().substring(0, Math.min(80, b.text().length())));
        }
    }
}
