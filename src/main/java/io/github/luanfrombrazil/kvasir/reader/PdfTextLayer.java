package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;

import java.util.List;
import java.util.function.Consumer;

/**
 * The layer over the picture of a PDF page where its text is selected by dragging and its marks
 * are drawn, as the EPUB's {@link SelectionLayer} does over its paragraphs. A range here is the
 * page (as its chapter), block 0, and the characters of the page's text.
 */
final class PdfTextLayer extends Pane {


    /** What the layer asks of the document. */
    interface Source {
        /** The text of the page, maybe later, once it is read. */
        void text(int page, Consumer<PdfText.Page> then);

        /** The marks to draw, on every page. */
        List<Pages.Mark> marks();

        /** A selection starts here: the other pages let go of theirs. */
        void selecting(PdfTextLayer layer);

        /** A right click on the selection of this page: the reader shows its menu. */
        void selected(PdfTextLayer layer, SelectionLayer.Selected selection);
    }

    private final int page;
    private final Source source;
    private final Pane marks = new Pane();
    private final Pane selection = new Pane();
    private PdfText.Page text;
    private boolean asked;
    private int anchor = -1;
    private int start;
    private int end;

    PdfTextLayer(int page, Source source) {
        this.page = page;
        this.source = source;
        marks.setMouseTransparent(true);
        selection.setMouseTransparent(true);
        marks.setManaged(false);
        selection.setManaged(false);
        getChildren().setAll(marks, selection);
        setMinSize(0, 0);
        getStyleClass().add("pdf-text-layer");
        setCursor(javafx.scene.Cursor.TEXT);
        addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
            if (e.isSecondaryButtonDown()) {
                // The menu of the selection opens only with a right click on it.
                if (end > start && text != null && onSelection(e.getX(), e.getY())) {
                    String chosen = text.text().substring(start, end).strip();
                    if (!chosen.isEmpty()) {
                        source.selected(this, new SelectionLayer.Selected(
                                List.of(new SelectionLayer.Range(page, 0, start, end)), chosen,
                                e.getScreenX(), e.getScreenY()));
                    }
                    e.consume();
                }
                return;
            }
            if (!e.isPrimaryButtonDown()) {
                return;
            }
            clearSelection();
            source.selecting(this);
            readText();
            anchor = text == null ? -1 : text.indexAt(e.getX() / width(), e.getY() / height());
        });
        addEventHandler(MouseEvent.MOUSE_DRAGGED, e -> {
            if (anchor < 0 || text == null) {
                return;
            }
            int focus = text.indexAt(e.getX() / width(), e.getY() / height());
            start = Math.min(anchor, focus);
            end = Math.max(anchor, focus);
            drawSelection();
            e.consume();
        });
        addEventHandler(MouseEvent.MOUSE_RELEASED, e -> anchor = -1);
    }

    /**
     * Asks for the text of the page, once: only the pages on screen ask, so a long book in the scroll
     * does not read the text of every page before the first is drawn.
     */
    void readText() {
        if (asked) {
            return;
        }
        asked = true;
        source.text(page, read -> {
            text = read;
            drawMarks();
        });
    }

    int page() {
        return page;
    }

    /** For tests: the first line of text of the page, in this layer's coordinates, or null before it is read. */
    Bounds firstLine() {
        if (text == null || text.text().isEmpty()) {
            return null;
        }
        List<PdfText.Box> lines = text.lines(0, text.text().length());
        if (lines.isEmpty()) {
            return null;
        }
        PdfText.Box line = lines.getFirst();
        return new BoundingBox(line.left() * width(), line.top() * height(),
                (line.right() - line.left()) * width(), (line.bottom() - line.top()) * height());
    }

    void clearSelection() {
        start = end = 0;
        selection.getChildren().clear();
    }

    /** The underlines of the marks of this page, in the note's color. */
    void drawMarks() {
        marks.getChildren().clear();
        if (text == null) {
            return;
        }
        for (Pages.Mark mark : source.marks()) {
            if (mark.chapter() != page) {
                continue;
            }
            for (PdfText.Box line : text.lines(mark.start(), mark.end())) {
                double y = line.bottom() * height();
                Line underline = new Line(line.left() * width(), y, line.right() * width(), y);
                underline.setStroke(Color.web(mark.color()));
                underline.setStrokeWidth(2.2);
                marks.getChildren().add(underline);
            }
        }
    }

    private void drawSelection() {
        selection.getChildren().clear();
        for (PdfText.Box line : text.lines(start, end)) {
            Rectangle box = new Rectangle(line.left() * width(), line.top() * height(),
                    Math.max(1, (line.right() - line.left()) * width()), Math.max(1, (line.bottom() - line.top()) * height()));
            box.setFill(Palette.TEXT_SELECTION);
            selection.getChildren().add(box);
        }
    }

    private boolean onSelection(double x, double y) {
        for (javafx.scene.Node box : selection.getChildren()) {
            if (box.getBoundsInParent().contains(x, y)) {
                return true;
            }
        }
        return false;
    }

    private double width() {
        return Math.max(1, getWidth());
    }

    private double height() {
        return Math.max(1, getHeight());
    }

    private double drawnWidth = -1;
    private double drawnHeight = -1;

    @Override
    protected void layoutChildren() {
        // The page changes size with the window: the shapes follow it.
        if (getWidth() == drawnWidth && getHeight() == drawnHeight) {
            return;
        }
        drawnWidth = getWidth();
        drawnHeight = getHeight();
        drawMarks();
        if (end > start && text != null) {
            drawSelection();
        }
    }
}
