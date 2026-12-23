package io.github.luanfrombrazil.kvasir.graph.view.shape;

import io.github.luanfrombrazil.kvasir.graph.view.GraphRenderer.Control;
import io.github.luanfrombrazil.kvasir.graph.view.data.About;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.TextAlignment;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * What the expanded forms of D-106 share: the buttons of the title row, the icons and the rows of
 * properties, a label on the left and the value on the right.
 */
final class Sheet {

    static final String CALENDAR = "M19 4H5C3.9 4 3 4.9 3 6V20C3 21.1 3.9 22 5 22H19C20.1 22 21 21.1 21 20V6C21 4.9 20.1 4 19 4Z M16 2V6M8 2V6M3 10H21";
    static final String CLOCK = "M12 22C17.52 22 22 17.52 22 12C22 6.48 17.52 2 12 2C6.48 2 2 6.48 2 12C2 17.52 6.48 22 12 22Z M12 6V12L16 14";
    static final String BELL = "M18 8A6 6 0 0 0 6 8C6 15 3 17 3 17H21C21 17 18 15 18 8Z M13.73 21A2 2 0 0 1 10.27 21";
    static final String DOCUMENT = "M14.5 2H6C4.9 2 4 2.9 4 4V20C4 21.1 4.9 22 6 22H18C19.1 22 20 21.1 20 20V7.5L14.5 2Z M14 2V8H20M16 13H8M16 17H8";
    static final String VIDEO = "M21 6H3C2.4 6 2 6.4 2 7V17C2 17.6 2.4 18 3 18H21C21.6 18 22 17.6 22 17V7C22 6.4 21.6 6 21 6Z M10 9V15L15 12L10 9Z";
    static final String LINK = "M10 13A5 5 0 0 0 17.54 13.54L20.54 10.54A5 5 0 0 0 13.46 3.46L11.75 5.16M14 11A5 5 0 0 0 6.46 10.46L3.46 13.46A5 5 0 0 0 10.54 20.54L12.24 18.84";
    static final String BOOK = "M4 19.5V4.5C4 3.12 5.12 2 6.5 2H20V22H6.5C5.12 22 4 20.88 4 19.5ZM4 19.5C4 18.12 5.12 17 6.5 17H20";
    static final String TAG = "M20.59 13.41L13.42 20.58C12.64 21.36 11.37 21.36 10.59 20.58L2 12V2H12L20.59 10.59C21.37 11.37 21.37 12.63 20.59 13.41Z M7 7H7.01";
    static final String PENCIL = "M17 3L21 7L8 20H4V16L17 3Z";
    static final String ARROW = "M5 12H19M13 6L19 12L13 18";

    /** The label column and where the values start, in world units from the left of the form. */
    static final double LABEL_X = 14;
    static final double VALUE_X = 100;

    private Sheet() {
    }

    /** The kinds of row of the property list. */
    enum Kind { CHIP, STATE, LINE, TALL, BAR, TASK }

    /**
     * One row of the property list.
     *
     * @param label  shown on the left, only on the first row of its group
     * @param detail the second line of a tall row, or the count of the bar
     * @param link   the index of the card's detail it opens, or -1
     * @param task   the index of the task, or -1
     */
    record Row(String label, Kind kind, String icon, String text, String detail, int link, int task, boolean done,
               boolean faded) {

        double height() {
            return switch (kind) {
                case CHIP -> 26;
                case STATE, LINE, BAR -> 24;
                case TALL -> 36;
                case TASK -> 22;
            };
        }
    }

