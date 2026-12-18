package io.github.luanfrombrazil.kvasir.graph.view.shape;

import io.github.luanfrombrazil.kvasir.graph.view.data.Look;

import java.util.HashMap;
import java.util.Map;

/** The painter of each shape. The plain card (topic) has none: the renderer draws it itself. */
public final class ShapePainters {

    private static final Map<Class<? extends Look>, ShapePainter> PAINTERS = new HashMap<>();

    static {
        register(Look.Container.class, new ContainerPainter());
        register(Look.Task.class, new TaskPainter());
        register(Look.Note.class, new NotePainter());
        register(Look.Video.class, new VideoPainter());
        register(Look.Project.class, new ProjectPainter());
        register(Look.Deck.class, new DeckPainter());
        register(Look.Flashcard.class, new FlashcardPainter());
        register(Look.File.class, new FilePainter());
    }

    private ShapePainters() {
    }

    public static void register(Class<? extends Look> look, ShapePainter painter) {
        PAINTERS.put(look, painter);
    }

    /** @return the painter, or null for the plain card */
    public static ShapePainter of(Look look) {
        return look == null ? null : PAINTERS.get(look.getClass());
    }
}
