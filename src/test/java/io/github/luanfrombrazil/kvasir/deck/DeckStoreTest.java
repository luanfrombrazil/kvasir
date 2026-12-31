package io.github.luanfrombrazil.kvasir.deck;

import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A track whose track.yaml cannot be read does not send the decks of another one out of it (N-17). */
class DeckStoreTest {

    @TempDir
    Path root;

    @Test
    void aBrokenTrackBeforeLeavesTheDeckInItsTrack() throws Exception {
        Path broken = root.resolve("Algebra").resolve(Vault.PROPERTIES).resolve(Vault.TRACK_FILE);
        Files.createDirectories(broken.getParent());
        Files.writeString(broken, "id: [sem fim\nname: : :\n");
        Path good = root.resolve("Calculo").resolve(Vault.PROPERTIES).resolve(Vault.TRACK_FILE);
        Files.createDirectories(good.getParent());
        Files.writeString(good, "id: calculo\nname: Cálculo\n");
        Deck deck = new Deck("calculo", "Derivadas");
        DeckStore store = new DeckStore(root);
        store.save(deck);
        Path inTrack = root.resolve("Calculo/.properties/decks/" + deck.id() + ".yaml");
        assertTrue(Files.exists(inTrack), "the deck did not go to its track");

        DeckStore again = new DeckStore(root);
        List<Deck> decks = again.load();
        again.save(decks.getFirst());
        assertTrue(Files.exists(inTrack), "the deck left its track");
        assertFalse(Files.exists(root.resolve(".kvasir/decks/" + deck.id() + ".yaml")), "the deck went to .kvasir");
        assertEquals("Derivadas", new DeckStore(root).load().getFirst().name());
    }

    @Test
    void itsOwnTrackUnreadableForAMomentKeepsTheDeckWhereItIs() throws Exception {
        Path track = root.resolve("Calculo").resolve(Vault.PROPERTIES).resolve(Vault.TRACK_FILE);
        Files.createDirectories(track.getParent());
        Files.writeString(track, "id: calculo\nname: Cálculo\n");
        DeckStore store = new DeckStore(root);
        Deck deck = new Deck("calculo", "Derivadas");
        store.save(deck);
        Deck read = store.load().getFirst();
        // A git done outside leaves its marks in the track.yaml.
        Files.writeString(track, "<<<<<<< HEAD\nid: calculo\n=======\nid: outro\n>>>>>>> lá\n");
        read.setName("Derivadas e integrais");
        store.save(read);

        Path inTrack = root.resolve("Calculo/.properties/decks/" + deck.id() + ".yaml");
        assertTrue(Files.exists(inTrack), "the copy in the track was deleted");
        assertFalse(Files.exists(root.resolve(".kvasir/decks/" + deck.id() + ".yaml")), "the deck went to .kvasir");
        Files.writeString(track, "id: calculo\nname: Cálculo\n");
        assertEquals("Derivadas e integrais", new DeckStore(root).load().getFirst().name());
    }

    @Test
    void aTrackFolderGoneIsNotMadeAgain() throws Exception {
        Path track = root.resolve("Calculo").resolve(Vault.PROPERTIES).resolve(Vault.TRACK_FILE);
        Files.createDirectories(track.getParent());
        Files.writeString(track, "id: calculo\nname: Cálculo\n");
        DeckStore store = new DeckStore(root);
        store.save(new Deck("calculo", "Derivadas"));
        Deck read = store.load().getFirst();
        try (Stream<Path> files = Files.walk(root.resolve("Calculo"))) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(file);
            }
        }
        store.save(read);
        assertFalse(Files.exists(root.resolve("Calculo")), "the track folder came back without its track.yaml");
        assertEquals("Derivadas", new DeckStore(root).load().getFirst().name(), "the deck is not seen");
    }
}
