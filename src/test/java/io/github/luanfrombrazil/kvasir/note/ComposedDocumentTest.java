package io.github.luanfrombrazil.kvasir.note;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComposedDocumentTest {

    private static final String BEGIN = "\\begin{document}";
    private static final String END = "\\end{document}";

    @TempDir
    Path root;

    private ComposedDocument compose(ComposedDocument.Options options) throws Exception {
        Path out = Files.createDirectories(root.resolve("out"));
        Files.createDirectories(root.resolve("a"));
        Files.createDirectories(root.resolve("b"));
        Files.writeString(root.resolve("a/figura.png"), "um");
        Files.writeString(root.resolve("b/figura.png"), "dois");
        String first = BEGIN + "\n\\maketitle\n\\title{Com \\textbf{dois}\nandares}\n\\section{Ideia}\\label{s}\nVeja \\ref{s} e \\cite{stewart2013}.\n"
                + "\\includegraphics[width=3cm]{figura}\n" + END;
        String second = BEGIN + "\n\\subsection*{Passo}\n\\includegraphics{figura.png} \\label{s}\n" + END;
        return new ComposedDocument("\\documentclass{article}\n", "Resumo", List.of(
                new ComposedDocument.Part("1", "Limites", first, root.resolve("a.tex"), 0),
                new ComposedDocument.Part("2", "Derivadas", second, root.resolve("b.tex"), 1)), options, out,
                (keys, prefix) -> "% " + prefix + keys + "\n");
    }

    @Test
    void aTitleWithTheSignsOfLatexIsWrittenAsItReads() throws Exception {
        Path out = Files.createDirectories(root.resolve("out"));
        String text = new ComposedDocument("\\documentclass{article}\n", "Resumo", List.of(
                new ComposedDocument.Part("1", "Lucro & perda_2 em 100% #1", BEGIN + "\nTexto.\n" + END,
                        root.resolve("a.tex"), 0),
                new ComposedDocument.Part("2", "Área de $x^2$", BEGIN + "\nTexto.\n" + END, root.resolve("b.tex"), 0)),
                new ComposedDocument.Options("article", true), out, (keys, prefix) -> "").text();
        assertTrue(text.contains("{Lucro \\& perda\\_2 em 100\\% \\#1}"), text);
        assertTrue(text.contains("{Área de $x^2$}"), "the LaTeX of a title is kept: " + text);
    }

    @Test
    void theNotesBecomeSectionsAndEachLineKnowsItsNote() throws Exception {
        ComposedDocument document = compose(new ComposedDocument.Options("article", true));
        String text = document.text();
        assertEquals(1, text.split("maketitle", -1).length - 1);
        assertTrue(text.contains("\\title{Resumo}") && !text.contains("andares"));
        assertTrue(text.contains("\\section{Limites}") && text.contains("\\subsection{Ideia}\\label{n1:s}"));
        assertTrue(text.contains("\\subsection{Derivadas}") && text.contains("\\paragraph*{Passo}"), text);
        assertTrue(text.contains("\\ref{n1:s}") && text.contains("\\cite{stewart2013}") && text.contains("\\AtEndDocument"));
        assertTrue(text.contains("graphicx"));
        try (var copied = Files.list(root.resolve("out"))) {
            assertEquals(2, copied.count());
        }
        List<String> lines = text.lines().toList();
        int ideia = 0;
        while (!lines.get(ideia).contains("{Ideia}")) {
            ideia++;
        }
        assertEquals(new ComposedDocument.Place("1", 5), document.place(ideia + 1));
        int passo = 0;
        while (!lines.get(passo).contains("{Passo}")) {
            passo++;
        }
        assertEquals(new ComposedDocument.Place("2", 2), document.place(passo + 1));
    }

    @Test
    void eachNoteMayHaveItsOwnReferences() throws Exception {
        String text = compose(new ComposedDocument.Options(null, false)).text();
        assertTrue(text.contains("\\cite{n1:stewart2013}") && text.contains("% n1:[stewart2013]"));
        assertFalse(text.contains("\\section{Limites}"));
        assertTrue(text.contains("\\section{Ideia}"));
    }

    @Test
    void inABookEachNoteIsAChapter() throws Exception {
        String text = compose(new ComposedDocument.Options("book", true)).text();
        assertTrue(text.startsWith("\\documentclass{book}"), text);
        assertTrue(text.contains("\\chapter{Limites}") && text.contains("\\section{Ideia}"), text);
        assertTrue(text.contains("\\section{Derivadas}") && text.contains("\\subsubsection*{Passo}"), text);
    }

    @Test
    void theClassChangesAndItsOptionsStay() {
        assertEquals("\\documentclass[12pt]{book}\n\\usepackage{x}",
                ComposedDocument.withClass("\\documentclass[12pt]{article}\n\\usepackage{x}", "book"));
        assertEquals("\\documentclass{report}\n\\usepackage{x}", ComposedDocument.withClass("\\usepackage{x}", "report"));
        assertEquals("book", ComposedDocument.documentClass("\\documentclass[a4paper]{book}"));
        assertEquals("article", ComposedDocument.documentClass("\\documentclass{memoir}"));
    }
}
