package io.github.luanfrombrazil.secondbrain.graph.view.shape;

import io.github.luanfrombrazil.secondbrain.graph.view.camera.ZoomLevel;
import io.github.luanfrombrazil.secondbrain.graph.view.GraphRenderer.Control;
import io.github.luanfrombrazil.secondbrain.graph.view.data.CardData;
import io.github.luanfrombrazil.secondbrain.graph.view.data.Look;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;

import java.util.List;

/** Nota: a sheet of glass in the note's color, the graph showing through, held by translucent tape. */
final class NotePainter implements ShapePainter {

    /** A note without a color. */
    static final Color GREY = Color.web("#9da0a8");
    private static final Color TAPE = Color.web("#edebe0", 0.28);
    private static final Color TAPE_EDGE = Color.web("#edebe0", 0.18);
    private static final Color SHADOW = Color.web("#000000", 0.22);
    private static final double TAPE_LENGTH = 64;
    private static final double CORNER_TAPE_LENGTH = 46;
    private static final double TAPE_WIDTH = 17;
    private static final int TEETH = 4;
    private static final double DOT = 12;

    @Override
    public void paint(Pen pen, CardData card, Frame f) {
        Look.Note look = (Look.Note) card.look();
        Color color = look.color() == null ? GREY : look.color();
        GraphicsContext g = pen.g();
        double e = f.e();
        double x = f.x();
        double y = f.y();
        double w = f.w();
        double h = f.h();
        double corner = f.px(2, 1);

        // A soft shadow below and to the right only, so the glass stays clear.
        g.setFill(SHADOW);
        g.fillRect(x + 3 * e, y + h, w - 1 * e, 3 * e);
        g.fillRect(x + w, y + 3 * e, 3 * e, h);
        g.setFill(new LinearGradient(x, y, x + w, y + h, false, CycleMethod.NO_CYCLE,
                new Stop(0, Pen.alpha(color, 0.20)), new Stop(1, Pen.alpha(color, 0.13))));
        g.fillRoundRect(x, y, w, h, corner, corner);
        g.setStroke(f.selected() ? Pen.SELECTION : Pen.alpha(color, 0.45));
        g.setLineWidth(f.selected() ? 2 : 1);
        g.strokeRoundRect(x, y, w, h, corner, corner);
        if (card.inError()) {
            pen.errorMarks(x, y, w, h, corner);
        }

        Color ink = look.color() == null ? Pen.TEXT : color;
        double margin = 14 * e;
        if (f.level() == ZoomLevel.MEDIUM) {
            pen.text(card.title(), x + margin, y + h / 2 + 4 * e, w - 2 * margin, 19 * e, true, ink);
            f.control(Control.Kind.TITLE, -1, x + margin - 4 * e, y + h / 2 - 12 * e, w - 2 * margin + 8 * e, 32 * e);
        } else if (f.level() == ZoomLevel.NEAR) {
            pen.text(card.title(), x + margin, y + 32 * e, w - 2 * margin, 15 * e, true, ink);
            f.control(Control.Kind.TITLE, -1, x + margin - 4 * e, y + 20 * e, w - 2 * margin + 8 * e, 24 * e);
            List<CardData.Task> tasks = card.tasks();
            for (int i = 0; i < Math.min(3, tasks.size()); i++) {
                pen.text("· " + tasks.get(i).text(), x + margin, y + (54 + i * 16) * e, w - 2 * margin, 11.5 * e,
                        false, Pen.alpha(Pen.TEXT, tasks.get(i).done() ? 0.45 : 0.8));
            }
        }
        drawTape(pen, look, x, y, w, e);
    }

    private static void drawTape(Pen pen, Look.Note look, double x, double y, double w, double e) {
        double tilt = look.tapeAngle();
        switch (look.tape()) {
            case CENTER -> tape(pen, x + w / 2, y + 1 * e, TAPE_LENGTH * e, tilt, e);
            case OFFSET -> tape(pen, x + w * 0.74, y + 1 * e, TAPE_LENGTH * e, tilt + 3, e);
            case TWO_CORNERS -> {
                tape(pen, x + 9 * e, y + 7 * e, CORNER_TAPE_LENGTH * e, -42 + tilt, e);
                tape(pen, x + w - 9 * e, y + 7 * e, CORNER_TAPE_LENGTH * e, 42 + tilt, e);
            }
            case ONE_CORNER -> tape(pen, x + w - 9 * e, y + 7 * e, CORNER_TAPE_LENGTH * e, 42 + tilt, e);
        }
    }

    /** One strip of tape centred on (cx, cy), turned by the angle, with jagged torn ends. */
    static void tape(Pen pen, double cx, double cy, double length, double degrees, double e) {
        GraphicsContext g = pen.g();
        double half = length / 2;
        double width = TAPE_WIDTH * e;
        double tooth = 2.5 * e;
        Pen.Outline strip = new Pen.Outline();
        strip.add(-half, -width / 2).add(half, -width / 2);
        for (int i = 1; i <= TEETH * 2; i++) {
            strip.add(half - (i % 2 == 1 ? tooth : 0), -width / 2 + width * i / (TEETH * 2));
        }
        strip.add(-half, width / 2);
        for (int i = 1; i < TEETH * 2; i++) {
            strip.add(-half + (i % 2 == 1 ? tooth : 0), width / 2 - width * i / (TEETH * 2));
        }
        g.save();
        g.translate(cx, cy);
        g.rotate(degrees);
        g.setFill(TAPE);
        strip.fill(g);
        g.setStroke(TAPE_EDGE);
        g.setLineWidth(0.8);
        g.strokeLine(-half + tooth, -width / 2, half - tooth, -width / 2);
        g.strokeLine(-half + tooth, width / 2, half - tooth, width / 2);
        g.restore();
    }

    /** A small square in the note's color. */
    @Override
    public boolean paintDot(Pen pen, CardData card, double x, double y, double radius, boolean selected) {
        Look.Note look = (Look.Note) card.look();
        GraphicsContext g = pen.g();
        g.setFill(look.color() == null ? GREY : look.color());
        g.fillRect(x - DOT / 2, y - DOT / 2, DOT, DOT);
        if (selected) {
            g.setStroke(Pen.SELECTION);
            g.setLineWidth(1.5);
            g.strokeRect(x - DOT / 2 - 2, y - DOT / 2 - 2, DOT + 4, DOT + 4);
        }
        return true;
    }
}
