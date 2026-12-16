package io.github.luanfrombrazil.secondbrain.deck;

import io.github.luanfrombrazil.secondbrain.flashcard.Answer;
import io.github.luanfrombrazil.secondbrain.flashcard.Fsrs;
import io.github.luanfrombrazil.secondbrain.flashcard.Phase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the menus of the Flashcards do to the decks (5.11). */
class DeckMenuModelTest {

    private static final Instant NOW = Instant.parse("2026-12-16T12:00:00Z");

    @TempDir
    Path root;

    private static Flashcard answered() {
        Flashcard card = new Flashcard();
        card.setFront("Derivada de sen(x)");
        card.setBack("cos(x)");
        var item = new Fsrs(0.9).next(card.item("front"), Answer.GOOD, NOW);
        card.answered(item, Answer.GOOD, NOW);
        return card;
    }

    @Test
    void suspendMarkResetAndCopy() {
        Deck deck = new Deck("track", "Cálculo");
        Flashcard card = answered();
        deck.flashcards().add(card);
        var day = NOW.atZone(ZoneOffset.UTC).toLocalDate();
        card.setSuspended(true);
        assertTrue(deck.sources().isEmpty(), "a suspended flashcard is out of the review");
        assertTrue(Deck.fromData(deck.toData(1)).flashcards().getFirst().suspended());
        card.setSuspended(false);

        Flashcard fresh = new Flashcard();
        fresh.setFront("x");
        fresh.markStudied(true, NOW);
        assertEquals(Phase.REVIEW, fresh.item("front").phase());
        assertTrue(fresh.studied());
        fresh.markStudied(false, NOW);
        assertFalse(fresh.studied());

        card.reset();
        assertTrue(card.history().isEmpty());
        assertEquals(Phase.NEW, card.item("front").phase());

        Flashcard again = answered();
        Flashcard copy = again.copy(true);
        assertNotEquals(again.id(), copy.id());
        assertEquals("cos(x)", copy.back());
        assertFalse(copy.studied(), "a pasted copy starts new");
        assertTrue(again.copy(false).studied(), "an imported one keeps its progress");

        Deck pasted = deck.copy("track", "Cálculo (cópia)");
        assertNotEquals(deck.id(), pasted.id());
        assertEquals(1, pasted.flashcards().size());
        assertEquals(1, pasted.today(NOW, day, 20, 200).fresh());
    }

    @Test
    void exportAndImportCarryTheFlashcardsAndThePictures() throws Exception {
        Path vault = root.resolve("vault");
        Path picture = vault.resolve("Biblioteca/Flashcards/a.png");
        Files.createDirectories(picture.getParent());
        Files.write(picture, new byte[]{1, 2, 3});
        Deck deck = new Deck("track", "Anatomia");
        deck.cards().add("card");
        deck.place(null, 1, 2);
        Flashcard card = answered();
        card.frontImages().add("Biblioteca/Flashcards/a.png");
        deck.flashcards().add(card);
        Path file = root.resolve("Anatomia" + DeckExport.EXTENSION);
        DeckExport.write(deck, file, vault);

        Path other = root.resolve("other");
        Deck read = DeckExport.read(file, other, "mine");
        assertEquals("Anatomia", read.name());
        assertEquals("mine", read.track());
        assertTrue(read.cards().isEmpty() && read.placements().isEmpty(), "no graph and no card of the other vault");
        assertNotEquals(card.id(), read.flashcards().getFirst().id());
        assertTrue(read.flashcards().getFirst().studied());
        assertEquals(3, Files.size(other.resolve("Biblioteca/Flashcards/a.png")));
    }
}
