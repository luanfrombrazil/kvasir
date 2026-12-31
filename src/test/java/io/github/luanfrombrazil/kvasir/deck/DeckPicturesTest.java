package io.github.luanfrombrazil.kvasir.deck;

import io.github.luanfrombrazil.kvasir.flashcard.FlashcardType;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pictures of the flashcards go with their deck (R-10): kept beside it in its track, by a
 * name that does not say which track or vault, so a deck exported, imported in a track of another
 * name or moved to another track still shows them.
 */
class DeckPicturesTest {

    @TempDir
    Path temp;

    @Test
    void aDeckImportedInATrackOfAnotherNameShowsItsPictures() throws Exception {
        Path mine = temp.resolve("mine");
        track(mine, "Calculo", "calculo");
        Path picture = mine.resolve("Calculo/.properties/flashcards/grafico.png");
        Files.createDirectories(picture.getParent());
        Files.write(picture, new byte[]{1, 2, 3});
        Deck deck = new Deck("calculo", "Derivadas");
        Flashcard flashcard = new Flashcard();
        flashcard.setFront("d/dx x²");
        // As the pictures were kept before: from the root of the vault, with the track's folder.
        flashcard.frontImages().add("Calculo/.properties/flashcards/grafico.png");
        deck.flashcards().add(flashcard);
        new DeckStore(mine).save(deck);
        Deck kept = new DeckStore(mine).load().getFirst();
        Path file = temp.resolve("Derivadas" + DeckExport.EXTENSION);
        DeckExport.write(kept, file, new DeckPictures(mine, null));

        Path theirs = temp.resolve("theirs");
        track(theirs, "Analise", "analise");
        Deck read = DeckExport.read(file, new DeckPictures(theirs, null), "analise");
        String path = read.flashcards().getFirst().frontImages().getFirst();
        assertTrue(Files.isRegularFile(inTrack(theirs, "analise", path)), "the picture does not open: " + path);
        assertEquals(3, Files.size(inTrack(theirs, "analise", path)));
        assertFalse(Files.exists(theirs.resolve("Calculo")), "the import made the other vault's track folder");
    }

    @Test
    void thePicturesKeptFromTheVaultsRootComeToTheDecksTrack() throws Exception {
        Path vault = temp.resolve("vault");
        track(vault, "Calculo", "calculo");
        Path old = vault.resolve(".kvasir/library/Flashcards/mapa.png");
        Files.createDirectories(old.getParent());
        Files.write(old, new byte[]{4, 5});
        Deck deck = new Deck("calculo", "Mapas");
        Flashcard occlusion = new Flashcard();
        occlusion.setType(FlashcardType.OCCLUSION);
        occlusion.setImage(".kvasir/library/Flashcards/mapa.png");
        deck.flashcards().add(occlusion);
        new DeckStore(vault).save(deck);

        Flashcard read = new DeckStore(vault).load().getFirst().flashcards().getFirst();
        assertEquals("mapa.png", read.image());
        assertEquals(2, Files.size(inTrack(vault, "calculo", read.image())));
        assertEquals("mapa.png", new DeckStore(vault).load().getFirst().flashcards().getFirst().image(),
                "the new place is written down");
    }

    @Test
    void onlyAPictureTheAppKeptInTheVaultComesIn() throws Exception {
        Path vault = temp.resolve("vault");
        track(vault, "Calculo", "calculo");
        Path secret = temp.resolve("segredo.png");
        Files.write(secret, new byte[]{9});
        Path text = vault.resolve(".kvasir/library/livro.txt");
        Files.createDirectories(text.getParent());
        Files.writeString(text, "texto");
        Deck deck = new Deck("calculo", "De outra pessoa");
        Flashcard flashcard = new Flashcard();
        List<String> paths = List.of(secret.toString(), "../segredo.png", ".kvasir/library/livro.txt",
                ".kvasir/library/Flashcards/ainda-nao-veio.png");
        flashcard.frontImages().addAll(paths);
        deck.flashcards().add(flashcard);
        DeckStore store = new DeckStore(vault);
        store.save(deck);

        Deck read = store.load().getFirst();
        assertEquals(paths, read.flashcards().getFirst().frontImages(), "a path kept, to be tried again");
        assertFalse(Files.exists(store.pictures().folder("calculo")), "a file from outside came into the track");
        assertEquals(null, store.pictures().file(read, secret.toString()));
        assertEquals(null, store.pictures().file(read, ".kvasir/library/livro.txt"));
    }

