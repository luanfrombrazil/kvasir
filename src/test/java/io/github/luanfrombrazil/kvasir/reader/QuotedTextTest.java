package io.github.luanfrombrazil.kvasir.reader;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Copiar com citação, from the menu of a selection in the reader. */
class QuotedTextTest {

    @Test
    void theWordsComeWithTheWorkAndTheChapter() {
        assertEquals("“A derivada é um limite.” (Cálculo, Capítulo 2)",
                ReaderView.quoted(" A derivada é um limite. ", "Cálculo", "Capítulo 2"));
        assertEquals("“Texto” (Cálculo)", ReaderView.quoted("Texto", "Cálculo", ""));
    }
}
