package io.github.luanfrombrazil.kvasir.graph.view.shape;

import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;

/** Draws the cards of one shape (D-82). Each shape has its own painter, registered in {@link ShapePainters}. */
public interface ShapePainter {

    /** The card at the far, medium or near level, inside the frame. */
    void paint(Pen pen, CardData card, Frame frame);

    /** How tall the closed card is in world units; the layouts stack the cards by it. */
    default double height(CardData card) {
        return io.github.luanfrombrazil.kvasir.graph.Node.HEIGHT;
    }

    /**
     * The card at the dot level, centred on (x, y).
     *
     * @return false to keep the plain dot in the state's color
     */
    default boolean paintDot(Pen pen, CardData card, double x, double y, double radius, boolean selected) {
        return false;
    }
}
