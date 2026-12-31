package io.github.luanfrombrazil.kvasir.graph.view.shape;

import io.github.luanfrombrazil.kvasir.graph.view.GraphRenderer.Control;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.TextAlignment;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Módulo expanded (D-95, D-98), as in the screens: it grows in place to the right and down,
 * with the header on top (cap, title, date, progress and collapse), the content of the
 * Módulo and of every inner card in a column on the left, and the inner graph on the right.
 */
public final class ExpandedModule {

    /** The width of the opened Módulo, in world units. */
    public static final double WIDTH = 660;
    private static final double MIN_HEIGHT = 300;
    private static final double MAX_HEIGHT = 640;
    private static final double HEADER = 46;
    private static final double COLUMN = 250;
    private static final double ROW = 23;
    private static final double TALL_ROW = 34;
    private static final double SECTION_GAP = 30;
    private static final double BOX_W = 92;
    private static final double BOX_H = 26;

    private static final String COURSE = "M22 10L12 5L2 10L12 15L22 10Z M6 12V17C9 20 15 20 18 17V12";
    private static final String CALENDAR = "M19 4H5C3.9 4 3 4.9 3 6V20C3 21.1 3.9 22 5 22H19C20.1 22 21 21.1 21 20V6C21 4.9 20.1 4 19 4Z M16 2V6M8 2V6M3 10H21";
    private static final String DOCUMENT = "M14.5 2H6C4.9 2 4 2.9 4 4V20C4 21.1 4.9 22 6 22H18C19.1 22 20 21.1 20 20V7.5L14.5 2Z M14 2V8H20M16 13H8M16 17H8";
    private static final String VIDEO = "M21 6H3C2.4 6 2 6.4 2 7V17C2 17.6 2.4 18 3 18H21C21.6 18 22 17.6 22 17V7C22 6.4 21.6 6 21 6Z M10 9V15L15 12L10 9Z";
    private static final String LINK = "M10 13A5 5 0 0 0 17.54 13.54L20.54 10.54A5 5 0 0 0 13.46 3.46L11.75 5.16M14 11A5 5 0 0 0 6.46 10.46L3.46 13.46A5 5 0 0 0 10.54 20.54L12.24 18.84";
    private static final String BOOK = "M4 19.5V4.5C4 3.12 5.12 2 6.5 2H20V22H6.5C5.12 22 4 20.88 4 19.5ZM4 19.5C4 18.12 5.12 17 6.5 17H20";

    /** How far each opened Módulo's column is scrolled, in world units, by card id. */
    private static final Map<String, Double> OFFSET = new ConcurrentHashMap<>();
    /** How far it can go, as last drawn. */
    private static final Map<String, Double> LIMIT = new ConcurrentHashMap<>();
    /** World units per pixel of the scroll bar's thumb, as last drawn, to drag it. */
    private static final Map<String, Double> PER_PIXEL = new ConcurrentHashMap<>();

    private ExpandedModule() {
    }

    /**
     * Scrolls the column of the opened Módulo by that many world units, down when positive.
     *
     * @return whether it moved
     */
    public static boolean scroll(String cardId, double units) {
        double before = OFFSET.getOrDefault(cardId, 0.0);
        double after = Math.clamp(before + units, 0, LIMIT.getOrDefault(cardId, 0.0));
        OFFSET.put(cardId, after);
        return after != before;
    }

    /** The thumb of the scroll bar dragged that many pixels. */
    public static boolean dragThumb(String cardId, double pixels) {
        return scroll(cardId, pixels * PER_PIXEL.getOrDefault(cardId, 0.0));
    }

    /** How far the column is scrolled, in world units. */
    public static double offset(String cardId) {
        return OFFSET.getOrDefault(cardId, 0.0);
    }

    /** Whether the card opens as a Módulo instead of the plain panel. */
    public static boolean applies(CardData card) {
        return card.look() instanceof Look.Container;
    }

    /** The size of the opened Módulo in world units, {width, height}: as tall as its column needs. */
    public static double[] size(CardData card) {
        Look.Container look = (Look.Container) card.look();
        double height = HEADER + 14 + columnHeight(look) + 14;
        return new double[]{WIDTH, Math.max(MIN_HEIGHT, Math.min(MAX_HEIGHT, height))};
    }

