package io.github.luanfrombrazil.secondbrain.graph.view.shape;

import io.github.luanfrombrazil.secondbrain.graph.Node;
import io.github.luanfrombrazil.secondbrain.graph.view.GraphRenderer.Control;
import io.github.luanfrombrazil.secondbrain.graph.view.camera.ZoomLevel;
import io.github.luanfrombrazil.secondbrain.graph.view.data.CardData;
import io.github.luanfrombrazil.secondbrain.graph.view.data.Look;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;
import javafx.scene.paint.ImagePattern;

import java.util.ArrayList;
import java.util.List;

/**
 * Vídeo, as on YouTube: the whole thumbnail in 16:9 at the card's width, with the play button that
 * opens the video in its middle, the length and the check in its corners, and below it a bar with
 * the title, the channel and the day it came out.
 */
final class VideoPainter implements ShapePainter {

    /** The thumbnail, 16:9 at the card's width. */
    static final double THUMBNAIL = Node.WIDTH * 9 / 16;
    /** The bar under the thumbnail: two lines of title and one of channel. */
    static final double BAR = 62;

    private static final Color EMPTY = Color.web("#1e1f22");
    private static final Color SHADE = Color.web("#000000", 0.12);
    private static final Color SHADE_DONE = Color.web("#1e1f22", 0.55);
    private static final Color BUTTON = Color.web("#000000", 0.55);
    private static final Color BUTTON_HOVER = Color.web("#000000", 0.8);
    private static final double STATE = 4;
    private static final double MARGIN = 12;

    @Override
    public double height(CardData card) {
        return THUMBNAIL + BAR;
    }

    @Override
    public void paint(Pen pen, CardData card, Frame f) {
        Look.Video look = (Look.Video) card.look();
        GraphicsContext g = pen.g();
        double e = f.e();
        double x = f.x();
        double y = f.y();
        double w = f.w();
        double h = f.h();
        double corner = f.px(16, 3);
        double r = corner / 2;
        double thumb = THUMBNAIL * e;

        g.setFill(Pen.CARD);
        g.fillRoundRect(x, y, w, h, corner, corner);

        boolean far = f.level() == ZoomLevel.FAR;
        Image picture = far ? null : look.ready();
        if (picture == null) {
            g.setFill(EMPTY);
        } else {
            // The picture covers the thumbnail cut to keep its proportions; a pattern follows the corners without a clip.
            double scale = Math.max(w / picture.getWidth(), thumb / picture.getHeight());
            double pw = picture.getWidth() * scale;
            double ph = picture.getHeight() * scale;
            g.setFill(new ImagePattern(picture, x + (w - pw) / 2, y + (thumb - ph) / 2, pw, ph, false));
        }
        topRounded(x, y, w, thumb, r).fill(g);
        if (picture != null) {
            g.setFill(look.done() ? SHADE_DONE : SHADE);
            topRounded(x, y, w, thumb, r).fill(g);
        }

        double middle = y + (STATE * e + thumb) / 2;
        if (f.level() == ZoomLevel.NEAR) {
            if (look.link() != null) {
                play(pen, f, look, x + w / 2, middle, 16 * e);
            } else {
                triangle(g, x + w / 2, middle, 10 * e, Pen.TEXT_DIM);
            }
            if (look.duration() != null) {
                duration(pen, look.duration(), x + w - 7 * e, y + thumb - 12 * e, e);
            }
            check(pen, f, look.done(), x + w - 16 * e, y + 18 * e, 8 * e);
        } else if (picture == null) {
            triangle(g, x + w / 2, middle, (far ? 16 : 10) * e, Pen.TEXT_DIM);
        }
        if (!far) {
            bar(pen, card, look, f, x, y + thumb, w, h - thumb);
        }

        g.setFill(card.stateColor());
        pen.topBand(x, y, w, f.px(STATE, 2), r);
        pen.outline(f, x, y, w, h, corner);
        if (card.inError()) {
            pen.errorMarks(x, y, w, h, corner);
        }
    }

