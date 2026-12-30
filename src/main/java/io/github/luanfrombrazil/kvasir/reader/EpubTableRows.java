package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.reader.EpubTable.Cell;
import io.github.luanfrombrazil.kvasir.reader.EpubTable.Piece;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.scene.Node;
import javafx.scene.control.ScrollBar;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontPosture;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

/**
 * A table set as in a book: a thick rule over and under it, a thin one under the header and none
 * between the columns. Each row is a node of its own, so a page never ends in the middle of one.
 */
final class EpubTableRows {

    /** On a row under the header: what the page that starts with it shows again on top. */
    static final String REPEAT = "kvasir.repeat";

    record Repeat(Supplier<Region> header, double height) {
    }

    private static final double SMALLEST = 0.56;

    private final EpubTable table;
    private final List<EpubBook.Block> blocks;
    private final int chapter;
    private final String family;
    private final Color ink;
    private final double width;
    private final double size;
    /** The size of the text of the table, and the room between its columns and around its rows. */
    private final double textSize;
    private final double gutter;
    private final double pad;
    private final double[] columns;
    private final double tableWidth;
    private final double[] heights;
    /** How far a table wider than the page is moved to the left. */
    private final DoubleProperty shift = new SimpleDoubleProperty();

    EpubTableRows(EpubTable table, List<EpubBook.Block> blocks, int chapter, ReaderSettings settings, double width) {
        this.table = table;
        this.blocks = blocks;
        this.chapter = chapter;
        this.width = width;
        family = settings.style().body();
        ink = settings.theme().ink();
        size = settings.size();
        pad = size * 0.28;
        double[] narrowest = new double[table.columns()];
        double[] widest = new double[table.columns()];
        measure(narrowest, widest);
        double least = Arrays.stream(narrowest).sum();
        // Tight tables give up room between the columns before the text gets small.
        double gaps = table.columns() - 1;
        gutter = size * (width - size * 0.9 * gaps < least * 0.75 ? 0.5 : 0.9);
        double room = width - gutter * gaps;
        // The text shrinks until the longest words fit; past the smallest size, the table scrolls.
        double scale = Math.max(SMALLEST, Math.min(0.86, room / Math.max(1, least) * 0.995));
        textSize = size * scale;
        columns = share(narrowest, widest, scale, room);
        tableWidth = Arrays.stream(columns).sum() + gutter * (table.columns() - 1);
        heights = heights();
    }

    /** The narrowest and the widest each column can be, with the text at the size of the page. */
    private void measure(double[] narrowest, double[] widest) {
        Text probe = new Text();
        for (boolean spanning : new boolean[]{false, true}) {
            for (Cell cell : table.cells()) {
                if (spanning != cell.columns() > 1 || table.isSection(cell.row())) {
                    continue;
                }
                double word = 0;
                double line = 0;
                double longest = 0;
                int block = -1;
                for (Piece piece : cell.pieces()) {
                    probe.setFont(font(piece, size, cell.row()));
                    String text = text(piece);
                    probe.setText(text);
                    line = (piece.block() == block ? line : 0) + probe.getLayoutBounds().getWidth();
                    longest = Math.max(longest, line);
                    block = piece.block();
                    // The widest word is among the longest ones. A line never breaks after a hyphen.
                    for (String candidate : Arrays.stream(text.split("\\s+"))
                            .sorted((a, b) -> b.length() - a.length()).limit(3).toList()) {
                        probe.setText(candidate);
                        word = Math.max(word, probe.getLayoutBounds().getWidth());
                    }
                }
                int to = Math.min(table.columns(), cell.column() + cell.columns());
                double haveWord = 0;
                double haveLine = 0;
                for (int c = cell.column(); c < to; c++) {
                    haveWord += narrowest[c];
                    haveLine += widest[c];
                }
                // What a cell over many columns still needs is shared by them.
                for (int c = cell.column(); c < to; c++) {
                    narrowest[c] += Math.max(0, word + 2 - haveWord) / (to - cell.column());
                    widest[c] += Math.max(0, longest + 2 - haveLine) / (to - cell.column());
                }
            }
        }
    }

    private static double[] share(double[] narrowest, double[] widest, double scale, double room) {
        double[] columns = new double[narrowest.length];
        double least = Arrays.stream(narrowest).sum() * scale;
        double most = Arrays.stream(widest).sum() * scale;
        for (int i = 0; i < columns.length; i++) {
            double more = Math.max(0, widest[i] - narrowest[i]) * scale;
            double part = most <= room ? 1 : least >= room ? 0 : (room - least) / (most - least);
            columns[i] = Math.max(8, narrowest[i] * scale + more * part);
        }
        return columns;
    }

    private double[] heights() {
        double[] found = new double[table.rows()];
        Arrays.fill(found, textSize + pad * 2);
        for (boolean spanning : new boolean[]{false, true}) {
            for (Cell cell : table.cells()) {
                if (spanning != cell.rows() > 1) {
                    continue;
                }
                double needed = pad * 2;
                for (TextFlow flow : flows(cell)) {
                    needed += Math.ceil(flow.prefHeight(widthOf(cell)));
                }
                double have = 0;
                for (int row = cell.row(); row < cell.row() + cell.rows(); row++) {
                    have += found[row];
                }
                found[cell.row() + cell.rows() - 1] += Math.max(0, needed - have);
            }
        }
        return found;
    }