    private static double columnHeight(Look.Container look) {
        double height = 0;
        for (Look.Section section : look.sections()) {
            if (section.items().isEmpty()) {
                continue;
            }
            height += section.title() == null ? 0 : SECTION_GAP;
            for (Look.Item item : section.items()) {
                height += item.task() >= 0 ? ROW : TALL_ROW;
            }
            height += 8;
        }
        return height;
    }

    /** Draws the opened Módulo in the frame, whose size is {@link #size}. */
    public static void paint(Pen pen, CardData card, Frame f) {
        Look.Container look = (Look.Container) card.look();
        GraphicsContext g = pen.g();
        double e = f.e();
        double x = f.x();
        double y = f.y();
        double w = f.w();
        double h = f.h();
        double corner = Math.max(3, 16 * e);

        // The tab, then the body with the blue border of an open card.
        double tabH = 12 * e;
        g.setFill(card.stateColor());
        g.fillRoundRect(x, y - tabH, 108 * e, tabH + corner, corner * 0.6, corner * 0.6);
        g.setFill(Palette.PANEL);
        g.fillRoundRect(x, y, w, h, corner, corner);
        g.setFill(card.stateColor());
        pen.topBand(x, y, w, Math.max(2, 4 * e), corner / 2);
        g.setStroke(Palette.ACCENT);
        g.setLineWidth(2);
        g.strokeRoundRect(x, y, w, h, corner, corner);

        double margin = 16 * e;
        double headerY = y + HEADER * e / 2 + 2 * e;
        icon(g, COURSE, x + margin, headerY - 7 * e, 15 * e, Palette.TEXT_2);
        double titleX = x + margin + 23 * e;
        double titleSize = 15 * e;
        double titleW = Math.min(260 * e, pen.textWidth(card.title(), titleSize, true, 260 * e));
        pen.text(card.title(), titleX, headerY, 260 * e, titleSize, true, Palette.TEXT);
        // Where the title is: a second slow click there renames the Módulo.
        f.control(Control.Kind.TITLE, -1, titleX - 4 * e, headerY - 12 * e, Math.max(titleW, 140 * e) + 8 * e, 24 * e);
        double after = titleX + titleW + 12 * e;
        if (look.date() != null) {
            double chipH = 17 * e;
            double textW = pen.textWidth(look.date(), 10.5 * e, false, 160 * e);
            g.setFill(Palette.RAISED);
            g.fillRoundRect(after, headerY - chipH / 2, textW + 26 * e, chipH, 6 * e, 6 * e);
            icon(g, CALENDAR, after + 5 * e, headerY - 5 * e, 10 * e, Palette.TEXT_2);
            pen.text(look.date(), after + 19 * e, headerY, 170 * e, 10.5 * e, false, Palette.TEXT_2);
            after += textW + 36 * e;
        }
        if (look.total() > 0) {
            pen.bar(after, headerY - 2 * e, 130 * e, Math.max(2, 4 * e), (double) look.done() / look.total(), Palette.DONE);
            pen.mono(look.done() + "/" + look.total(), after + 140 * e, headerY, 50 * e, 11 * e, Palette.TEXT_2,
                    TextAlignment.LEFT);
        }
        // Collapse (the arrow up), at the right of the header; the inner graph opens from the card menu.
        drawCollapse(pen, f, x + w - margin - 8 * e, headerY);

        double top = y + HEADER * e;
        g.setStroke(Palette.BORDER);
        g.setLineWidth(1);
        g.strokeLine(x, top, x + w, top);
        double columnRight = x + COLUMN * e;
        g.strokeLine(columnRight, top, columnRight, y + h);

        // The column scrolls when its content is taller than the Módulo, with a bar on its right border.
        double columnTop = top + 14 * e;
        double columnBottom = y + h - 10 * e;
        double content = columnHeight(look);
        double limit = Math.max(0, content - (columnBottom - columnTop) / e);
        LIMIT.put(card.id(), limit);
        double offset = Math.clamp(OFFSET.getOrDefault(card.id(), 0.0), 0, limit);
        OFFSET.put(card.id(), offset);
        f.control(Control.Kind.SCROLL, -1, x, top, COLUMN * e, y + h - top);
        g.save();
        g.beginPath();
        g.rect(x, top + 1, COLUMN * e, y + h - top - 2);
        g.clip();
        drawColumn(pen, f, look, x + margin, columnTop - offset * e, COLUMN * e - 2 * margin, top, columnBottom);
        g.restore();
        if (limit > 0) {
            double trackTop = top + 6 * e;
            double track = y + h - 6 * e - trackTop;
            double visible = content - limit;
            double thumb = Math.max(24 * e, track * visible / content);
            double thumbY = trackTop + (track - thumb) * offset / limit;
            PER_PIXEL.put(card.id(), limit / Math.max(1, track - thumb));
            double bar = Math.max(3, 4 * e);
            g.setFill(Palette.alpha(Palette.TEXT_2, 0.55));
            g.fillRoundRect(columnRight - bar - 2 * e, thumbY, bar, thumb, bar, bar);
            f.control(Control.Kind.SCROLL_BAR, -1, columnRight - 12 * e, trackTop, 14 * e, track);
        }

        double plateX = columnRight + 12 * e;
        double plateY = top + 12 * e;
        double plateW = x + w - 12 * e - plateX;
        double plateH = y + h - 12 * e - plateY;
        g.setFill(Palette.DEEP);
        g.fillRoundRect(plateX, plateY, plateW, plateH, 10 * e, 10 * e);
        // A double click on the preview opens the inner graph.
        f.control(Control.Kind.MINIGRAPH, -1, plateX, plateY, plateW, plateH);
        g.save();
        g.beginPath();
        g.rect(plateX, plateY, plateW, plateH);
        g.clip();
        drawInnerGraph(pen, look, plateX, plateY, plateW, plateH, e);
        g.restore();
    }

