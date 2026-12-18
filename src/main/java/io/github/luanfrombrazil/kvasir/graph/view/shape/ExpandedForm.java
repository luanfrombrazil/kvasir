package io.github.luanfrombrazil.kvasir.graph.view.shape;

import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;

/** How a shape draws its card opened in place (D-95, D-106): it grows from its top left corner. */
public interface ExpandedForm {

    /** The size of the opened card in world units, {width, height}. */
    double[] size(CardData card);

    /** Draws the opened card in the frame, whose size is {@link #size}. */
    void paint(Pen pen, CardData card, Frame f);

    /** Where its shadow starts, from the left of the form, for a form whose left part stands apart. */
    default double shadowLeft(CardData card) {
        return 0;
    }
}
