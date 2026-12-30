package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Line;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.PathElement;
import javafx.scene.text.HitInfo;
import javafx.scene.text.TextFlow;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The layer over the text of a book where it is selected by dragging the mouse, and where the
 * marks are drawn as an underline in the note's color (D-86). It sits over the paragraphs of a
 * chapter and works with their places in the book, never with what is on the screen.
 */
final class SelectionLayer extends Pane {

    /** Part of one paragraph: its index in the chapter and the characters, end excluded. */
    record Range(int chapter, int block, int start, int end) {
    }

    /** What was selected, and where the right click was, to put the menu there. */
    record Selected(List<Range> ranges, String text, double screenX, double screenY) {
    }

    static final String CHAPTER = "kvasir.chapter";
    static final String BLOCK = "kvasir.block";
    static final String OFFSET = "kvasir.offset";
    static final String TEXT = "kvasir.text";
    /** The characters of the block a text shows: a paragraph may be set as more than one. */
    static final String FROM = "kvasir.from";
    static final String TO = "kvasir.to";

    private final List<TextFlow> flows = new ArrayList<>();
    private final Pane selection = new Pane();
    private final Pane marks = new Pane();
    private Consumer<Selected> onSelect = s -> {
    };
    private TextFlow anchorFlow;
    private int anchorIndex;
    private List<Range> current = List.of();

    SelectionLayer() {
        setMouseTransparent(true);
        setManaged(false);
        selection.setMouseTransparent(true);
        marks.setMouseTransparent(true);
        getChildren().setAll(marks, selection);
    }

    void onSelect(Consumer<Selected> listener) {
        onSelect = listener;
    }

    /** The paragraphs of the column under the layer, in their order. */
    void setFlows(List<TextFlow> paragraphs) {
        flows.clear();
        flows.addAll(paragraphs);
        clearSelection();
    }

