package io.github.luanfrombrazil.kvasir.note;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Enter in the .tex: the text before and after, with | for the cursor. */
class TexEnterTest {

    private static String enter(String marked) {
        int caret = marked.indexOf('|');
        String text = marked.substring(0, caret) + marked.substring(caret + 1);
        TexEdits.Edit edit = TexEnter.enter(text, caret);
        String after = text.substring(0, edit.start()) + edit.text() + text.substring(edit.end());
        return after.substring(0, edit.selectStart()) + "|" + after.substring(edit.selectStart());
    }

    @Test
    void enterLeavesTheBracesOfATitle() {
        assertEquals("\\section{Titulo}\n|", enter("\\section{Titulo|}"));
        assertEquals("\\section{Titulo}\n|", enter("\\section{Tit|ulo}"));
        assertEquals("\\subsection*{A}\n|", enter("\\subsection*{A|}"));
        assertEquals("  \\paragraph{A}\n  |texto", enter("  \\paragraph{A|} texto"));
        assertEquals("\\chapter[curto]{Longo}\n|", enter("\\chapter[curto]{Lon|go}"));
    }

    @Test
    void enterLeavesTheBracesOfAnyCommand() {
        assertEquals("Ver \\cite{knuth}\n|", enter("Ver \\cite{knuth|}"));
        assertEquals("\\textbf{x \\emph{y}}\n|", enter("\\textbf{x \\emph{y}|}"));
        assertEquals("\\textbf{x \\emph{y}\n|}", enter("\\textbf{x \\emph{y|}}"));
    }

    @Test
    void enterGoesToTheNextEmptyBraces() {
        assertEquals("\\href{url}{|}", enter("\\href{url|}{}"));
        assertEquals("$\\frac{a}{|}$", enter("$\\frac{a|}{}$"));
    }

    @Test
    void aDollarWrittenAsItIsOpensNoMath() {
        assertEquals("\\begin{verbatim}\ncusta $5\n\\end{verbatim}\nTexto\n|depois $x$",
                enter("\\begin{verbatim}\ncusta $5\n\\end{verbatim}\nTexto|depois $x$"));
        assertEquals("Use \\verb+$+ e\n|depois $x$", enter("Use \\verb+$+ e|depois $x$"));
        assertEquals("\\begin{verbatim}\ncusta $5\n|e $6\n\\end{verbatim}",
                enter("\\begin{verbatim}\ncusta $5|e $6\n\\end{verbatim}"), "inside, Enter only breaks the line");
    }

    @Test
    void enterLeavesTheMath() {
        assertEquals("a $x^2$\n|", enter("a $x^|2$"));
        assertEquals("$$x$$\n|", enter("$$x|$$"));
        assertEquals("\\(x\\)\n|", enter("\\(x|\\)"));
        assertEquals("\\[\n  x\n\\]\n|", enter("\\[\n  x|\n\\]"));
        assertEquals("$\\frac{1}{2}$\n|", enter("$\\frac{1|}{2}$"));
        assertEquals("\\$ 5\n|", enter("\\$ 5|"));
        assertEquals("$a \\) b$\n|", enter("$a \\) b|$"));
    }

    @Test
    void displayEnvironmentsKeepTheLineBreak() {
        assertEquals("\\begin{equation}\n  a\n  |\n\\end{equation}", enter("\\begin{equation}\n  a|\n\\end{equation}"));
        assertEquals("\\begin{align}\n  \\frac{a}{b}\n  |\n\\end{align}",
                enter("\\begin{align}\n  \\frac{a}{b}|\n\\end{align}"));
    }

    @Test
    void enterContinuesAndEndsAList() {
        assertEquals("\\begin{itemize}\n  \\item um\n  \\item |\n\\end{itemize}",
                enter("\\begin{itemize}\n  \\item um|\n\\end{itemize}"));
        assertEquals("\\begin{itemize}\n  \\item um\n\\end{itemize}\n|",
                enter("\\begin{itemize}\n  \\item um\n  \\item |\n\\end{itemize}"));
        assertEquals("\\begin{itemize}\n  \\item \\textbf{a}\n  \\item |\n\\end{itemize}",
                enter("\\begin{itemize}\n  \\item \\textbf{a|}\n\\end{itemize}"));
        assertEquals("\\begin{enumerate}\n  \\item a\n  \\begin{itemize}\n    \\item b\n  \\end{itemize}\n  |\n\\end{enumerate}",
                enter("\\begin{enumerate}\n  \\item a\n  \\begin{itemize}\n    \\item b\n    \\item |\n  \\end{itemize}\n\\end{enumerate}"));
    }

    @Test
    void enterKeepsTheIndentAndNestsAfterABegin() {
        assertEquals("    texto\n    |", enter("    texto|"));
        assertEquals("\\begin{figure}\n  |", enter("\\begin{figure}|"));
        assertEquals("texto {solto\n|}", enter("texto {solto|}"));
        assertEquals("% \\section{a\n|}", enter("% \\section{a|}"));
    }
}
