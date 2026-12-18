package io.github.luanfrombrazil.kvasir.note;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The figures of pictures dropped in the .tex: | for the cursor, ^ for the places Tab goes to. */
class TexFiguresTest {

    private static String drop(String marked, String... names) {
        int caret = marked.indexOf('|');
        String text = marked.replace("|", "");
        List<String[]> pictures = java.util.Arrays.stream(names)
                .map(n -> new String[]{n, n.substring(0, n.lastIndexOf('.'))}).toList();
        TexEdits.WithFields figures = TexEdits.figures(text, caret, pictures);
        TexEdits.Edit edit = figures.edit();
        StringBuilder after = new StringBuilder(text.substring(0, edit.start()) + edit.text() + text.substring(edit.end()));
        List<Integer> marks = new java.util.ArrayList<>(figures.fields());
        marks.add(edit.selectStart());
        marks.sort(java.util.Comparator.reverseOrder());
        for (int at : marks) {
            after.insert(at, at == edit.selectStart() ? "|" : "^");
        }
        return after.toString();
    }

    private static final String FIGURE = """
            \\begin{figure}[h]
              \\centering
              \\includegraphics[width=0.8\\linewidth]{grafico.png}
              \\caption{|}
              \\label{fig:grafico^}
            \\end{figure}""";

    @Test
    void aPictureDroppedOnAnEmptyLineTakesIt() {
        assertEquals("antes\n" + FIGURE + "\ndepois", drop("antes\n|\ndepois", "grafico.png"));
    }

    @Test
    void aPictureDroppedInTheMiddleOfALineGoesUnderIt() {
        assertEquals("um texto\n" + FIGURE + "\nfim", drop("um |texto\nfim", "grafico.png"));
    }

    @Test
    void aPictureDroppedAtTheStartOfALineGoesAboveIt() {
        assertEquals(FIGURE + "\ntexto", drop("|texto", "grafico.png"));
    }

    @Test
    void theFigureTakesTheIndentOfThePlace() {
        String inside = drop("\\begin{itemize}\n  \\item um|\n\\end{itemize}", "grafico.png");
        assertTrue(inside.contains("\n  \\begin{figure}[h]\n    \\centering\n"), inside);
        String opened = drop("\\begin{center}|", "grafico.png");
        assertTrue(opened.startsWith("\\begin{center}\n  \\begin{figure}[h]"), opened);
    }

    @Test
    void eachPictureGetsItsFigure() {
        String two = drop("|", "a.png", "b.jpg");
        assertTrue(two.contains("{a.png}\n  \\caption{|}\n  \\label{fig:a^}"), two);
        assertTrue(two.contains("{b.jpg}\n  \\caption{^}\n  \\label{fig:b^}"), two);
    }

    @Test
    void onlyPicturesAreTaken() {
        assertTrue(TexEdits.picture("Foto.JPEG"));
        assertTrue(TexEdits.picture("diagrama.svg"));
        assertFalse(TexEdits.picture("notas.txt"));
        assertFalse(TexEdits.picture("livro.epub"));
    }
}
