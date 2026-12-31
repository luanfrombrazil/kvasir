package io.github.luanfrombrazil.kvasir.note;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TexCompletionTest {

    private static TexCompletion.Query query(String marked) {
        int caret = marked.indexOf('|');
        return TexCompletion.query(marked.replace("|", ""), caret);
    }

    /** The text after the entry is written, with | for the cursor and ^ for the other fields. */
    private static String write(String marked, String name, List<TexCompletion.Entry> own) {
        int caret = marked.indexOf('|');
        String text = marked.replace("|", "");
        TexCompletion.Query query = TexCompletion.query(text, caret);
        TexCompletion.Entry entry = TexCompletion.suggest(query, own, Map.of()).stream()
                .filter(e -> e.name().equals(name)).findFirst().orElseThrow(() -> new AssertionError("no " + name));
        TexCompletion.Insertion insertion = TexCompletion.insert(text, caret, query, entry);
        StringBuilder after = new StringBuilder(text.substring(0, insertion.start()) + insertion.text()
                + text.substring(insertion.end()));
        List<Integer> marks = new java.util.ArrayList<>(insertion.fields());
        marks.add(insertion.caret());
        marks.sort(java.util.Comparator.reverseOrder());
        for (int at : marks) {
            after.insert(at, at == insertion.caret() ? "|" : "^");
        }
        return after.toString();
    }

    @Test
    void whatIsTypedAtTheCursor() {
        assertEquals(new TexCompletion.Query(TexCompletion.Kind.COMMAND, 4, "fr"), query("a + \\fr|"));
        assertEquals(new TexCompletion.Query(TexCompletion.Kind.ENVIRONMENT, 0, "ite"), query("\\begin{ite|"));
        assertEquals(new TexCompletion.Query(TexCompletion.Kind.CITATION, 14, "kn"), query("\\cite{stewart,kn|}"));
        assertEquals(new TexCompletion.Query(TexCompletion.Kind.LABEL, 9, ""), query("ver \\ref{|"));
        assertNull(query("texto|"));
        assertNull(query("\\textbf{texto|"));
        assertNull(query("\\\\|"));
        assertNull(query("\\fr |"));
    }

    @Test
    void theEntriesThatStartWithWhatIsTypedComeFirst() {
        List<TexCompletion.Entry> found = TexCompletion.suggest(query("\\se|"), List.of(), Map.of());
        assertEquals("\\section", found.getFirst().name());
        List<TexCompletion.Entry> inside = TexCompletion.suggest(query("\\arrow|"), List.of(), Map.of());
        assertTrue(inside.stream().anyMatch(e -> e.name().equals("\\rightarrow")));
        // The commands the note uses most go up.
        List<TexCompletion.Entry> used = TexCompletion.suggest(query("\\s|"), List.of(), Map.of("\\sigma", 9));
        assertEquals("\\sigma", used.getFirst().name());
        List<TexCompletion.Entry> greek = TexCompletion.suggest(query("\\alp|"), List.of(), Map.of());
        assertEquals("\\alpha", greek.getFirst().name());
    }

    @Test
    void anEntryWritesItsSnippetWithTheCursorInTheFirstField() {
        assertEquals("$\\frac{|}{^}$", write("$\\fra|$", "\\frac", List.of()));
        assertEquals("\\section{|}", write("\\sec|", "\\section", List.of()));
        assertEquals("a \\alpha|", write("a \\alp|", "\\alpha", List.of()));
        assertEquals("  \\begin{itemize}\n    \\item |\n  \\end{itemize}",
                write("  \\begin{ite|", "itemize", List.of()));
        assertEquals("\\begin{equation}\n  |\n\\end{equation}", write("\\begin{equ|}", "equation", List.of()));
        assertEquals("\\begin{figure}\n  \\centering\n  \\includegraphics[width=0.8\\linewidth]{|}\n  \\caption{^}\n"
                + "  \\label{fig:^}\n\\end{figure}", write("\\begin|", "\\begin{figure}", List.of()));
    }

    @Test
    void theNoteAddsItsCommandsCitationsAndLabels() {
        List<TexCompletion.Entry> own = TexCompletion.own("\\newcommand{\\R}{\\mathbb{R}}\n\\newcommand{\\norm}[1]{\\|#1\\|}",
                "\\DeclareMathOperator{\\sen}{sen}");
        assertEquals("\\norm{|}", write("\\nor|", "\\norm", own));
        assertTrue(TexCompletion.suggest(query("\\R|"), own, Map.of()).stream().anyMatch(e -> e.name().equals("\\R")));
        assertEquals("\\sen|", write("\\se|", "\\sen", own));
        List<TexCompletion.Entry> keys = List.of(new TexCompletion.Entry("knuth1984", "The TeXbook", "knuth1984", 1));
        assertEquals("\\cite{stewart,knuth1984}|", write("\\cite{stewart,kn|}", "knuth1984", keys));
        assertEquals("\\cite{knuth1984}|", write("\\cite{kn|", "knuth1984", keys));
        assertEquals("\\cite{knuth1984|,stewart}", write("\\cite{kn|,stewart}", "knuth1984", keys));
        assertEquals("\\cite{apostol,knuth1984|,stewart}", write("\\cite{apostol,kn|,stewart}", "knuth1984", keys));
        List<TexCompletion.Entry> labels = TexCompletion.labels("\\label{eq:cadeia} e \\label{fig:grafico}");
        assertEquals("ver \\ref{fig:grafico}|", write("ver \\ref{gra|}", "fig:grafico", labels));
    }
}