    /** The Módulo's own lines first, then a titled block per inner card; only what shows is drawn and clickable. */
    private static void drawColumn(Pen pen, Frame f, Look.Container look, double x, double y, double w, double visibleTop,
                                   double bottom) {
        GraphicsContext g = pen.g();
        double e = f.e();
        double row = y;
        boolean first = true;
        for (Look.Section section : look.sections()) {
            // An inner card with nothing in it is only in the graph on the right.
            if (section.items().isEmpty()) {
                continue;
            }
            if (section.title() != null) {
                if (!first) {
                    g.setStroke(Palette.BORDER);
                    g.setLineWidth(1);
                    g.strokeLine(x - 16 * e, row + 2 * e, x + w + 16 * e, row + 2 * e);
                }
                if (row > bottom) {
                    return;
                }
                double cy = row + 17 * e;
                g.setFill(section.color() == null ? Palette.TEXT_3 : section.color());
                g.fillOval(x, cy - 3 * e, 6 * e, 6 * e);
                pen.text(section.title(), x + 12 * e, cy, w - 12 * e, 11 * e, false, Palette.TEXT_2);
                row += SECTION_GAP * e;
            }
            first = false;
            for (Look.Item item : section.items()) {
                double height = (item.task() >= 0 ? ROW : TALL_ROW) * e;
                if (row > bottom) {
                    return;
                }
                if (row + height < visibleTop) {
                    row += height;
                    continue;
                }
                if (item.task() >= 0) {
                    drawTask(pen, f, item, x, row + height / 2, w, visibleTop, bottom);
                } else {
                    if ("link".equals(item.icon())) {
                        // A related card: the line leads to it.
                        columnControl(f, item.cardId(), Control.Kind.RELATED, -1, x - 4 * e, row, w + 8 * e, height,
                                visibleTop, bottom);
                    }
                    icon(g, "calendar".equals(item.icon()) ? CALENDAR : "video".equals(item.icon()) ? VIDEO
                            : "book".equals(item.icon()) ? BOOK : "link".equals(item.icon()) ? LINK : DOCUMENT, x, row + 4 * e, 13 * e, Palette.TEXT_2);
                    pen.text(item.text(), x + 22 * e, row + 10 * e, w - 22 * e, 12.5 * e, false, Palette.TEXT);
                    if (item.detail() != null) {
                        pen.text(item.detail(), x + 22 * e, row + 25 * e, w - 22 * e, 10 * e, false, Palette.TEXT_3);
                    }
                }
                row += height;
            }
            row += 8 * e;
        }
    }

