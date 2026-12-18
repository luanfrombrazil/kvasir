package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.SelectionProperty;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.track.Selection;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrackOptionsTest {

    @TempDir
    Path root;

    @Test
    void aStateTakenAwayLeavesItsCardsInAnotherOfTheSameCategory() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            TrackOptions options = new TrackOptions(vault, track);
            StateOption review = options.addState("Revisando", "#123456");
            Card card = new LevelEditor(vault, track).createCard("Limites", null);
            card.properties().removeIf(p -> p instanceof StateProperty);
            card.properties().add(new StateProperty(review.id()));
            assertTrue(options.removeState(review.id()));
            assertEquals("in-progress", card.property(StateProperty.class).orElseThrow().optionId());
            assertFalse(track.states().contains(review));
        }
    }

    @Test
    void theBaseStatesStayAndANewStateIsInProgress() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            TrackOptions options = new TrackOptions(vault, track);
            for (StateOption state : List.copyOf(track.states())) {
                assertTrue(state.base(), state.name());
                assertFalse(options.removeState(state.id()), state.name());
            }
            assertEquals(4, track.states().size());
            StateOption mine = options.addState("Revisando", "#123456");
            assertFalse(mine.base());
            assertEquals(StateOption.Category.IN_PROGRESS, mine.category());
            // A base state renamed and recolored keeps its category, whatever is asked.
            options.changeState("blocked", "Travado", "#ff0000", StateOption.Category.DONE);
            StateOption blocked = track.states().stream().filter(s -> s.id().equals("blocked")).findFirst().orElseThrow();
            assertEquals("Travado", blocked.name());
            assertEquals(StateOption.Category.BLOCKED, blocked.category());
            assertTrue(track.firstOption(StateOption.Category.BLOCKED).isPresent());
        }
    }

    @Test
    void statesAreRenamedRecoloredAndMoved() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            TrackOptions options = new TrackOptions(vault, track);
            options.changeState("done", "Feito", "#00ff00", null);
            StateOption done = track.states().stream().filter(s -> s.id().equals("done")).findFirst().orElseThrow();
            assertEquals("Feito", done.name());
            assertEquals(StateOption.Category.DONE, done.category());
            options.moveState("done", -1);
            assertEquals("done", track.states().get(track.states().size() - 2).id());
            options.moveState("blocked", -1);
            assertEquals("blocked", track.states().getFirst().id());
        }
    }

    @Test
    void anOptionTakenAwayLeavesNoCardPointingAtIt() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            track.selections().add(new Selection("area", "Área", List.of(new Selection.Option("pure", "Pura"))));
            TrackOptions options = new TrackOptions(vault, track);
            options.addOption("area", "Aplicada");
            options.renameSelection("area", "Campo");
            Selection area = track.selections().getFirst();
            assertEquals("Campo", area.name());
            assertEquals(List.of("Pura", "Aplicada"), area.options().stream().map(Selection.Option::name).toList());
            Card card = new LevelEditor(vault, track).createCard("Limites", null);
            card.properties().add(new SelectionProperty("area", "pure"));
            options.removeOption("area", "pure");
            assertTrue(card.property(SelectionProperty.class).isEmpty());
            options.removeSelection("area");
            assertTrue(track.selections().isEmpty());
        }
    }
}