    /** The title in up to two lines, and nearby the channel and the day in smaller, fainter text. */
    private static void bar(Pen pen, CardData card, Look.Video look, Frame f, double x, double top, double w,
                            double height) {
        double e = f.e();
        boolean near = f.level() == ZoomLevel.NEAR;
        double size = (near ? 12.5 : 16) * e;
        double line = size * 1.25;
        double room = w - 2 * MARGIN * e;
        if (near) {
            // Expand the card where it is, at the right of the title and in the middle of the bar, as the other cards do.
            room -= ContainerPainter.drawExpand(pen, f, x + w - MARGIN * e - 9 * e, top + height / 2);
        }
        // The lines are counted for the plain font; the bold one is a little wider.
        List<String> title = pen.lines(look.title() == null ? card.title() : look.title(), room * 0.93, size, false, 2);
        List<String> about = new ArrayList<>();
        if (look.channel() != null) {
            about.add(look.channel());
        }
        if (look.published() != null) {
            about.add(look.published());
        }
        boolean showAbout = near && !about.isEmpty();
        double block = title.size() * line + (showAbout ? 15 * e : 0);
        double first = top + Math.max(8 * e, (height - block) / 2);
        Color color = look.done() ? Pen.TEXT_DIM : Pen.TEXT;
        for (int i = 0; i < title.size(); i++) {
            pen.text(title.get(i), x + MARGIN * e, first + (i + 0.5) * line, room, size, true, color);
        }
        f.control(Control.Kind.TITLE, -1, x + MARGIN * e - 4 * e, first, room + 8 * e, title.size() * line);
        if (showAbout) {
            pen.text(String.join(" · ", about), x + MARGIN * e, first + title.size() * line + 8 * e, room,
                    10.5 * e, false, Pen.TEXT_DIM);
        }
    }

    /** A rectangle with only its top corners rounded. */
    static Pen.Outline topRounded(double x, double y, double w, double h, double r) {
        return new Pen.Outline().add(x, y + h)
                .arc(x + r, y + r, r, Math.PI, 1.5 * Math.PI, 8)
                .arc(x + w - r, y + r, r, 1.5 * Math.PI, 2 * Math.PI, 8)
                .add(x + w, y + h);
    }

    static void play(Pen pen, Frame f, Look.Video look, double x, double y, double radius) {
        boolean hovered = look.link() != null
                && f.control(Control.Kind.PLAY, -1, x - radius, y - radius, 2 * radius, 2 * radius);
        GraphicsContext g = pen.g();
        g.setFill(hovered ? BUTTON_HOVER : BUTTON);
        g.fillOval(x - radius, y - radius, 2 * radius, 2 * radius);
        triangle(g, x, y, radius * 0.5, Color.WHITE);
    }

    static void triangle(GraphicsContext g, double x, double y, double size, Color color) {
        g.setFill(color);
        g.fillPolygon(new double[]{x - size * 0.7, x - size * 0.7, x + size}, new double[]{y - size, y + size, y}, 3);
    }

    static void duration(Pen pen, String length, double right, double middle, double e) {
        double size = 10 * e;
        double width = pen.textWidth(length, size, true, 200 * e) + 8 * e;
        GraphicsContext g = pen.g();
        g.setFill(BUTTON_HOVER);
        g.fillRoundRect(right - width, middle - 7 * e, width, 14 * e, 6 * e, 6 * e);
        pen.centered(length, right - width / 2, middle, size, true, Color.WHITE);
    }

    static void check(Pen pen, Frame f, boolean done, double x, double y, double radius) {
        double target = Math.max(16, 2 * radius + 6 * f.e());
        boolean hovered = f.control(Control.Kind.DONE, -1, x - target / 2, y - target / 2, target, target);
        GraphicsContext g = pen.g();
        g.setFill(done ? Pen.DONE : hovered ? BUTTON_HOVER : BUTTON);
        g.fillOval(x - radius, y - radius, 2 * radius, 2 * radius);
        if (!done) {
            g.setStroke(Color.WHITE);
            g.setLineWidth(Math.max(1, 1.2 * f.e()));
            g.strokeOval(x - radius, y - radius, 2 * radius, 2 * radius);
        }
        pen.check(x, y, radius * 0.9, Color.WHITE, Math.max(1, 1.5 * f.e()));
    }
}
