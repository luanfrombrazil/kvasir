package io.github.luanfrombrazil.kvasir.graph.view.shape;

import io.github.luanfrombrazil.kvasir.graph.view.GraphRenderer;
import io.github.luanfrombrazil.kvasir.graph.view.camera.ZoomLevel;

/**
 * Where and how one card is drawn, in screen coordinates.
 *
 * @param e           the camera's scale: world units times e give pixels
 * @param level       FAR, MEDIUM or NEAR
 * @param interactive whether its controls can be clicked; false while the card fades out
 * @param revealed    for a flashcard, whether the answer shows
 */
public record Frame(double x, double y, double w, double h, double e, ZoomLevel level, boolean selected,
                    boolean interactive, boolean revealed, Controls controls) {

    /** Registers a clickable part of the card. */
    @FunctionalInterface
    public interface Controls {
        /** @return whether the mouse is over it */
        boolean add(String cardId, GraphRenderer.Control.Kind kind, int index, double x, double y, double width,
                    double height);
    }

    /** A length in world units, in pixels, never below the minimum. */
    public double px(double units, double minimum) {
        return Math.max(minimum, units * e);
    }

    /** Registers the control when the card can be clicked. */
    boolean control(GraphRenderer.Control.Kind kind, int index, double x, double y, double width, double height) {
        return interactive && controls.add(null, kind, index, x, y, width, height);
    }

    /** Registers a control that acts on another card, such as a task of an inner card in the expanded Módulo. */
    boolean controlFor(String cardId, GraphRenderer.Control.Kind kind, int index, double x, double y, double width,
                       double height) {
        return interactive && controls.add(cardId, kind, index, x, y, width, height);
    }
}
