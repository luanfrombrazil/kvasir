package io.github.luanfrombrazil.secondbrain.app;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PdfJoinTest {

    @TempDir
    Path root;

    private Path pdf(String name, int pages) throws Exception {
        Path file = root.resolve(name);
        try (PDDocument document = new PDDocument()) {
            for (int i = 0; i < pages; i++) {
                document.addPage(new PDPage());
            }
            document.save(file.toFile());
        }
        return file;
    }

    @Test
    void thePdfsGoOneAfterTheOtherAndEachPageKnowsItsNote() throws Exception {
        List<Integer> pages = new ArrayList<>();
        Path out = PdfJoin.join(List.of(pdf("a.pdf", 2), pdf("b.pdf", 3)), root.resolve("tudo.pdf"), pages);
        try (PDDocument joined = Loader.loadPDF(out.toFile())) {
            assertEquals(5, joined.getNumberOfPages());
        }
        assertEquals(List.of(2, 3), pages);
        assertEquals(0, PdfJoin.which(pages, 1));
        assertEquals(1, PdfJoin.which(pages, 2));
        assertEquals(-1, PdfJoin.which(pages, 5));
        assertEquals(2, PdfJoin.before(pages, 1));
    }
}
