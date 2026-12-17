package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.app.CardActions.Action;
import io.github.luanfrombrazil.secondbrain.app.CardActions.Target;
import io.github.luanfrombrazil.secondbrain.card.CardShape;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CardActionsTest {

    @AfterEach
    void reset() {
        CardActions.load(null);
    }

    @Test
    void everyCardOpensItsNoteUntilAnotherIsChosen() {
        for (Target target : List.of(Target.CONTAINER, Target.TOPIC, Target.TASK, Target.NOTE, Target.VIDEO, Target.PROJECT)) {
            assertEquals(Action.OPEN_NOTE, CardActions.of(target));
        }
        assertEquals(Action.OPEN_IN_APP, CardActions.of(Target.FILE));
        assertEquals(Action.OPEN_DECK, CardActions.of(Target.DECK));
        assertTrue(CardActions.toData().isEmpty());
    }

    @Test
    void theChoicesAreKeptAndOnlyTheOffersCount() {
        CardActions.set(Target.TASK, Action.MARK_DONE);
        CardActions.set(Target.DECK, Action.STUDY);
        // Not offered for a Nota: nothing changes.
        CardActions.set(Target.NOTE, Action.PLAY_VIDEO);
        Map<String, String> data = CardActions.toData();
        assertEquals(Map.of("task", "mark_done", "deck", "study"), data);
        CardActions.load(null);
        assertEquals(Action.OPEN_NOTE, CardActions.of(Target.TASK));
        CardActions.load(Map.of("task", "mark_done", "deck", "study", "note", "play_video", "video", "nada"));
        assertEquals(Action.MARK_DONE, CardActions.of(Target.TASK));
        assertEquals(Action.STUDY, CardActions.of(Target.DECK));
        assertEquals(Action.OPEN_NOTE, CardActions.of(Target.NOTE));
        assertEquals(Action.OPEN_NOTE, CardActions.of(Target.VIDEO));
    }

    @Test
    void eachTypeHasItsRowInTheOrderOfTheList() {
        assertEquals(List.of("Módulo", "Assunto", "Atividade", "Nota", "Vídeo", "Projeto", "Arquivo", "Baralho"),
                java.util.Arrays.stream(Target.values()).map(Target::title).toList());
        assertEquals(List.of(Action.OPEN_NOTE, Action.OPEN_INNER, Action.EXPAND), Target.CONTAINER.options());
        assertEquals(Target.VIDEO, Target.of(CardShape.VIDEO));
        assertEquals(Target.TOPIC, Target.of(null));
    }
}
