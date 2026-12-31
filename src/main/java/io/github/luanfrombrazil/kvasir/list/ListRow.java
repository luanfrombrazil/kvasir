package io.github.luanfrombrazil.kvasir.list;

import javafx.scene.paint.Color;

import java.util.Map;

/**
 * What the list shows of a card: one line, with a cell per column. Like the board, the list never
 * sees the model's Card.
 *
 * @param cells by column key; a column the card has no value for is missing, and shows "—"
 */
public record ListRow(String id, String title, Map<String, Cell> cells) {

    /**
     * @param text     what the cell shows
     * @param order    what it sorts by: a number, a day or the text itself
     * @param color    for a state: the text goes in a pill with a dot of this color; or null
     * @param icon     an icon before the text, or null
     * @param progress a bar before the text, from 0 to 1, or null
     */
    public record Cell(String text, Comparable<?> order, Color color, String icon, Double progress) {

        public Cell(String text, Comparable<?> order, Color color) {
            this(text, order, color, null, null);
        }

        public Cell(String text) {
            this(text, text == null ? null : text.toLowerCase(java.util.Locale.ROOT), null);
        }

        public Cell withIcon(String name) {
            return new Cell(text, order, color, name, progress);
        }

        public Cell withProgress(double value) {
            return new Cell(text, order, color, icon, value);
        }
    }
}