    @Test
    void flashcardsPastedInADeckOfAnotherTrackShowTheirPictures() throws Exception {
        Path vault = temp.resolve("vault");
        track(vault, "Calculo", "calculo");
        track(vault, "Fisica", "fisica");
        DeckStore store = new DeckStore(vault);
        Deck from = deckWith(vault, "calculo", "Movimento", "seta.png");
        Deck to = new Deck("fisica", "Forças");
        to.flashcards().add(from.flashcards().getFirst().copy(true));
        store.pictures().bring(to.flashcards(), "calculo", "fisica");

        assertTrue(Files.isRegularFile(inTrack(vault, "fisica", "seta.png")));
        assertTrue(Files.isRegularFile(inTrack(vault, "calculo", "seta.png")), "the copied one keeps it");
    }

    @Test
    void aDeckMovedToAnotherTrackTakesItsPictures() throws Exception {
        Path vault = temp.resolve("vault");
        track(vault, "Calculo", "calculo");
        track(vault, "Fisica", "fisica");
        Deck moving = deckWith(vault, "calculo", "Movimento", "seta.png");
        Deck staying = deckWith(vault, "calculo", "Vetores", "seta.png", "eixo.png");
        DeckStore store = new DeckStore(vault);
        store.save(moving);
        store.save(staying);
        List<Deck> decks = store.load();
        Deck deck = decks.stream().filter(d -> d.name().equals("Movimento")).findFirst().orElseThrow();

        deck.setTrack("fisica");
        store.save(deck);
        store.pictures().carry(deck.flashcards(), "calculo", "fisica", decks);

        assertTrue(Files.isRegularFile(inTrack(vault, "fisica", "seta.png")), "the picture stayed behind");
        assertTrue(Files.isRegularFile(inTrack(vault, "calculo", "seta.png")), "another deck there still shows it");
        Deck alone = decks.stream().filter(d -> d.name().equals("Vetores")).findFirst().orElseThrow();
        alone.setTrack("fisica");
        store.save(alone);
        store.pictures().carry(alone.flashcards(), "calculo", "fisica", decks);
        assertFalse(Files.exists(inTrack(vault, "calculo", "eixo.png")), "nothing there shows it any more");
        assertTrue(Files.isRegularFile(inTrack(vault, "fisica", "eixo.png")));
    }

    @Test
    void flashcardsMovedToADeckOfAnotherTrackTakeTheirPictures() throws Exception {
        Path vault = temp.resolve("vault");
        track(vault, "Calculo", "calculo");
        track(vault, "Fisica", "fisica");
        DeckStore store = new DeckStore(vault);
        store.save(deckWith(vault, "calculo", "Movimento", "seta.png"));
        store.save(new Deck("fisica", "Forças"));
        List<Deck> decks = store.load();
        Deck from = decks.stream().filter(d -> d.name().equals("Movimento")).findFirst().orElseThrow();
        Deck to = decks.stream().filter(d -> d.name().equals("Forças")).findFirst().orElseThrow();
        List<Flashcard> moving = List.copyOf(from.flashcards());
        from.flashcards().removeAll(moving);
        to.flashcards().addAll(moving);
        store.pictures().carry(moving, from.track(), to.track(), decks);

        assertTrue(Files.isRegularFile(inTrack(vault, "fisica", "seta.png")));
        assertFalse(Files.exists(inTrack(vault, "calculo", "seta.png")));
    }

    private static Deck deckWith(Path vault, String track, String name, String... pictures) throws IOException {
        Deck deck = new Deck(track, name);
        Flashcard flashcard = new Flashcard();
        flashcard.setFront(name);
        for (String picture : pictures) {
            Path file = inTrack(vault, track, picture);
            Files.createDirectories(file.getParent());
            Files.write(file, new byte[]{7});
            flashcard.backImages().add(picture);
        }
        deck.flashcards().add(flashcard);
        return deck;
    }

    /** Where a picture of a deck of the track is: its flashcards folder, beside its decks. */
    private static Path inTrack(Path vault, String track, String picture) {
        return Vault.dataFolder(vault, track).resolve("flashcards").resolve(picture);
    }

    private static void track(Path vault, String folder, String id) throws IOException {
        Path file = vault.resolve(folder).resolve(Vault.PROPERTIES).resolve(Vault.TRACK_FILE);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "id: " + id + "\nname: " + folder + "\n");
    }
}
