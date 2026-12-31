package io.github.luanfrombrazil.kvasir.vault;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.track.Track;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A card file with values of the wrong kind is left out by name, never the whole vault. */
class MalformedCardTest {

    @TempDir
    Path root;

    @Test
    void aValueOfTheWrongKindIsAnErrorOfTheFile() {
        assertThrows(IOException.class, () -> TrackYaml.card(Map.of("id", "c", "title", "Limites", "dependencies", "a")));
        assertThrows(IOException.class, () -> TrackYaml.card(Map.of("id", "c", "title", "Limites", "fixed", List.of(1))));
        assertThrows(IOException.class, () -> TrackYaml.card(Map.of("id", "c", "title", "Limites", "captured", "ontem")));
        assertThrows(IOException.class, () -> TrackYaml.card(Map.of("title", "Sem id")));
    }

    @Test
    void anEmptyCardOfAnotherVersionIsNotACard() {
        assertThrows(IOException.class, () -> Vault.cardOf("c.yaml", ""));
        assertThrows(IOException.class, () -> Vault.cardOf("c.yaml", "{}"));
        assertThrows(IOException.class, () -> Vault.cardOf("c.yaml", "title: [aberto"));
    }

    @Test
    void theVaultOpensWithoutTheBrokenCard() throws Exception {
        Path file;
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card broken = vault.createCard(track, null, "Limites");
            vault.createCard(track, null, "Derivadas");
            file = root.resolve(track.folder()).resolve(".properties/cards/" + broken.id() + ".yaml");
        }
        Files.writeString(file, Files.readString(file) + "fixed: [1]\n");
        try (Vault again = Vault.open(root)) {
            assertEquals(List.of("Derivadas"), again.tracks().getFirst().cards().stream().map(Card::title).toList());
            assertTrue(again.unreadable().stream().anyMatch(name -> name.endsWith(file.getFileName().toString())));
        }
    }

    @Test
    void theListOfBrokenFilesIsTheOneOfTheLastReading() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card card = vault.createCard(track, null, "Limites");
            Path file = root.resolve(track.folder()).resolve(".properties/cards/" + card.id() + ".yaml");
            String good = Files.readString(file);
            Files.writeString(file, good + "fixed: [1]\n");
            vault.reloadTrack(track);
            vault.reloadTrack(track);
            assertEquals(1, vault.unreadable().size(), "read twice, listed twice: " + vault.unreadable());
            Files.writeString(file, good);
            vault.reloadTrack(track);
            assertEquals(List.of(), vault.unreadable(), "mended and read again, still listed");
        }
    }
}