    /**
     * A control of a line of the column, cut to the part of it the column shows: a line half out of
     * the column takes no click outside it.
     */
    private static boolean columnControl(Frame f, String cardId, Control.Kind kind, int index, double x, double y,
                                         double w, double h, double top, double bottom) {
        double from = Math.max(y, top);
        double to = Math.min(y + h, bottom);
        return to > from && f.controlFor(cardId, kind, index, x, from, w, to - from);
    }

    private static void drawTask(Pen pen, Frame f, Look.Item item, double x, double cy, double w, double top,
                                 double bottom) {
        GraphicsContext g = pen.g();
        double e = f.e();
        double side = 12 * e;
        double target = Math.max(16, side + 6 * e);
        boolean hovered = columnControl(f, item.cardId(), Control.Kind.TASK, item.task(),
                x + side / 2 - target / 2, cy - target / 2, target, target, top, bottom);
        if (item.done()) {
            g.setFill(Palette.DONE);
            g.fillRoundRect(x, cy - side / 2, side, side, 3 * e, 3 * e);
            pen.check(x + side / 2, cy, side * 0.6, Palette.TEXT, Math.max(1, 1.5 * e));
        } else {
            g.setStroke(hovered ? Palette.TEXT : Palette.TEXT_2);
            g.setLineWidth(1);
            g.strokeRoundRect(x, cy - side / 2, side, side, 3 * e, 3 * e);
        }
        double size = 12.5 * e;
        double textX = x + side + 9 * e;
        double room = w - side - 9 * e;
        pen.text(item.text(), textX, cy, room, size, false, item.done() ? Palette.TEXT_3 : Palette.TEXT);
        if (item.done()) {
            g.setStroke(Palette.TEXT_3);
            g.setLineWidth(Math.max(0.8, e));
            g.strokeLine(textX, cy, textX + Math.min(room, pen.textWidth(item.text(), size, false, room)), cy);
        }
    }

    /**
     * The inner graph: one box per inner card, in the column of its chain of prerequisites, with
     * the connections: straight between a card and its only follower, curved where the path forks
     * or joins, never crossing over a box.
     */
    private static void drawInnerGraph(Pen pen, Look.Container look, double x, double y, double w, double h, double e) {
        List<Look.Dot> dots = look.preview();
        if (dots.isEmpty()) {
            return;
        }
        List<List<Integer>> columns = new ArrayList<>();
        for (int i = 0; i < dots.size(); i++) {
            int column = Math.max(0, dots.get(i).column());
            while (columns.size() <= column) {
                columns.add(new ArrayList<>());
            }
            columns.get(column).add(i);
        }
        double scale = 1;
        double boxW = BOX_W * e;
        double boxH = BOX_H * e;
        double gapX = boxW + 34 * e;
        double gapY = 40 * e;
        double[] bx = new double[dots.size()];
        double[] by = new double[dots.size()];
        double[] spot = previewLayout(dots, columns, boxW, boxH, gapX, gapY, w, h, bx, by);
        for (int i = 0; i < dots.size(); i++) {
            bx[i] += x + spot[0];
            by[i] += y + spot[1];
        }
        GraphicsContext g = pen.g();
        int[] outgoing = new int[dots.size()];
        int[] incoming = new int[dots.size()];
        for (Look.Link link : look.links()) {
            outgoing[link.from()]++;
            incoming[link.to()]++;
        }
        g.setStroke(Palette.alpha(Palette.TEXT_3, 0.9));
        g.setFill(Palette.alpha(Palette.TEXT_3, 0.9));
        g.setLineWidth(Math.max(0.8, 1.2 * e));
        for (Look.Link link : look.links()) {
            double x1 = bx[link.from()] + boxW;
            double y1 = by[link.from()] + boxH / 2;
            double x2 = bx[link.to()];
            double y2 = by[link.to()] + boxH / 2;
            g.beginPath();
            g.moveTo(x1, y1);
            boolean curved = outgoing[link.from()] >= 2 || incoming[link.to()] >= 2;
            double head = Math.max(3, 5 * e);
            if (curved && x2 > x1) {
                double mid = (x1 + x2) / 2;
                g.bezierCurveTo(mid, y1, mid, y2, x2 - head, y2);
            } else {
                g.lineTo(x2 - head, y2);
            }
            g.stroke();
            g.fillPolygon(new double[]{x2, x2 - head, x2 - head}, new double[]{y2, y2 - head * 0.6, y2 + head * 0.6}, 3);
        }
        for (int i = 0; i < dots.size(); i++) {
            Look.Dot dot = dots.get(i);
            double r = 4 * e;
            g.setFill(Palette.PANEL);
            g.fillRoundRect(bx[i], by[i], boxW, boxH, r, r);
            g.setStroke(Palette.BORDER);
            g.setLineWidth(1);
            g.strokeRoundRect(bx[i], by[i], boxW, boxH, r, r);
            g.setFill(dot.color());
            g.fillRoundRect(bx[i] + 1, by[i] + 1, boxW - 2, Math.max(1.5, 2 * e), r, r);
            pen.text(dot.title(), bx[i] + 8 * e * scale, by[i] + boxH / 2 + 1, boxW - 12 * e * scale,
                    10.5 * e * scale, false, Palette.TEXT);
        }
    }

