package io.github.luanfrombrazil.secondbrain.graph.view.shape;

import io.github.luanfrombrazil.secondbrain.graph.view.GraphRenderer.Control;
import io.github.luanfrombrazil.secondbrain.graph.view.camera.ZoomLevel;
import io.github.luanfrombrazil.secondbrain.graph.view.data.CardData;
import io.github.luanfrombrazil.secondbrain.graph.view.data.Look;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;

import java.util.ArrayList;
import java.util.List;

/** Disciplina: a binder with a tab in the state's color, a pile behind and the inner graph as dots. */
final class ContainerPainter implements ShapePainter {

    private static final Color PILE_NEAR = Color.web("#27292c");
    private static final Color PILE_FAR = Color.web("#232528");
    private static final Color PILE_BORDER = Color.web("#3a3c41");
    private static final double TAB_WIDTH = 86;
    private static final double TAB_HEIGHT = 12;
    private static final int MAX_COLUMNS = 9;
    private static final int MAX_ROWS = 4;

    @Override
    public void paint(Pen pen, CardData card, Frame f) {
        Look.Container look = (Look.Container) card.look();
        GraphicsContext g = pen.g();
        double e = f.e();
        double x = f.x();
        double y = f.y();
        double w = f.w();
        double h = f.h();
        double corner = f.px(16, 3);

        // The pile: two cards behind, 4 and 8 units down and to the right.
        for (int layer = 2; layer >= 1; layer--) {
            double shift = 4 * layer * e;
            g.setFill(layer == 2 ? PILE_FAR : PILE_NEAR);
            g.fillRoundRect(x + shift, y + shift, w, h, corner, corner);
            if (f.level() != ZoomLevel.FAR) {
                g.setStroke(PILE_BORDER);
                g.setLineWidth(1);
                g.strokeRoundRect(x + shift, y + shift, w, h, corner, corner);
            }
        }
        // The tab rises from behind the card; its lower part is covered by the body.
        double tabHeight = TAB_HEIGHT * e;
        g.setFill(card.stateColor());
        g.fillRoundRect(x, y - tabHeight, TAB_WIDTH * e, tabHeight + corner, corner * 0.6, corner * 0.6);

        g.setFill(Pen.CARD);
        g.fillRoundRect(x, y, w, h, corner, corner);
        g.setFill(card.stateColor());
        pen.topBand(x, y, w, f.px(4, 2), corner / 2);
        pen.outline(f, x, y, w, h, corner);
        if (card.inError()) {
            pen.errorMarks(x, y, w, h, corner);
        }
        if (f.level() == ZoomLevel.FAR) {
            return;
        }

        double margin = 14 * e;
        double barY = y + h - 14 * e;
        String count = look.done() + "/" + look.total();
        double countWidth = 34 * e;
        if (look.total() > 0) {
            pen.bar(x + margin, barY, w - 2 * margin - countWidth, f.px(5, 2),
                    (double) look.done() / look.total(), Pen.DONE);
            pen.mono(count, x + w - margin, barY + f.px(5, 2) / 2, countWidth, 10.5 * e, Pen.TEXT_DIM,
                    TextAlignment.RIGHT);
        }
        if (f.level() == ZoomLevel.MEDIUM) {
            pen.text(card.title(), x + margin, y + 42 * e, w - 2 * margin, 21 * e, true, Pen.TEXT);
            f.control(Control.Kind.TITLE, -1, x + margin - 4 * e, y + 28 * e, w - 2 * margin + 8 * e, 28 * e);
            return;
        }
        // As in the screens: the cap and the title, the chip of the next date, then the inner graph
        // in miniature on a dark plate, and the progress at the foot.
        double room = w - 2 * margin;
        // Expand the card where it is, at the right of the title.
        room -= drawExpand(pen, f, x + w - margin - 9 * e, y + 22 * e);
        double iconSize = 14 * e;
        icon(pen, COURSE, x + margin, y + 22 * e - iconSize / 2, iconSize, Pen.TEXT_DIM);
        pen.text(card.title(), x + margin + iconSize + 7 * e, y + 22 * e, room - iconSize - 7 * e, 14 * e, true, Pen.TEXT);
        f.control(Control.Kind.TITLE, -1, x + margin + iconSize + 3 * e, y + 10 * e, room - iconSize - 3 * e, 24 * e);
        double plateTop = y + 34 * e;
        if (look.date() != null) {
            double chipH = 15 * e;
            double textW = pen.textWidth(look.date(), 9.5 * e, false, room - 20 * e);
            double chipW = textW + 22 * e;
            g.setFill(Pen.ELEVATED);
            g.fillRoundRect(x + margin, y + 33 * e, chipW, chipH, 5 * e, 5 * e);
            icon(pen, CALENDAR, x + margin + 4 * e, y + 33 * e + 3 * e, 9 * e, Pen.TEXT_DIM);
            pen.text(look.date(), x + margin + 16 * e, y + 33 * e + chipH / 2, room - 20 * e, 9.5 * e, false, Pen.TEXT_DIM);
            plateTop = y + 52 * e;
        }
        double plateBottom = barY - 9 * e;
        if (plateBottom - plateTop > 12 * e) {
            g.setFill(PLATE);
            g.fillRoundRect(x + margin, plateTop, w - 2 * margin, plateBottom - plateTop, 8 * e, 8 * e);
            drawPreview(pen, look, x + margin + 10 * e, plateTop, w - 2 * margin - 20 * e, plateBottom - plateTop, e);
            // A double click on the miniature opens the inner graph; on the rest of the card, its note.
            f.control(Control.Kind.MINIGRAPH, -1, x + margin, plateTop, w - 2 * margin, plateBottom - plateTop);
        }
    }

