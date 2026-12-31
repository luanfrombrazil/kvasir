package io.github.luanfrombrazil.kvasir.note;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TectonicCompilerTest {

    @Test
    void errorsWithALineComeFirst() {
        List<TectonicCompiler.Problem> problems = TectonicCompiler.parseProblems("""
                note: Running TeX ...
                ! Undefined control sequence.
                l.5 \\comandoinexistente
                                       {x}
                No pages of output.
                error: the XeTeX engine had an unrecoverable error
                """);
        assertEquals(2, problems.size());
        assertEquals(5, problems.get(0).line());
        assertEquals("Undefined control sequence.", problems.get(0).message());
        assertEquals(0, problems.get(1).line());
    }

    @Test
    void tectonicSaysTheFileAndTheLineInItsOwnWay() {
        assertEquals(List.of(new TectonicCompiler.Problem(7, "Undefined control sequence"),
                        new TectonicCompiler.Problem(0, "halted on potentially-recoverable error as specified")),
                TectonicCompiler.parseProblems("""
                        note: Running TeX ...
                        error: nota.tex:7: Undefined control sequence
                        error: halted on potentially-recoverable error as specified
                        """));
        assertEquals(List.of(new TectonicCompiler.Problem(7, "Undefined control sequence.")),
                TectonicCompiler.parseProblems("""
                        ! Undefined control sequence.
                        l.7 \\comandoinexistente
                        error: nota.tex:7: Undefined control sequence
                        """), "told both ways, it is one error");
    }

    @Test
    void aCleanLogHasNoProblems() {
        assertEquals(0, TectonicCompiler.parseProblems("note: Running TeX ...\nnote: Writing nota.pdf").size());
    }

    @Test
    void eachEngineIsCalledItsOwnWay() {
        java.nio.file.Path figures = java.nio.file.Path.of("figuras");
        assertEquals(List.of("tectonic", "-X", "compile", "n.tex", "--synctex", "--outdir", ".", "-Z", "search-path=figuras"),
                new TectonicCompiler(java.nio.file.Path.of("tectonic")).command("n.tex", List.of(figures)));
        assertEquals(List.of("latexmk", "-pdf", "-interaction=nonstopmode", "-synctex=1", "-outdir=.", "n.tex"),
                new TectonicCompiler(java.nio.file.Path.of("latexmk"), TectonicCompiler.Engine.SYSTEM).command("n.tex", List.of(figures)));
        assertEquals(List.of("pdflatex", "-interaction=nonstopmode", "-synctex=1", "n.tex"),
                new TectonicCompiler(java.nio.file.Path.of("pdflatex"), TectonicCompiler.Engine.SYSTEM).command("n.tex", List.of()));
        assertEquals(TectonicCompiler.Engine.SYSTEM, TectonicCompiler.Engine.of("SYSTEM"));
        assertEquals(TectonicCompiler.Engine.TECTONIC, TectonicCompiler.Engine.of(null));
    }
}