    /**
     * Places the boxes of the preview at full size, each column at its place and its cards
     * stacked around the middle, and says how far to shift them, {x, y}: centered as a whole when
     * the inner graph fits the plate, else a close up around the card where the work is now,
     * never past the ends of the graph.
     */
    static double[] previewLayout(List<Look.Dot> dots, List<List<Integer>> columns, double boxW, double boxH,
                                  double gapX, double gapY, double w, double h, double[] bx, double[] by) {
        int tallest = columns.stream().mapToInt(List::size).max().orElse(1);
        for (int c = 0; c < columns.size(); c++) {
            List<Integer> column = columns.get(c);
            for (int r = 0; r < column.size(); r++) {
                bx[column.get(r)] = c * gapX;
                by[column.get(r)] = ((tallest - 1) / 2.0 + r - (column.size() - 1) / 2.0) * gapY;
            }
        }
        double graphW = boxW + gapX * Math.max(0, columns.size() - 1);
        double graphH = boxH + gapY * Math.max(0, tallest - 1);
        int focus = 0;
        for (int i = 0; i < dots.size(); i++) {
            if (dots.get(i).current()) {
                focus = i;
                break;
            }
        }
        return new double[]{shift(graphW, w, bx[focus] + boxW / 2), shift(graphH, h, by[focus] + boxH / 2)};
    }

    /** Along one axis: the middle of the graph in the middle, or the focus there, kept inside the graph. */
    private static double shift(double size, double room, double focus) {
        double pad = 16;
        if (size + 2 * pad <= room) {
            return (room - size) / 2;
        }
        return Math.clamp(room / 2 - focus, room - pad - size, pad);
    }

    private static void drawCollapse(Pen pen, Frame f, double cx, double cy) {
        double e = f.e();
        double size = 18 * e;
        double target = Math.max(16, size);
        GraphicsContext g = pen.g();
        if (f.control(Control.Kind.EXPAND, -1, cx - target / 2, cy - target / 2, target, target)) {
            g.setFill(Palette.HOVER_VEIL);
            g.fillRoundRect(cx - size / 2, cy - size / 2, size, size, size / 3, size / 3);
        }
        double arm = 4.5 * e;
        g.setStroke(Palette.TEXT_2);
        g.setLineWidth(Math.max(1, 1.5 * e));
        g.strokePolyline(new double[]{cx - arm, cx, cx + arm}, new double[]{cy + arm / 2, cy - arm / 2, cy + arm / 2}, 3);
    }

    private static void icon(GraphicsContext g, String path, double x, double y, double size, Color color) {
        g.save();
        g.translate(x, y);
        g.scale(size / 24, size / 24);
        g.setStroke(color);
        g.setLineWidth(2);
        g.setLineCap(StrokeLineCap.ROUND);
        g.setLineJoin(StrokeLineJoin.ROUND);
        g.beginPath();
        g.appendSVGPath(path);
        g.stroke();
        g.restore();
    }
}
