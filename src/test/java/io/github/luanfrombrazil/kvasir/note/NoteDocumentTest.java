package io.github.luanfrombrazil.kvasir.note;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NoteDocumentTest {

    private static final String PREAMBLE = "\\documentclass{article}\n\\usepackage{amsmath}\n";
    private static final String SOURCE = "\\begin{document}\nPrimeira linha.\n\\end{document}";

    @Test
    void theDocumentPartSurvivesComposingAndReading() {
        String file = NoteDocument.compose(PREAMBLE, "Cálculo", SOURCE);
        assertTrue(file.startsWith(PREAMBLE));
        assertTrue(file.contains("\\title{Cálculo}"));
        assertEquals(SOURCE, NoteDocument.source(file));
    }

    @Test
    void aLineNoteInThePreambleIsOnlyAComment() {
        String preamble = PREAMBLE + "% note\n\\usepackage{xcolor}\n";
        String file = NoteDocument.compose(preamble, "Cálculo", SOURCE);
        assertEquals(SOURCE, NoteDocument.source(file));
        assertEquals("\\begin{document}", file.split("\n")[NoteDocument.headerLines(file)]);
    }

    @Test
    void aLineNoteInAFileWrittenElsewhereIsOnlyAComment() {
        String file = "\\documentclass{article}\n% note\n\\usepackage{xcolor}\n" + SOURCE + "\n";
        assertEquals(SOURCE, NoteDocument.source(file));
        assertEquals(3, NoteDocument.headerLines(file));
    }

    @Test
    void headerLinesPointToTheBeginningOfTheDocument() {
        String file = NoteDocument.compose(PREAMBLE, "T", SOURCE);
        assertEquals("\\begin{document}", file.split("\n")[NoteDocument.headerLines(PREAMBLE, "T", SOURCE)]);
    }

    @Test
    void titleAuthorAndDateInTheNoteOverrideTheGlobalOnes() {
        String source = "\\title{Meu {título}}\n\\begin{document}\n\\maketitle\n\\author{Eu}\n\\date{hoje}\n\\end{document}";
        String file = NoteDocument.compose(PREAMBLE, "Card", source);
        assertTrue(file.indexOf("\\title{Meu {título}}") > file.indexOf("\\title{Card}"));
        assertTrue(file.indexOf("\\author{Eu}") < file.indexOf("\\begin{document}"));
        assertTrue(file.indexOf("\\date{hoje}") < file.indexOf("\\begin{document}"));
        assertEquals(source, NoteDocument.source(file));
    }

    @Test
    void aCommentedTitleDoesNotOverride() {
        assertEquals("", NoteDocument.overrides("% \\title{Não}\n"));
    }

    @Test
    void anOldNoteLosesOnlyItsHeader() {
        assertEquals(SOURCE, NoteDocument.source("\\documentclass{book}\n" + SOURCE + "\n"));
    }

    @Test
    void anEmptyNoteStartsAsAnEmptyDocument() {
        assertEquals(NoteDocument.EMPTY_SOURCE, NoteDocument.source("  \n"));
    }

    @Test
    void aTextWithoutDocumentMarkersIsWrapped() {
        assertEquals("\\begin{document}\nsó texto\n\\end{document}", NoteDocument.source("só texto\n"));
    }

    @Test
    void aFigureBringsGraphicxWhenNothingLoadsIt() {
        String figure = "\\begin{document}\n\\includegraphics{a.png}\n\\end{document}";
        assertTrue(NoteDocument.compose("\\documentclass{article}", "T", figure).contains("\\usepackage{graphicx}"));
        String loaded = NoteDocument.compose("\\documentclass{article}\n\\usepackage{graphicx}", "T", figure);
        assertEquals(loaded.indexOf("graphicx"), loaded.lastIndexOf("graphicx"));
        assertTrue(!NoteDocument.compose("\\documentclass{article}", "T", SOURCE).contains("graphicx"));
    }

    @Test
    void theDefaultAuthorGoesInTheHeaderAndTheNoteOwnWins() {
        try {
            NoteDocument.setAuthor("Luan & cia");
            assertTrue(NoteDocument.compose("\\documentclass{article}", "T", SOURCE).contains("\\author{Luan \\& cia}"));
            String own = "\\begin{document}\n\\author{Outro}\n\\end{document}";
            String file = NoteDocument.compose("\\documentclass{article}", "T", own);
            assertTrue(file.lastIndexOf("\\author{Outro}") > file.indexOf("\\author{Luan \\& cia}"));
        } finally {
            NoteDocument.setAuthor("");
        }
    }
}