    /**
     * The rows of a card: type and state, its dates, tasks, the other properties, the bibliography
     * and the related cards, each group under its label.
     *
     * @param skip the sections the form shows elsewhere, such as "Vídeos" in the video's own form
     */
    static List<Row> rows(CardData card, boolean withTasks, Set<String> skip) {
        List<Row> rows = new ArrayList<>();
        About about = card.about();
        if (about != null && about.type() != null) {
            rows.add(new Row("Tipo", Kind.CHIP, null, about.type(), null, -1, -1, false, false));
        }
        if (about != null && about.state() != null) {
            rows.add(new Row("Estado", Kind.STATE, null, about.state(), null, -1, -1, false, false));
        }
        List<CardData.Detail> details = card.details();
        add(rows, details, "Datas", skip, (d, first) -> new Row(first ? "Data" : "",
                d.label().equals("Data") ? Kind.LINE : Kind.TALL, CLOCK, d.value(), d.label().equals("Data") ? null : d.label(),
                -1, -1, false, d.ghost()));
        if (withTasks && !card.tasks().isEmpty()) {
            rows.add(new Row("Tarefas", Kind.BAR, null, null, card.tasksDone() + "/" + card.tasks().size(), -1, -1,
                    false, false));
            for (int i = 0; i < card.tasks().size(); i++) {
                CardData.Task task = card.tasks().get(i);
                rows.add(new Row("", Kind.TASK, null, task.text(), null, -1, i, task.done(), false));
            }
        }
        for (int i = 0; i < details.size(); i++) {
            CardData.Detail d = details.get(i);
            if (d.section() == null && !skip.contains("")) {
                rows.add(new Row("Texto", Kind.LINE, null, d.label(), null, -1, -1, false, false));
            } else if ("Propriedades".equals(d.section()) && !skip.contains("Propriedades")) {
                rows.add(new Row(d.value() == null ? "" : d.value(), Kind.LINE, "tag".equals(d.icon()) ? TAG : DOCUMENT,
                        d.label(), null, -1, -1, false, false));
            }
        }
        add(rows, details, "Vídeos", skip, (d, first) -> new Row(first ? "Vídeos" : "", Kind.LINE, VIDEO, d.label(),
                null, details.indexOf(d), -1, false, d.ghost()));
        add(rows, details, "Bibliografia", skip, (d, first) -> new Row(first ? "Bibliografia" : "", Kind.TALL, BOOK,
                d.label(), d.value(), d.link() == null ? -1 : details.indexOf(d), -1, false, d.ghost()));
        add(rows, details, "Relacionados", skip, (d, first) -> new Row(first ? "Relacionados" : "", Kind.LINE, LINK,
                d.label(), null, details.indexOf(d), -1, false, d.ghost()));
        return rows;
    }

    private interface Maker {
        Row make(CardData.Detail detail, boolean first);
    }

    private static void add(List<Row> rows, List<CardData.Detail> details, String section, Set<String> skip, Maker maker) {
        if (skip.contains(section)) {
            return;
        }
        boolean first = true;
        for (CardData.Detail detail : details) {
            if (section.equals(detail.section())) {
                rows.add(maker.make(detail, first));
                first = false;
            }
        }
    }

    /** The height of the rows, with a little air between groups. */
    static double height(List<Row> rows) {
        double height = 0;
        for (int i = 0; i < rows.size(); i++) {
            height += rows.get(i).height() + (i > 0 && !rows.get(i).label().isEmpty() ? 4 : 0);
        }
        return height;
    }

