package io.github.luanfrombrazil.kvasir.graph.view.shape;

import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;

import java.util.HashMap;
import java.util.Map;

/**
 * The expanded form of each shape: the Módulo (D-95), the Vídeo, the Atividade and the Nota
 * (D-106). A shape without one opens as the plain panel, downwards and at the card's width.
 */
public final class ExpandedForms {

    private static final Map<Class<? extends Look>, ExpandedForm> FORMS = new HashMap<>();

    static {
        register(Look.Container.class, new ExpandedForm() {
            @Override
            public double[] size(CardData card) {
                return ExpandedModule.size(card);
            }

            @Override
            public void paint(Pen pen, CardData card, Frame f) {
                ExpandedModule.paint(pen, card, f);
            }
        });
        register(Look.Video.class, new ExpandedVideo());
        register(Look.Project.class, new ExpandedProject());
        register(Look.Task.class, new ExpandedActivity());
        register(Look.Note.class, new ExpandedNote());
    }

    private ExpandedForms() {
    }

    public static void register(Class<? extends Look> look, ExpandedForm form) {
        FORMS.put(look, form);
    }

    /** Whether the card opens in a form of its own instead of the plain panel. */
    public static boolean applies(CardData card) {
        return card.look() != null && FORMS.containsKey(card.look().getClass());
    }

    public static double[] size(CardData card) {
        return FORMS.get(card.look().getClass()).size(card);
    }

    public static void paint(Pen pen, CardData card, Frame f) {
        FORMS.get(card.look().getClass()).paint(pen, card, f);
    }

    public static double shadowLeft(CardData card) {
        return FORMS.get(card.look().getClass()).shadowLeft(card);
    }
}
