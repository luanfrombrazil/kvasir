package io.github.luanfrombrazil.kvasir.note;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Tables in the .tex: [ and ] around the selection, @ for the cursor alone. */
class TexTableTest {

    private static String show(String text, TexEdits.Edit edit) {
        String after = text.substring(0, edit.start()) + edit.text() + text.substring(edit.end());
        if (edit.selectStart() == edit.selectEnd()) {
            return after.substring(0, edit.selectStart()) + "@" + after.substring(edit.selectStart());
        }
        return after.substring(0, edit.selectStart()) + "[" + after.substring(edit.selectStart(), edit.selectEnd()) + "]"
                + after.substring(edit.selectEnd());
    }

    private static String move(String marked, TexTable.Move move) {
        int caret = marked.indexOf('@');
        String text = marked.replace("@", "");
        TexEdits.Edit edit = TexTable.move(text, caret, move);
        return edit == null ? null : show(text, edit);
    }

    private static final String TABLE = """
            \\begin{table}[h]
              \\centering
              \\begin{tabular}{|l|l|l|}
                \\hline
                · & · & · \\\\
                \\hline
                · & · & · \\\\
                \\hline
              \\end{tabular}
              \\caption{}
              \\label{tab:}
            \\end{table}""";

    @Test
    void aNewTableHasAPlaceholderInEachCell() {
        TexEdits.Edit edit = TexTable.create("antes\n\ndepois", 6, 2, 3);
        assertEquals("antes\n" + TABLE.replaceFirst("·", "[·]") + "\ndepois", show("antes\n\ndepois", edit));
        TexEdits.Edit middle = TexTable.create("um texto", 3, 1, 1);
        assertEquals("um texto\n\\begin{table}[h]", show("um texto", middle).substring(0, 25));
    }

    @Test
    void tabGoesToTheNextCellAndAlignsTheColumns() {
        String typed = TABLE.replaceFirst("·", "Nome@");
        String next = move(typed, TexTable.Move.NEXT);
        assertEquals(TABLE.replace("    · & · & · \\\\\n    \\hline\n    · & · & ·",
                "    Nome & [·] & · \\\\\n    \\hline\n    ·    & · & ·"), next);
    }

    @Test
    void shiftTabGoesBackAndEnterGoesDown() {
        String second = TABLE.replaceFirst("· & ·", "· & @·");
        assertEquals(TABLE.replaceFirst("·", "[·]"), move(second, TexTable.Move.PREVIOUS));
        String down = move(second, TexTable.Move.DOWN);
        assertEquals(TABLE.replace("    · & · & · \\\\\n    \\hline\n    · & · & ·",
                "    · & · & · \\\\\n    \\hline\n    · & [·] & ·"), down);
    }

    @Test
    void tabInTheLastCellMakesANewRow() {
        int last = TABLE.lastIndexOf("· \\\\");
        String marked = TABLE.substring(0, last + 1) + "@" + TABLE.substring(last + 1);
        String grown = move(marked, TexTable.Move.NEXT);
        assertEquals(TABLE.replace("    \\hline\n  \\end{tabular}",
                "    \\hline\n    [·] & · & · \\\\\n    \\hline\n  \\end{tabular}"), grown);
    }

    @Test
    void outsideTheCellsNothingMoves() {
        assertNull(move(TABLE.replace("\\caption{}", "\\caption{@}"), TexTable.Move.NEXT));
        assertNull(move(TABLE.replaceFirst("\\\\hline", "\\\\hline@"), TexTable.Move.NEXT));
        assertNull(move("texto@", TexTable.Move.DOWN));
    }

    @Test
    void theCellsLeftWithTheDotComeOutEmpty() {
        String filled = TABLE.replaceFirst("·", "Nome").replace("\\caption{}", "\\caption{Um · no texto}");
        String compiled = TexTable.blankPlaceholders(filled);
        assertEquals(filled.length(), compiled.length());
        assertEquals(filled.lines().count(), compiled.lines().count());
        assertEquals(false, compiled.substring(0, compiled.indexOf("\\end{tabular}")).contains("·"));
        assertEquals(true, compiled.contains("Nome & "));
        assertEquals(true, compiled.contains("\\caption{Um · no texto}"));
        assertEquals("sem tabela · aqui", TexTable.blankPlaceholders("sem tabela · aqui"));
    }

    @Test
    void anEditInACellWithTheDotFindsIt() {
        int dot = TABLE.indexOf("·");
        assertEquals(dot, TexTable.placeholderAt(TABLE, dot + 1, dot + 1));
        assertEquals(dot, TexTable.placeholderAt(TABLE, dot, dot));
        assertEquals(-1, TexTable.placeholderAt(TABLE, dot, dot + 1));
        String filled = TABLE.replaceFirst("·", "Nome");
        assertEquals(-1, TexTable.placeholderAt(filled, filled.indexOf("Nome") + 4, filled.indexOf("Nome") + 4));
        int caption = TABLE.indexOf("\\caption{") + 9;
        assertEquals(-1, TexTable.placeholderAt(TABLE, caption, caption));
    }
}