    private static final Color PLATE = Color.web("#18191b");
    private static final String COURSE = "M22 10L12 5L2 10L12 15L22 10Z M6 12V17C9 20 15 20 18 17V12";
    private static final String CALENDAR = "M19 4H5C3.9 4 3 4.9 3 6V20C3 21.1 3.9 22 5 22H19C20.1 22 21 21.1 21 20V6C21 4.9 20.1 4 19 4Z M16 2V6M8 2V6M3 10H21";

    /** One of the screens' icons, drawn on the 24 grid at that size. */
    private static void icon(Pen pen, String path, double x, double y, double size, Color color) {
        GraphicsContext g = pen.g();
        g.save();
        g.translate(x, y);
        g.scale(size / 24, size / 24);
        g.setStroke(color);
        g.setLineWidth(2);
        g.setLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
        g.setLineJoin(javafx.scene.shape.StrokeLineJoin.ROUND);
        g.beginPath();
        g.appendSVGPath(path);
        g.stroke();
        g.restore();
    }

    /**
     * The inner graph in miniature: one dot per card in the column it has inside, linked as in the
     * graph: a straight line between a card and its only follower, a curve where the path forks
     * or joins.
     */
    private static void drawPreview(Pen pen, Look.Container look, double x, double y, double w, double h, double e) {
        List<Look.Dot> dots = look.preview();
        if (dots.isEmpty()) {
            return;
        }
        List<List<Integer>> columns = new ArrayList<>();
        for (int i = 0; i < dots.size(); i++) {
            int column = Math.min(MAX_COLUMNS - 1, Math.max(0, dots.get(i).column()));
            while (columns.size() <= column) {
                columns.add(new ArrayList<>());
            }
            columns.get(column).add(i);
        }
        double radius = Math.max(1.5, 3.2 * e);
        double step = columns.size() <= 1 ? 0 : Math.min(36 * e, (w - 2 * radius) / (columns.size() - 1));
        int tallest = columns.stream().mapToInt(c -> Math.min(MAX_ROWS, c.size())).max().orElse(1);
        double rowStep = Math.min(16 * e, (h - 6 * radius) / Math.max(1, tallest - 1));
        double[] px = new double[dots.size()];
        double[] py = new double[dots.size()];
        boolean[] shown = new boolean[dots.size()];
        for (int c = 0; c < columns.size(); c++) {
            List<Integer> column = columns.get(c);
            int rows = Math.min(MAX_ROWS, column.size());
            for (int r = 0; r < rows; r++) {
                int index = column.get(r);
                px[index] = x + radius + c * step;
                py[index] = y + h / 2 + (r - (rows - 1) / 2.0) * rowStep;
                shown[index] = true;
            }
        }
        GraphicsContext g = pen.g();
        g.setStroke(Pen.alpha(Pen.TEXT_FAINT, 0.7));
        g.setLineWidth(Math.max(0.6, 1.1 * e));
        for (Look.Link link : look.links()) {
            if (link.from() < 0 || link.to() < 0 || !shown[link.from()] || !shown[link.to()]) {
                continue;
            }
            double x1 = px[link.from()];
            double y1 = py[link.from()];
            double x2 = px[link.to()];
            double y2 = py[link.to()];
            g.beginPath();
            g.moveTo(x1, y1);
            if (Math.abs(y1 - y2) < 0.5) {
                g.lineTo(x2, y2);
            } else {
                double mid = (x1 + x2) / 2;
                g.bezierCurveTo(mid, y1, mid, y2, x2, y2);
            }
            g.stroke();
        }
        for (int i = 0; i < dots.size(); i++) {
            if (shown[i]) {
                g.setFill(dots.get(i).color());
                g.fillOval(px[i] - radius, py[i] - radius, 2 * radius, 2 * radius);
            }
        }
    }

    /** The arrow down that expands the card in place. Returns the width it takes. */
    static double drawExpand(Pen pen, Frame f, double cx, double cy) {
        double e = f.e();
        double size = 18 * e;
        double target = Math.max(14, size);
        GraphicsContext g = pen.g();
        if (f.control(Control.Kind.EXPAND, -1, cx - target / 2, cy - target / 2, target, target)) {
            g.setFill(Color.web("#ffffff", 0.08));
            g.fillRoundRect(cx - size / 2, cy - size / 2, size, size, size / 3, size / 3);
        }
        double arm = 4.5 * e;
        g.setStroke(Pen.TEXT_DIM);
        g.setLineWidth(Math.max(1, 1.4 * e));
        g.strokePolyline(new double[]{cx - arm, cx, cx + arm}, new double[]{cy - arm / 2, cy + arm / 2, cy - arm / 2}, 3);
        return size + 4 * e;
    }
}
