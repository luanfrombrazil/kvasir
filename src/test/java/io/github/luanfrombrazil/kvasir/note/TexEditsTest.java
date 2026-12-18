package io.github.luanfrombrazil.kvasir.note;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TexEditsTest {

    /** Applies the edit and marks the selection with [ ] or the cursor with |. */
    private static String apply(String text, TexEdits.Edit edit) {
        String result = text.substring(0, edit.start()) + edit.text() + text.substring(edit.end());
        if (edit.selectStart() == edit.selectEnd()) {
            return result.substring(0, edit.selectStart()) + "|" + result.substring(edit.selectStart());
        }
        return result.substring(0, edit.selectStart()) + "[" + result.substring(edit.selectStart(), edit.selectEnd())
                + "]" + result.substring(edit.selectEnd());
    }

    @Test
    void boldLeavesTheCursorInsideTheBraces() {
        assertEquals("a \\textbf{|} b", apply("a  b", TexEdits.wrap("a  b", 2, 2, "\\textbf{", "}")));
        assertEquals("a \\textit{[x]} b", apply("a x b", TexEdits.wrap("a x b", 2, 3, "\\textit{", "}")));
    }

    @Test
    void mathWrapsTheSelectionOrOpensInTheMiddle() {
        assertEquals("seja $|$", apply("seja ", TexEdits.wrap("seja ", 5, 5, "$", "$")));
        assertEquals("\\[\n  [x^2]\n\\]", apply("x^2", TexEdits.wrap("x^2", 0, 3, "\\[\n  ", "\n\\]")));
    }

    @Test
    void aHeadingTakesTheLineAndChangesLevel() {
        String text = "antes\nRegra da cadeia\ndepois";
        assertEquals("antes\n\\section{Regra da cadeia|}\ndepois",
                apply(text, TexEdits.heading(text, 10, 10, TexEdits.Heading.SECTION)));
        String section = "antes\n\\section{Regra}\ndepois";
        assertEquals("antes\n\\subsection{Regra|}\ndepois",
                apply(section, TexEdits.heading(section, 8, 8, TexEdits.Heading.SUBSECTION)));
        assertEquals("antes\nRegra|\ndepois",
                apply(section, TexEdits.heading(section, 8, 8, TexEdits.Heading.TEXT)));
        assertEquals("\\paragraph{|}", apply("", TexEdits.heading("", 0, 0, TexEdits.Heading.PARAGRAPH)));
        String part = "uma regra útil";
        assertEquals("uma \\subsubsection{[regra]} útil",
                apply(part, TexEdits.heading(part, 4, 9, TexEdits.Heading.SUBSUBSECTION)));
    }

    @Test
    void aFigureGoesOnItsOwnLinesWithTheCursorInTheCaption() {
        String text = "texto";
        String result = apply(text, TexEdits.figure(text, 5, "grafico.png", "grafico"));
        assertEquals("texto\n\\begin{figure}[h]\n  \\centering\n  \\includegraphics[width=0.8\\linewidth]{grafico.png}\n"
                + "  \\caption{|}\n  \\label{fig:grafico}\n\\end{figure}\n", result);
    }

    @Test
    void citeWritesTheKey() {
        assertEquals("ver \\cite{stewart2013}|", apply("ver ", TexEdits.cite("ver ", 4, 4, "stewart2013")));
    }

    @Test
    void graphicxIsFoundAloneOrWithOthers() {
        assertTrue(TexEdits.loadsGraphicx("\\usepackage{graphicx}"));
        assertTrue(TexEdits.loadsGraphicx("\\usepackage[draft]{xcolor,graphicx}"));
        assertFalse(TexEdits.loadsGraphicx("% \\usepackage{graphicx}"));
        assertFalse(TexEdits.loadsGraphicx("\\usepackage{amsmath}"));
    }

    @Test
    void imageNamesArePlainAndNew() {
        assertEquals("grafico-da-funcao.png", TexEdits.imageName("Gráfico da função.PNG", Set.of()));
        assertEquals("grafico-2.png", TexEdits.imageName("grafico.png", Set.of("grafico.png")));
    }
}
