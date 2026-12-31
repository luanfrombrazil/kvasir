package io.github.luanfrombrazil.kvasir.vault;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardTree;
import io.github.luanfrombrazil.kvasir.track.Track;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A Módulo whose file broke (a typo, a merge left half done): it is left out, and so is its inner
 * graph, whose files are not touched. Once the Módulo's file is fixed, the inner cards are back
 * inside it. When the vault opens, when the track is read again, and with a save in between.
 */
class UnreadableParentTest {

    @TempDir
    Path root;

    @Test
    void theInnerCardsWaitForTheirModuloWhenTheVaultOpens() throws Exception {
        Ids ids = vaultWithAModulo();
        Path file = cardFile(ids.module);
        String good = Files.readString(file);
        Files.writeString(file, "id: [quebrado\n");
        try (Vault vault = Vault.open(root)) {
            Track track = vault.tracks().getFirst();
            assertEquals(List.of("Derivadas"), titles(track.cards()), "the inner cards went to the root");
            // Anything saved meanwhile leaves the inner cards as they were.
            vault.saveCards(track, CardTree.all(track.cards()));
            vault.saveTrack(track);
        }
        Files.writeString(file, good);
        try (Vault vault = Vault.open(root)) {
            assertBackInside(vault.tracks().getFirst(), ids);
        }
    }

    @Test
    void theInnerCardsWaitForTheirModuloWhenTheTrackIsReadAgain() throws Exception {
        Ids ids = vaultWithAModulo();
        Path file = cardFile(ids.module);
        String good = Files.readString(file);
        try (Vault vault = Vault.open(root)) {
            Files.writeString(file, "id: [quebrado\n");
            Track track = vault.tracks().getFirst();
            vault.reloadTrack(track);
            assertEquals(List.of("Derivadas"), titles(track.cards()), "the inner cards went to the root");
            vault.saveCards(track, CardTree.all(track.cards()));
            Files.writeString(file, good);
            vault.reloadTrack(track);
            assertBackInside(track, ids);
        }
    }

    @Test
    void aCardLeftFromBeforeTheTrackWasReadAgainIsNotWritten() throws Exception {
        Ids ids = vaultWithAModulo();
        Path file = cardFile(ids.module);
        String good = Files.readString(file);
        try (Vault vault = Vault.open(root)) {
            Track before = vault.tracks().getFirst();
            Card inner = CardTree.all(before.cards()).stream().filter(c -> c.id().equals(ids.inner)).findFirst().orElseThrow();
            Files.writeString(file, "id: [quebrado\n");
            Track track = before;
            vault.reloadTrack(track);
            // An editor still holding the card of before saves it.
            vault.saveCards(track, List.of(inner));
            Files.writeString(file, good);
            vault.reloadTrack(track);
            assertBackInside(track, ids);
        }
    }

    @Test
    void aTrackWithCardsWaitingCanBeDeletedAndBroughtBack() throws Exception {
        Ids ids = vaultWithAModulo();
        Files.writeString(cardFile(ids.module), "id: [quebrado\n");
        Path outside = Files.createTempDirectory("trilha");
        try (Vault vault = Vault.open(root)) {
            Track track = vault.tracks().getFirst();
            Path folder = root.resolve(track.folder());
            Vault.copyTree(folder, outside.resolve("calculo"));
            vault.deleteTrack(track);
            // The same track, brought back from a copy: its cards are not in the vault any more.
            vault.importTrack(outside.resolve("calculo"));
        }
    }

    @Test
    void aCardWhoseParentIsGoneStaysInSight() throws Exception {
        Ids ids = vaultWithAModulo();
        // The Módulo was deleted on another computer, and its inner card was not.
        Files.delete(cardFile(ids.module));
        try (Vault vault = Vault.open(root)) {
            List<String> shown = titles(CardTree.all(vault.tracks().getFirst().cards()));
            assertTrue(shown.contains("Limites laterais"), "a card whose Módulo is gone vanished: " + shown);
        }
    }

    private record Ids(String module, String inner, String deeper) {
    }

    private Ids vaultWithAModulo() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card module = vault.createCard(track, null, "Limites");
            vault.createCard(track, null, "Derivadas");
            Card inner = vault.createCard(track, module, "Limites laterais");
            Card deeper = vault.createCard(track, inner, "Exemplos");
            return new Ids(module.id(), inner.id(), deeper.id());
        }
    }

    private Path cardFile(String id) throws Exception {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(f -> f.getFileName().toString().equals(id + ".yaml")).findFirst().orElseThrow();
        }
    }

    private static void assertBackInside(Track track, Ids ids) {
        assertEquals(List.of("Derivadas", "Limites"), titles(track.cards()).stream().sorted().toList());
        Card module = track.cards().stream().filter(c -> c.id().equals(ids.module)).findFirst().orElseThrow();
        assertEquals(List.of(ids.inner), module.innerCards().stream().map(Card::id).toList(),
                "the inner card is not back inside its Módulo");
        assertEquals(List.of(ids.deeper), module.innerCards().getFirst().innerCards().stream().map(Card::id).toList());
    }

    private static List<String> titles(List<Card> cards) {
        return cards.stream().map(Card::title).toList();
    }
}