    /** Listens to the mouse on the node that holds the text. */
    void attach(Node host) {
        host.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
            if (e.isSecondaryButtonDown()) {
                // The menu of the selection opens only with a right click on it.
                if (!current.isEmpty() && onSelection(e.getSceneX(), e.getSceneY())) {
                    onSelect.accept(new Selected(current, text(current), e.getScreenX(), e.getScreenY()));
                    e.consume();
                }
                return;
            }
            if (!e.isPrimaryButtonDown()) {
                return;
            }
            clearSelection();
            TextFlow flow = flowAt(e.getSceneX(), e.getSceneY());
            anchorFlow = flow;
            anchorIndex = flow == null ? 0 : charAt(flow, e.getSceneX(), e.getSceneY());
        });
        host.addEventHandler(MouseEvent.MOUSE_DRAGGED, e -> {
            if (anchorFlow == null) {
                return;
            }
            TextFlow flow = flowAt(e.getSceneX(), e.getSceneY());
            if (flow != null) {
                select(flow, charAt(flow, e.getSceneX(), e.getSceneY()));
            }
            e.consume();
        });
        host.addEventHandler(MouseEvent.MOUSE_RELEASED, e -> anchorFlow = null);
    }

    private boolean onSelection(double sceneX, double sceneY) {
        for (Node box : selection.getChildren()) {
            if (box.localToScene(box.getBoundsInLocal()).contains(sceneX, sceneY)) {
                return true;
            }
        }
        return false;
    }

    void clearSelection() {
        current = List.of();
        selection.getChildren().clear();
    }

    /** The underlines of the marks of this chapter; called again after every turn of page. */
    void drawMarks(List<Pages.Mark> chapterMarks) {
        marks.getChildren().clear();
        for (Pages.Mark mark : chapterMarks) {
            for (double[] line : lines(mark.chapter(), mark.block(), mark.start(), mark.end())) {
                Line underline = new Line(line[0], line[3] - 1, line[2], line[3] - 1);
                underline.setStroke(Color.web(mark.color()));
                underline.setStrokeWidth(2.2);
                marks.getChildren().add(underline);
            }
        }
    }

    /** Where the first line of a mark is, down the column; -1 when it is not here. */
    double topOf(Pages.Mark mark) {
        List<double[]> lines = lines(mark.chapter(), mark.block(), mark.start(), mark.end());
        if (lines.isEmpty()) {
            // A mark before the text of its flow (the number of a section is drawn but not selectable):
            // the top of the flow that shows the block.
            for (TextFlow flow : flows) {
                if (chapter(flow) == mark.chapter() && block(flow) == mark.block()) {
                    var bounds = sceneToLocal(flow.localToScene(flow.getLayoutBounds()));
                    if (bounds != null) {
                        return bounds.getMinY() + Math.min(bounds.getHeight(), 1) / 2;
                    }
                }
            }
            return -1;
        }
        return (lines.getFirst()[1] + lines.getFirst()[3]) / 2;
    }

    /** The first character from that point of the column on, or null. */
    Pages.Mark placeAt(double y) {
        for (TextFlow flow : flows) {
            var bounds = sceneToLocal(flow.localToScene(flow.getLayoutBounds()));
            if (bounds.getMaxY() > y + 1 && to(flow) > from(flow)) {
                Point2D local = flow.sceneToLocal(localToScene(bounds.getMinX(), Math.max(y, bounds.getMinY()) + 4));
                int index = flow.hitTest(new Point2D(0, local.getY())).getCharIndex() - offset(flow);
                return Pages.Mark.at(chapter(flow), block(flow), Math.max(from(flow), Math.min(to(flow) - 1, index)));
            }
        }
        return null;
    }

    private void select(TextFlow focus, int focusIndex) {
        int a = flows.indexOf(anchorFlow);
        int b = flows.indexOf(focus);
        if (a < 0 || b < 0) {
            return;
        }
        int firstFlow = Math.min(a, b);
        int lastFlow = Math.max(a, b);
        int firstIndex = a < b ? anchorIndex : a > b ? focusIndex : Math.min(anchorIndex, focusIndex);
        int lastIndex = a < b ? focusIndex : a > b ? anchorIndex : Math.max(anchorIndex, focusIndex);
        List<Range> ranges = new ArrayList<>();
        for (int i = firstFlow; i <= lastFlow; i++) {
            TextFlow flow = flows.get(i);
            int start = i == firstFlow ? firstIndex : from(flow);
            int end = i == lastFlow ? lastIndex : to(flow);
            Range last = ranges.isEmpty() ? null : ranges.getLast();
            if (end > start && last != null && last.chapter() == chapter(flow) && last.block() == block(flow)) {
                ranges.set(ranges.size() - 1, new Range(last.chapter(), last.block(), last.start(), end));
            } else if (end > start) {
                ranges.add(new Range(chapter(flow), block(flow), start, end));
            }
        }
        current = ranges;
        selection.getChildren().clear();
        for (Range range : ranges) {
            for (double[] line : lines(range.chapter(), range.block(), range.start(), range.end())) {
                javafx.scene.shape.Rectangle box = new javafx.scene.shape.Rectangle(line[0], line[1],
                        Math.max(1, line[2] - line[0]), Math.max(1, line[3] - line[1]));
                box.setFill(Palette.TEXT_SELECTION);
                selection.getChildren().add(box);
            }
        }
    }

    /** The rectangles of the lines a range covers, {left, top, right, bottom}, in this layer. */
    private List<double[]> lines(int chapter, int block, int start, int end) {
        List<double[]> rects = new ArrayList<>();
        for (TextFlow flow : flows) {
            int from = Math.max(start, from(flow));
            int to = Math.min(end, to(flow));
            if (chapter(flow) == chapter && block(flow) == block && to > from) {
                rects.addAll(lines(flow, from, to));
            }
        }
        return rects;
    }

    private List<double[]> lines(TextFlow flow, int start, int end) {
        List<double[]> rects = new ArrayList<>();
        int offset = offset(flow);
        PathElement[] elements = flow.rangeShape(Math.max(0, start + offset), Math.max(0, end + offset));
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        int corners = 0;
        for (PathElement element : elements) {
            double x;
            double y;
            if (element instanceof MoveTo move) {
                if (corners > 0) {
                    rects.add(toLayer(flow, minX, minY, maxX, maxY));
                }
                minX = maxX = move.getX();
                minY = maxY = move.getY();
                corners = 1;
                continue;
            } else if (element instanceof LineTo line) {
                x = line.getX();
                y = line.getY();
            } else {
                continue;
            }
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
            corners++;
        }
        if (corners > 0) {
            rects.add(toLayer(flow, minX, minY, maxX, maxY));
        }
        return rects;
    }

    private double[] toLayer(TextFlow flow, double left, double top, double right, double bottom) {
        Point2D a = sceneToLocal(flow.localToScene(left, top));
        Point2D b = sceneToLocal(flow.localToScene(right, bottom));
        return new double[]{a.getX(), a.getY(), b.getX(), b.getY()};
    }

    /** The paragraph under the point or, between two, the nearest one. */
    private TextFlow flowAt(double sceneX, double sceneY) {
        TextFlow nearest = null;
        double best = Double.MAX_VALUE;
        for (TextFlow flow : flows) {
            if (!flow.isVisible() || flow.getScene() == null) {
                continue;
            }
            var bounds = flow.localToScene(flow.getLayoutBounds());
            if (bounds.contains(sceneX, sceneY)) {
                return flow;
            }
            double distance = sceneY < bounds.getMinY() ? bounds.getMinY() - sceneY
                    : sceneY > bounds.getMaxY() ? sceneY - bounds.getMaxY() : 0;
            // Of two cells side by side, the one closer to the mouse.
            distance += 0.001 * Math.max(0, Math.max(bounds.getMinX() - sceneX, sceneX - bounds.getMaxX()));
            if (distance < best && Math.abs(sceneX - bounds.getCenterX()) < bounds.getWidth()) {
                best = distance;
                nearest = flow;
            }
        }
        return best < 40 ? nearest : null;
    }

    private int charAt(TextFlow flow, double sceneX, double sceneY) {
        Point2D local = flow.sceneToLocal(sceneX, sceneY);
        HitInfo hit = flow.hitTest(local);
        int index = hit.getInsertionIndex() - offset(flow);
        return Math.max(from(flow), Math.min(to(flow), index));
    }

    private TextFlow flowOf(int chapter, int block) {
        for (TextFlow flow : flows) {
            if (chapter(flow) == chapter && block(flow) == block) {
                return flow;
            }
        }
        return null;
    }

    private String text(List<Range> ranges) {
        StringBuilder text = new StringBuilder();
        for (Range range : ranges) {
            TextFlow flow = flowOf(range.chapter(), range.block());
            if (flow == null) {
                continue;
            }
            if (!text.isEmpty()) {
                text.append("\n\n");
            }
            text.append(text(flow), range.start(), range.end());
        }
        return text.toString();
    }

    private static int chapter(TextFlow flow) {
        return flow.getProperties().get(CHAPTER) instanceof Integer i ? i : -1;
    }

    private static int block(TextFlow flow) {
        return flow.getProperties().get(BLOCK) instanceof Integer i ? i : -1;
    }

    private static int offset(TextFlow flow) {
        return flow.getProperties().get(OFFSET) instanceof Integer i ? i : 0;
    }

    private static int from(TextFlow flow) {
        return flow.getProperties().get(FROM) instanceof Integer i ? i : 0;
    }

    private static int to(TextFlow flow) {
        return flow.getProperties().get(TO) instanceof Integer i ? i : text(flow).length();
    }

    private static String text(TextFlow flow) {
        return flow.getProperties().get(TEXT) instanceof String s ? s : "";
    }
}
