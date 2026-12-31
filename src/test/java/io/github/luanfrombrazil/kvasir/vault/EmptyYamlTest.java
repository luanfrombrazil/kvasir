package io.github.luanfrombrazil.kvasir.vault;

import io.github.luanfrombrazil.kvasir.deck.Deck;
import io.github.luanfrombrazil.kvasir.deck.DeckStore;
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
 * An empty or broken track.yaml, or an empty deck file (a sync that left it half written): the
 * vault opens with the other tracks, the broken one is listed and its file is never written over;
 * an empty deck is not a deck.
 */
class EmptyYamlTest {

    @TempDir
    Path root;

    @Test
    void anEmptyOrBrokenTrackIsLeftOutAndListed() throws Exception {
        Path empty;
        Path broken;
        try (Vault vault = Vault.open(root)) {
            vault.createTrack("Cálculo");
            empty = root.resolve(vault.createTrack("Física").folder()).resolve(".properties/track.yaml");
            broken = root.resolve(vault.createTrack("Química").folder()).resolve(".properties/track.yaml");
        }
        Files.writeString(empty, "");
        Files.writeString(broken, "<<<<<<< HEAD\nid: x\n");
        try (Vault vault = Vault.open(root)) {
            assertEquals(List.of("Cálculo"), vault.tracks().stream().map(Track::name).toList());
            assertTrue(vault.unreadable().stream().anyMatch(f -> f.endsWith("track.yaml") && f.contains("sica")),
                    "the empty track is not listed: " + vault.unreadable());
            assertTrue(vault.unreadable().stream().anyMatch(f -> f.endsWith("track.yaml") && f.contains("mica")),
                    "the broken track is not listed: " + vault.unreadable());
            // What Baixar does after it: the tracks still unreadable are not brought in.
            assertTrue(vault.readNewTracks().isEmpty());
        }
        assertEquals("", Files.readString(empty), "the empty track was written over");
    }

    @Test
    void theDecksOfATrackLeftOutAreLeftOutToo() throws Exception {
        Path deckFile;
        Path trackFile;
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Química");
            new DeckStore(root).save(new Deck(track.id(), "Ligações"));
            Path folder = root.resolve(track.folder()).resolve(".properties");
            trackFile = folder.resolve("track.yaml");
            try (Stream<Path> decks = Files.list(folder.resolve("decks"))) {
                deckFile = decks.findFirst().orElseThrow();
            }
        }
        Files.writeString(trackFile, "");
        String deck = Files.readString(deckFile);
        assertTrue(new DeckStore(root).load().isEmpty(), "a deck of a track that is not in the vault was shown");
        assertEquals(deck, Files.readString(deckFile));
    }

    @Test
    void aTrackCutInTheMiddleOfItsFieldsIsLeftOut() throws Exception {
        Path file;
        try (Vault vault = Vault.open(root)) {
            vault.createTrack("Cálculo");
            file = root.resolve(vault.createTrack("Física").folder()).resolve(".properties/track.yaml");
        }
        Files.writeString(file, "id: t1\nname: Física\nselections:\n- id: s1\n  name: Nível\n");
        try (Vault vault = Vault.open(root)) {
            assertEquals(List.of("Cálculo"), vault.tracks().stream().map(Track::name).toList());
        }
        Files.writeString(file, "id: t1\nname: 123\nstates: oi\n");
        try (Vault vault = Vault.open(root)) {
            assertEquals(List.of("Cálculo"), vault.tracks().stream().map(Track::name).toList());
        }
    }

    @Test
    void aDeckWithNoIdButWithItsCardsIsStillRead() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Path folder = Files.createDirectories(root.resolve(track.folder()).resolve(".properties/decks"));
            Files.writeString(folder.resolve("antigo.yaml"), "name: Limites\ntrack: " + track.id() + "\n");
            assertEquals(List.of("Limites"), new DeckStore(root).load().stream().map(Deck::name).toList());
        }
    }

    @Test
    void anEmptyDeckIsNotADeck() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            DeckStore store = new DeckStore(root);
            Deck deck = new Deck(track.id(), "Limites");
            store.save(deck);
            Path folder = root.resolve(track.folder()).resolve(".properties/decks");
            Files.writeString(folder.resolve("vazio.yaml"), "");
            List<Deck> read = new DeckStore(root).load();
            assertEquals(List.of("Limites"), read.stream().map(Deck::name).toList());
        }
    }
}