    /** Draws the rows from the top, the labels at the left of the form and the values from {@link #VALUE_X}. */
    static double paintRows(Pen pen, Frame f, CardData card, List<Row> rows, double left, double top, double right) {
        double e = f.e();
        GraphicsContext g = pen.g();
        double y = top;
        double valueX = left + VALUE_X * e;
        double room = right - valueX;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (i > 0 && !row.label().isEmpty()) {
                y += 4 * e;
            }
            double h = row.height() * e;
            double cy = y + (row.kind() == Kind.TALL ? 11 * e : h / 2);
            if (!row.label().isEmpty()) {
                pen.text(row.label(), left + LABEL_X * e, cy, (VALUE_X - LABEL_X - 8) * e, 11 * e, false, Palette.TEXT_3);
            }
            Color ink = row.faded() ? Palette.TEXT_3 : Palette.TEXT;
            switch (row.kind()) {
                case CHIP -> {
                    double size = 11 * e;
                    double width = pen.textWidth(row.text(), size, false, room) + 16 * e;
                    g.setFill(Palette.RAISED);
                    g.fillRoundRect(valueX, cy - 9 * e, Math.min(room, width), 18 * e, 8 * e, 8 * e);
                    pen.text(row.text(), valueX + 8 * e, cy, room - 16 * e, size, false, Palette.TEXT);
                }
                case STATE -> {
                    g.setFill(card.stateColor());
                    g.fillOval(valueX, cy - 4 * e, 8 * e, 8 * e);
                    pen.text(row.text(), valueX + 15 * e, cy, room - 15 * e, 12 * e, false, Palette.TEXT);
                }
                case LINE, TALL -> {
                    double textX = valueX;
                    if (row.link() >= 0) {
                        boolean hovered = f.control(Control.Kind.LINK, row.link(), valueX - 4 * e, y, room + 8 * e, h);
                        if (hovered) {
                            g.setFill(Palette.ROW_HOVER);
                            g.fillRoundRect(valueX - 4 * e, y + 1 * e, room + 8 * e, h - 2 * e, 6 * e, 6 * e);
                        }
                    }
                    if (row.icon() != null) {
                        icon(g, row.icon(), valueX, cy - 6.5 * e, 13 * e, Palette.TEXT_2);
                        textX += 20 * e;
                    }
                    pen.text(row.text(), textX, cy, right - textX, 12 * e, false, ink);
                    if (row.kind() == Kind.TALL && row.detail() != null) {
                        pen.text(row.detail(), textX, cy + 15 * e, right - textX, 10.5 * e, false, Palette.TEXT_3);
                    }
                }
                case BAR -> {
                    double barW = Math.min(200 * e, room - 40 * e);
                    pen.bar(valueX, cy - 2 * e, barW, Math.max(2, 4 * e), (double) card.tasksDone() / card.tasks().size(),
                            Palette.DONE);
                    pen.mono(row.detail(), valueX + barW + 10 * e, cy, 40 * e, 11 * e, Palette.TEXT_2, TextAlignment.LEFT);
                }
                case TASK -> task(pen, f, card.id(), row.task(), row.text(), row.done(), valueX, cy, room, 12);
            }
            y += h;
        }
        return y;
    }

    /** One checkbox and its text; the text struck through once done. */
    static void task(Pen pen, Frame f, String cardId, int index, String text, boolean done, double x, double cy,
                     double room, double fontSize) {
        GraphicsContext g = pen.g();
        double e = f.e();
        double side = 12 * e;
        double target = Math.max(16, side + 6 * e);
        boolean hovered = index >= 0 && f.controlFor(cardId, Control.Kind.TASK, index, x + side / 2 - target / 2,
                cy - target / 2, target, target);
        if (done) {
            g.setFill(Palette.DONE);
            g.fillRoundRect(x, cy - side / 2, side, side, 3 * e, 3 * e);
            pen.check(x + side / 2, cy, side * 0.6, Palette.TEXT, Math.max(1, 1.5 * e));
        } else {
            g.setStroke(hovered ? Palette.TEXT : Palette.TEXT_2);
            g.setLineWidth(1);
            g.strokeRoundRect(x, cy - side / 2, side, side, 3 * e, 3 * e);
        }
        double size = fontSize * e;
        double textX = x + side + 9 * e;
        double width = room - side - 9 * e;
        pen.text(text, textX, cy, width, size, false, done ? Palette.TEXT_3 : Palette.TEXT);
        if (done) {
            g.setStroke(Palette.TEXT_3);
            g.setLineWidth(Math.max(0.8, e));
            g.strokeLine(textX, cy, textX + Math.min(width, pen.textWidth(text, size, false, width)), cy);
        }
    }

    /** Collapse (the arrow up) and, at its right, open the card's editor (the pencil), centred on the row. */
    static void buttons(Pen pen, Frame f, double right, double cy, Color color) {
        double e = f.e();
        double size = 18 * e;
        double target = Math.max(16, size);
        GraphicsContext g = pen.g();
        double openX = right - 9 * e;
        double collapseX = openX - 22 * e;
        if (f.control(Control.Kind.EXPAND, -1, collapseX - target / 2, cy - target / 2, target, target)) {
            g.setFill(Palette.HOVER_VEIL);
            g.fillRoundRect(collapseX - size / 2, cy - size / 2, size, size, size / 3, size / 3);
        }
        if (f.control(Control.Kind.OPEN, -1, openX - target / 2, cy - target / 2, target, target)) {
            g.setFill(Palette.HOVER_VEIL);
            g.fillRoundRect(openX - size / 2, cy - size / 2, size, size, size / 3, size / 3);
        }
        double arm = 4.5 * e;
        g.setStroke(color);
        g.setLineWidth(Math.max(1, 1.5 * e));
        g.setLineCap(StrokeLineCap.ROUND);
        g.strokePolyline(new double[]{collapseX - arm, collapseX, collapseX + arm},
                new double[]{cy + arm / 2, cy - arm / 2, cy + arm / 2}, 3);
        g.setLineCap(StrokeLineCap.SQUARE);
        // A pencil: the arrows out stay with the inner graph of the Módulo.
        icon(g, PENCIL, openX - 6 * e, cy - 6 * e, 12 * e, color);
    }

    static void icon(GraphicsContext g, String path, double x, double y, double size, Color color) {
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
