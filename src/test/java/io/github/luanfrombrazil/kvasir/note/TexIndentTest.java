package io.github.luanfrombrazil.kvasir.note;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TexIndentTest {

    private static String apply(String text, TexEdits.Edit edit) {
        return text.substring(0, edit.start()) + edit.text() + text.substring(edit.end());
    }

    @Test
    void reformatNestsTheEnvironments() {
        String messy = """
                \\begin{document}
                    \\section{A}
                \\begin{itemize}
                \\item um
                      \\begin{enumerate}
                \\item dois
                \\end{enumerate}
                    \\end{itemize}
                  \t
                \\[
                x
                \\]
                \\begin{verbatim}
                   fica   como está
                \\end{verbatim}
                \\end{document}""";
        String nested = """
                \\begin{document}
                \\section{A}
                \\begin{itemize}
                  \\item um
                  \\begin{enumerate}
                    \\item dois
                  \\end{enumerate}
                \\end{itemize}

                \\[
                  x
                \\]
                \\begin{verbatim}
                   fica   como está
                \\end{verbatim}
                \\end{document}""";
        assertEquals(nested, TexIndent.reformat(messy));
        assertEquals(nested, TexIndent.reformat(nested));
    }

    @Test
    void anEndGoesUnderItsBegin() {
        String text = "\\begin{itemize}\n  \\begin{enumerate}\n    \\item a\n    \\end{enumerate}";
        int caret = text.length();
        TexEdits.Edit edit = TexIndent.alignEnd(text, caret);
        assertEquals("\\begin{itemize}\n  \\begin{enumerate}\n    \\item a\n  \\end{enumerate}", apply(text, edit));
        assertEquals(text.length() - 2, edit.selectStart());
        assertNull(TexIndent.alignEnd("\\begin{a}\n\\end{a}", 16));
        assertNull(TexIndent.alignEnd("texto \\end{a}", 5));
    }

    @Test
    void tabMovesTheLinesInAndOut() {
        String text = "a\n  b\nc";
        TexEdits.Edit in = TexIndent.shift(text, 0, text.length(), false);
        assertEquals("  a\n    b\n  c", apply(text, in));
        TexEdits.Edit out = TexIndent.shift(text, 2, 5, true);
        assertEquals("a\nb\nc", apply(text, out));
        TexEdits.Edit plain = TexIndent.shift(text, 1, 1, false);
        assertEquals("a  \n  b\nc", apply(text, plain));
        TexEdits.Edit back = TexIndent.shift(text, 5, 5, true);
        assertEquals("a\nb\nc", apply(text, back));
        assertEquals(3, back.selectStart());
    }

    @Test
    void pastedLinesKeepTheirNestingAtTheIndentOfThePlace() {
        String clip = "\\begin{itemize}\r\n      \\item a\r\n    \\end{itemize}";
        assertEquals("\\begin{itemize}\n      \\item a\n    \\end{itemize}", TexIndent.pasted(clip, "    "));
        String deep = "x\n        y\n          z";
        assertEquals("x\n  y\n    z", TexIndent.pasted(deep, "  "));
        assertEquals("só uma", TexIndent.pasted("só uma", "    "));
    }

    @Test
    void linesCopiedWithTheirSpacesKeepTheirDepthAgainstTheFirst() {
        String clip = "  \\item a\n    \\item dentro\n      \\item mais dentro";
        assertEquals("\\item a\n      \\item dentro\n        \\item mais dentro", TexIndent.pasted(clip, "    "));
        // A paragraph copied with the spaces of its first line: the lines under it stay at the place.
        String paragraph = "    Olá\nmundo\nde novo";
        assertEquals("Olá\n    mundo\n    de novo", TexIndent.pasted(paragraph, "    "));
    }
}
