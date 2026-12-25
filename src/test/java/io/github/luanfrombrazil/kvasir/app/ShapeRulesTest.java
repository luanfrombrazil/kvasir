package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which shapes a card may take (D-111). */
class ShapeRulesTest {

    @TempDir
    Path root;

    @Test
    void aCardWithAnInnerGraphIsOnlyAModule() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor editor = new LevelEditor(vault, track);
            Card module = editor.createCard("Módulo", null);
            Card inner = editor.createCard("Dentro", null);
            track.cards().remove(inner);
            module.innerCards().add(inner);
            assertTrue(ShapeRules.allowed(module, CardShape.CONTAINER));
            for (CardShape shape : List.of(CardShape.TOPIC, CardShape.TASK, CardShape.NOTE, CardShape.VIDEO)) {
                assertFalse(ShapeRules.allowed(module, shape), shape.name());
            }
            editor.setShape(module, CardShape.TASK);
            assertEquals(CardShape.CONTAINER, TrackGraphBridge.shape(track, module));
        }
    }

    @Test
    void onlyACardWithAVideoIsAVideo() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor editor = new LevelEditor(vault, track);
            Card plain = editor.createCard("Sem vídeo", null);
            assertFalse(ShapeRules.allowed(plain, CardShape.VIDEO));
            for (CardShape shape : List.of(CardShape.CONTAINER, CardShape.TOPIC, CardShape.TASK, CardShape.NOTE)) {
                assertTrue(ShapeRules.allowed(plain, shape), shape.name());
            }
            editor.setShape(plain, CardShape.VIDEO);
            assertFalse(TrackGraphBridge.shape(track, plain) == CardShape.VIDEO);

            Card video = editor.createCard("Com vídeo", null);
            editor.add(video, io.github.luanfrombrazil.kvasir.property.PropertyKind.VIDEOS, p -> p.add("https://www.youtube.com/watch?v=dQw4w9WgXcQ"));
            assertTrue(ShapeRules.allowed(video, CardShape.VIDEO));
            editor.setShape(video, CardShape.VIDEO);
            assertEquals(CardShape.VIDEO, TrackGraphBridge.shape(track, video));
            // The last video taken away, the card stops being a Vídeo.
            editor.change(video, io.github.luanfrombrazil.kvasir.property.PropertyKind.VIDEOS, p -> p.videos().remove((int) 0));
            assertEquals(CardShape.TOPIC, TrackGraphBridge.shape(track, video));
        }
    }

    @Test
    void severalCardsGetOnlyWhatEveryOneAllows() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor editor = new LevelEditor(vault, track);
            Card plain = editor.createCard("A", null);
            Card video = editor.createCard("B", null);
            editor.add(video, io.github.luanfrombrazil.kvasir.property.PropertyKind.VIDEOS, p -> p.add("https://www.youtube.com/watch?v=dQw4w9WgXcQ"));
            assertFalse(ShapeRules.allowed(List.of(plain, video), CardShape.VIDEO));
            assertTrue(ShapeRules.allowed(List.of(plain, video), CardShape.TASK));
            assertFalse(ShapeRules.allowed(List.of(), CardShape.TASK));
        }
    }

    @Test
    void aTypeTheCardCannotHaveIsRefused() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor editor = new LevelEditor(vault, track);
            Card plain = editor.createCard("Sem vídeo", null);
            editor.setShape(plain, CardShape.NOTE);
            editor.setShape(plain, CardShape.VIDEO);
            assertEquals(CardShape.NOTE, TrackGraphBridge.shape(track, plain));

            Card module = editor.createCard("Módulo", null);
            Card inner = editor.createCard("Dentro", null);
            track.cards().remove(inner);
            module.innerCards().add(inner);
            editor.setShape(module, CardShape.TASK);
            assertEquals(CardShape.CONTAINER, TrackGraphBridge.shape(track, module));

            Card task = editor.createCard("Tarefa", null);
            editor.setShape(task, CardShape.TASK);
            assertEquals(CardShape.TASK, TrackGraphBridge.shape(track, task));
        }
    }
}
