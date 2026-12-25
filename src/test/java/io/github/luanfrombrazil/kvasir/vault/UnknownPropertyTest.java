package io.github.luanfrombrazil.kvasir.vault;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.Properties;
import io.github.luanfrombrazil.kvasir.property.UnknownProperty;
import io.github.luanfrombrazil.kvasir.track.Track;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UnknownPropertyTest {

    @TempDir
    Path root;

    @Test
    void aKindFromANewerVersionSurvivesSavingTheCardAgain() throws IOException {
        String id;
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card card = vault.createCard(track, null, "Limites");
            card.properties().add(new UnknownProperty("future", Map.of("kind", "future", "level", 3)));
            vault.saveCard(track, card, null);
            id = card.id();
        }
        try (Vault vault = Vault.open(root)) {
            Track track = vault.tracks().getFirst();
            Card card = track.cards().stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
            card.setTitle("Limites e continuidade");
            vault.saveCard(track, card, null);
        }
        try (Vault vault = Vault.open(root)) {
            Card card = vault.tracks().getFirst().cards().getFirst();
            UnknownProperty kept = card.property(UnknownProperty.class).orElseThrow();
            assertEquals("future", kept.kind());
            assertEquals(Map.of("level", 3), kept.toData());
        }
    }

    @Test
    void theRetiredFlashcardIsStillDropped() {
        assertTrue(Properties.fromData("flashcard", Map.of("front", "x")).isEmpty());
        assertTrue(Properties.fromData(null, Map.of()).isEmpty());
    }
}