    private double widthOf(Cell cell) {
        if (table.isSection(cell.row())) {
            return tableWidth;
        }
        double total = -gutter;
        for (int c = cell.column(); c < Math.min(table.columns(), cell.column() + cell.columns()); c++) {
            total += columns[c] + gutter;
        }
        return Math.ceil(total);
    }

    /** The text of a cell: one flow for each of its paragraphs. */
    private List<TextFlow> flows(Cell cell) {
        List<TextFlow> flows = new ArrayList<>();
        int from = 0;
        while (from < cell.pieces().size()) {
            int block = cell.pieces().get(from).block();
            TextFlow flow = new TextFlow();
            int to = from;
            while (to < cell.pieces().size() && cell.pieces().get(to).block() == block) {
                Piece piece = cell.pieces().get(to++);
                Text text = new Text(text(piece));
                text.setFont(font(piece, textSize, cell.row()));
                text.setFill(ink);
                flow.getChildren().add(text);
            }
            int start = cell.pieces().get(from).from();
            EpubColumn.selectable(flow, chapter, block, blocks.get(block).text(), start, cell.pieces().get(to - 1).to(), -start);
            flow.setManaged(false);
            flows.add(flow);
            from = to;
        }
        return flows;
    }

    private String text(Piece piece) {
        return blocks.get(piece.block()).text().substring(piece.from(), piece.to());
    }

    private Font font(Piece piece, double size, int row) {
        boolean header = row < table.headerRows();
        return Font.font(family, header || piece.bold() ? FontWeight.BOLD : FontWeight.NORMAL,
                !header && (piece.italic() || table.isSection(row)) ? FontPosture.ITALIC : FontPosture.REGULAR, size);
    }

    /** The rows, from top to bottom, and a scroll bar when the table is wider than the page. */
    List<Region> rows() {
        List<Region> rows = new ArrayList<>();
        double header = 0;
        for (int row = 0; row < table.headerRows(); row++) {
            header += heights[row];
        }
        Repeat repeat = table.headerRows() == 0 ? null : new Repeat(this::header, header);
        for (int row = 0; row < table.rows(); row++) {
            Region node = row(row);
            int next = row + 1;
            // The header stays with the first row, and the rows a cell joins stay together.
            if (row < table.headerRows() || table.isSection(row) && next < table.rows()
                    || table.cells().stream().anyMatch(c -> c.row() < next && c.row() + c.rows() > next)) {
                node.getStyleClass().add(EpubColumn.KEEP);
            }
            if (row >= table.headerRows() && repeat != null) {
                node.getProperties().put(REPEAT, repeat);
            }
            rows.add(node);
        }
        if (tableWidth > width + 1) {
            rows.getLast().getStyleClass().add(EpubColumn.KEEP);
            ScrollBar bar = new ScrollBar();
            bar.setMax(tableWidth - width);
            bar.setVisibleAmount((tableWidth - width) * width / tableWidth);
            bar.valueProperty().bindBidirectional(shift);
            bar.setMaxWidth(width);
            rows.add(bar);
        }
        return rows;
    }

    private Region header() {
        Pane all = new Pane();
        double y = 0;
        for (int row = 0; row < table.headerRows(); row++) {
            Region node = row(row);
            node.resizeRelocate(0, y, width, heights[row]);
            node.setManaged(false);
            all.getChildren().add(node);
            y += heights[row];
        }
        all.setPrefSize(width, y);
        return all;
    }

    private Region row(int row) {
        Pane content = new Pane();
        content.setManaged(false);
        if (row == 0) {
            content.getChildren().add(rule(0, 1.6));
        }
        if (row == table.headerRows() - 1) {
            content.getChildren().add(rule(heights[row] - 0.8, 0.8));
        }
        if (row == table.rows() - 1) {
            content.getChildren().add(rule(heights[row] - 1.6, 1.6));
        }
        for (Cell cell : table.cells()) {
            if (cell.row() != row) {
                continue;
            }
            double x = 0;
            for (int c = 0; c < cell.column(); c++) {
                x += columns[c] + gutter;
            }
            double y = pad;
            for (TextFlow flow : flows(cell)) {
                double height = Math.ceil(flow.prefHeight(widthOf(cell)));
                flow.resizeRelocate(x, y, widthOf(cell), height);
                content.getChildren().add(flow);
                y += height;
            }
        }
        Pane node = new Pane(content);
        node.getStyleClass().add("reader-table-row");
        node.setMinSize(width, heights[row]);
        node.setPrefSize(width, heights[row]);
        node.setMaxSize(width, heights[row]);
        content.resizeRelocate(Math.max(0, Math.floor((width - tableWidth) / 2)), 0, tableWidth, heights[row]);
        if (tableWidth > width + 1) {
            // Only the sides are cut: a cell over many rows goes on below its own.
            node.setClip(new Rectangle(0, -1, width, Arrays.stream(heights).sum() + 2));
            content.translateXProperty().bind(shift.negate());
            node.addEventHandler(ScrollEvent.SCROLL, e -> {
                if (Math.abs(e.getDeltaX()) > Math.abs(e.getDeltaY())) {
                    shift.set(Math.max(0, Math.min(tableWidth - width, shift.get() - e.getDeltaX())));
                    e.consume();
                }
            });
        }
        return node;
    }

    private Node rule(double y, double thickness) {
        Rectangle rule = new Rectangle(0, y, tableWidth, thickness);
        rule.setFill(ink);
        return rule;
    }
}
