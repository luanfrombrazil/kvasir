package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.note.ComposedDocument;
import io.github.luanfrombrazil.secondbrain.note.SyncTex;
import io.github.luanfrombrazil.secondbrain.note.TectonicCompiler;
import io.github.luanfrombrazil.secondbrain.track.Track;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Compor documento with the real Tectonic, in both ways. Only runs with:
 * mvn test -Dtectonic=true -Dtest=ComposeCompileTest
 */
@EnabledIfSystemProperty(named = "tectonic", matches = "true")
class ComposeCompileTest {

    @TempDir
    Path root;

    private final TectonicCompiler compiler = TectonicCompiler.findTectonic().orElseThrow();

    private List<ComposedDocument.Part> parts() {
        return List.of(
                new ComposedDocument.Part("1", "Vetores", "\\begin{document}\n\\section{Soma}\nSoma de vetores.\n\\end{document}",
                        root.resolve("a.tex"), 0),
                new ComposedDocument.Part("2", "Bases", "\\begin{document}\n\\section{Base}\nUma base gera o espaço.\n\\newpage\nOutra página.\n\\end{document}",
                        root.resolve("b.tex"), 0));
    }

    private static String text(Path pdf) throws Exception {
        try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
            return new PDFTextStripper().getText(document);
        }
    }

    @Test
    void unifiedInABookEachNoteIsAChapter() throws Exception {
        Path out = Files.createDirectories(root.resolve("out"));
        ComposedDocument document = new ComposedDocument(Track.DEFAULT_PREAMBLE, "Geometria", parts(),
                new ComposedDocument.Options("book", true), out, (keys, prefix) -> "");
        TectonicCompiler.Result result = compiler.compile(out.resolve("geometria.tex"), document.text(), out);
        assertTrue(result.succeeded(), result.problems() + "\n" + result.log());
        String text = text(result.pdf());
        assertTrue(text.contains("Chapter 1") && text.contains("Vetores") && text.contains("Chapter 2"), text);
        assertTrue(text.contains("1.1 Soma"), text);
        assertTrue(SyncTex.beside(result.pdf()).isPresent());
    }

    @Test
    void notUnifiedThePdfsGoOneAfterTheOther() throws Exception {
        Path out = Files.createDirectories(root.resolve("out"));
        List<Path> pdfs = new ArrayList<>();
        for (ComposedDocument.Part part : parts()) {
            ComposedDocument document = new ComposedDocument(Track.DEFAULT_PREAMBLE, part.title(), List.of(part),
                    new ComposedDocument.Options(null, false), out, (keys, prefix) -> "");
            TectonicCompiler.Result result = compiler.compile(out.resolve("nota-" + part.id() + ".tex"), document.text(), out);
            assertTrue(result.succeeded(), result.problems() + "\n" + result.log());
            pdfs.add(result.pdf());
        }
        List<Integer> pages = new ArrayList<>();
        Path joined = PdfJoin.join(pdfs, out.resolve("geometria.pdf"), pages);
        assertEquals(List.of(1, 2), pages);
        String text = text(joined);
        assertTrue(text.indexOf("Soma de vetores") < text.indexOf("Uma base gera"), text);
        assertTrue(text.contains("1 Soma") && text.contains("1 Base"), "each note keeps its own numbering: " + text);
    }
}
