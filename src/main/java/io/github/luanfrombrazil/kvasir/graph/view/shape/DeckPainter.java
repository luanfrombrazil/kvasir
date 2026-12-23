package io.github.luanfrombrazil.kvasir.graph.view.shape;

import io.github.luanfrombrazil.kvasir.graph.view.camera.ZoomLevel;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.TextAlignment;

/**
 * Baralho, as in the screens: a blue cover with the layers icon and the name, a ring with the
 * cards of today and how much of the deck they are, the counts by kind in a row and the size
 * of the deck; the edges of the cards show below and to the right.
 */
final class DeckPainter implements ShapePainter {

    private static final double COVER = 36;
    private static final String LAYERS = "M12 2L21 7L12 12L3 7L12 2Z M3 12L12 17L21 12 M3 17L12 22L21 17";

    @Override
    public void paint(Pen pen, CardData card, Frame f) {
        Look.Deck look = (Look.Deck) card.look();
        GraphicsContext g = pen.g();
        double e = f.e();
        double x = f.x();
        double y = f.y();
        double w = f.w();
        double h = f.h();
        double corner = f.px(16, 3);

        // The edges of the cards behind, 2 units apart, alternating the two grays.
        for (int layer = 4; layer >= 1; layer--) {
            double shift = 2 * layer * e;
            double inset = 2 * layer * e;
            g.setFill(layer % 2 == 0 ? Palette.RAISED : Palette.PANEL);
            g.fillRoundRect(x + shift, y + shift, w - inset * 2 + shift, h, corner, corner);
            if (f.level() != ZoomLevel.FAR) {
                g.setStroke(Palette.BORDER);
                g.setLineWidth(1);
                g.strokeRoundRect(x + shift, y + shift, w - inset * 2 + shift, h, corner, corner);
            }
        }
        g.setFill(Palette.PANEL);
        g.fillRoundRect(x, y, w, h, corner, corner);
        g.setFill(Palette.SELECTED);
        pen.topBand(x, y, w, COVER * e, corner / 2);
        pen.outline(f, x, y, w, h, corner);
        if (card.inError()) {
            pen.errorMarks(x, y, w, h, corner);
        }
        if (f.level() == ZoomLevel.FAR) {
            return;
        }

        double margin = 12 * e;
        double iconSize = 15 * e;
        icon(g, x + margin, y + COVER * e / 2 - iconSize / 2, iconSize);
        boolean near = f.level() == ZoomLevel.NEAR;
        pen.text(card.title(), x + margin + iconSize + 8 * e, y + COVER * e / 2, w - 2 * margin - iconSize - 8 * e,
                (near ? 13 : 17) * e, true, Palette.TEXT);

        double bodyY = y + COVER * e + (h - COVER * e) / 2;
        double r = 20 * e;
        double ringX = x + margin + r + 2 * e;
        ring(pen, look, ringX, bodyY, r, Math.max(2, 3.5 * e));
        pen.centered(String.valueOf(look.due()), ringX, bodyY, (near ? 14 : 17) * e, true, Palette.TEXT);
        if (!near) {
            return;
        }
        // The counts by kind in a row, then the size of the deck.
        int[] counts = {look.newCards(), look.learning(), look.review()};
        Color[] colors = {Palette.DOING, Palette.AVAILABLE, Palette.DONE};
        double cx = ringX + r + 12 * e;
        double rowY = bodyY - 8 * e;
        for (int i = 0; i < 3; i++) {
            double dot = 3 * e;
            g.setFill(colors[i]);
            g.fillOval(cx, rowY - dot, 2 * dot, 2 * dot);
            String number = String.valueOf(counts[i]);
            pen.mono(number, cx + 2 * dot + 4 * e, rowY, 30 * e, 11 * e, Palette.TEXT_2, TextAlignment.LEFT);
            cx += 2 * dot + 4 * e + pen.monoWidth(number, 11 * e) + 10 * e;
        }
        pen.text(look.cards() + (look.cards() == 1 ? " carta" : " cartas"), ringX + r + 12 * e, bodyY + 10 * e,
                w - 2 * margin - 2 * r, 11 * e, false, Palette.TEXT_3);
    }

    /** The layers icon of the screens. */
    private static void icon(GraphicsContext g, double x, double y, double size) {
        g.save();
        g.translate(x, y);
        g.scale(size / 24, size / 24);
        g.setStroke(Palette.TEXT);
        g.setLineWidth(2);
        g.setLineCap(StrokeLineCap.ROUND);
        g.setLineJoin(StrokeLineJoin.ROUND);
        g.beginPath();
        g.appendSVGPath(LAYERS);
        g.stroke();
        g.restore();
    }

    /** Today's cards as a share of the deck: a blue arc clockwise from the top over the gray ring. */
    private static void ring(Pen pen, Look.Deck look, double cx, double cy, double r, double width) {
        GraphicsContext g = pen.g();
        g.setLineWidth(width);
        g.setStroke(Palette.TRACK);
        g.strokeOval(cx - r, cy - r, 2 * r, 2 * r);
        if (look.cards() <= 0 || look.due() <= 0) {
            return;
        }
        double extent = 360.0 * Math.min(1, (double) look.due() / look.cards());
        g.setLineCap(StrokeLineCap.ROUND);
        g.setStroke(Palette.DOING);
        g.strokeArc(cx - r, cy - r, 2 * r, 2 * r, 90, -extent, ArcType.OPEN);
        g.setLineCap(StrokeLineCap.SQUARE);
    }
}
