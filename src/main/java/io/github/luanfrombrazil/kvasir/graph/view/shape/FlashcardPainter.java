package io.github.luanfrombrazil.kvasir.graph.view.shape;

import io.github.luanfrombrazil.kvasir.graph.view.GraphRenderer.Control;
import io.github.luanfrombrazil.kvasir.graph.view.camera.ZoomLevel;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;

/**
 * Flashcard: a spine in the deck's color, the question on top and the answer blurred below until
 * the eye reveals it. The review grades live on the review screen, not on the card.
 */
final class FlashcardPainter implements ShapePainter {

    private static final double SPINE = 6;

    @Override
    public void paint(Pen pen, CardData card, Frame f) {
        Look.Flashcard look = (Look.Flashcard) card.look();
        GraphicsContext g = pen.g();
        double e = f.e();
        double x = f.x();
        double y = f.y();
        double w = f.w();
        double h = f.h();
        double corner = f.px(8, 3);

        g.setFill(Palette.PANEL);
        g.fillRoundRect(x, y, w, h, corner, corner);
        // The spine: a rounded strip cut back to its width by the body's color.
        g.setFill(look.deckColor());
        g.fillRoundRect(x, y, SPINE * e + corner, h, corner, corner);
        g.setFill(Palette.PANEL);
        g.fillRect(x + SPINE * e, y, corner, h);
        pen.outline(f, x, y, w, h, corner);
        if (card.inError()) {
            pen.errorMarks(x, y, w, h, corner);
        }
        if (f.level() == ZoomLevel.FAR) {
            return;
        }

        double left = x + (SPINE + 10) * e;
        double right = x + w - 12 * e;
        if (f.level() == ZoomLevel.MEDIUM) {
            pen.monoLines(pen.lines(look.question(), right - left, 15 * e, true, 2), left, y + h / 2 - 9 * e,
                    19 * e, 15 * e, Palette.TEXT);
            return;
        }
        pen.text(look.deck(), left, y + 15 * e, right - left - 44 * e, 10.5 * e, false, Palette.TEXT_2);
        String due = look.dueInDays() <= 0 ? "hoje" : "em " + look.dueInDays() + "d";
        pen.mono(due, right, y + 15 * e, 44 * e, 10 * e, Palette.TEXT_2, TextAlignment.RIGHT);
        pen.monoLines(pen.lines(look.question(), right - left, 12.5 * e, true, 2), left, y + 37 * e, 15 * e,
                12.5 * e, Palette.TEXT);

        g.setStroke(Palette.BORDER);
        g.setLineWidth(1);
        g.setLineDashes(Math.max(2, 4 * e), Math.max(2, 3 * e));
        g.strokeLine(left, y + 66 * e, right, y + 66 * e);
        g.setLineDashes((double[]) null);

        double eyeX = right - 8 * e;
        double answerY = y + 85 * e;
        if (!f.revealed()) {
            g.setEffect(new GaussianBlur(Math.max(2, 5 * e)));
        }
        pen.mono(look.answer(), left, answerY, eyeX - left - 14 * e, 12 * e, Palette.TEXT, TextAlignment.LEFT);
        g.setEffect(null);
        eye(pen, f, eyeX, answerY, f.revealed());
    }

    /** The eye that shows or hides the answer; crossed out while the answer shows. */
    private static void eye(Pen pen, Frame f, double cx, double cy, boolean revealed) {
        double e = f.e();
        double target = Math.max(16, 20 * e);
        boolean hovered = f.control(Control.Kind.REVEAL, -1, cx - target / 2, cy - target / 2, target, target);
        GraphicsContext g = pen.g();
        Color color = hovered ? Palette.TEXT : Palette.TEXT_2;
        g.setStroke(color);
        g.setLineWidth(Math.max(1, 1.3 * e));
        g.strokeOval(cx - 7 * e, cy - 4 * e, 14 * e, 8 * e);
        g.setFill(color);
        g.fillOval(cx - 2.2 * e, cy - 2.2 * e, 4.4 * e, 4.4 * e);
        if (revealed) {
            g.strokeLine(cx - 7 * e, cy + 6 * e, cx + 7 * e, cy - 6 * e);
        }
    }
}
