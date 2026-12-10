package io.github.luanfrombrazil.secondbrain.deck;

import io.github.luanfrombrazil.secondbrain.flashcard.Answer;
import io.github.luanfrombrazil.secondbrain.flashcard.FlashcardType;
import io.github.luanfrombrazil.secondbrain.flashcard.Fsrs;
import io.github.luanfrombrazil.secondbrain.flashcard.ReviewItem;
import io.github.luanfrombrazil.secondbrain.flashcard.Study;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The deck as an object of its own (2.3.3, D-115): its flashcards, its questions and its file. */
class DeckModelTest {

    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 10);

    @TempDir
    Path root;

    @Test
    void eachTypeAsksItsQuestions() {
        Flashcard card = new Flashcard();
        card.setFront("O que é uma derivada?");
        assertEquals(List.of("front"), card.keys());
        card.setInverter(true);
        assertEquals(List.of("front", "back"), card.keys(), "the Inversor asks both ways");
        card.setType(FlashcardType.CLOZE);
        card.setFront("A derivada de {x²} é {2x}.");
        assertEquals(List.of("c1", "c2"), card.keys());
        card.setType(FlashcardType.TYPE_ANSWER);
        assertEquals(List.of("front"), card.keys());
        card.setType(FlashcardType.CHOICE);
        assertEquals(List.of("front"), card.keys());
        card.setType(FlashcardType.OCCLUSION);
        card.regions().add(new Flashcard.Region(0.1, 0.1, 0.2, 0.2, Flashcard.Cover.BLUR));
        card.regions().add(new Flashcard.Region(0.5, 0.5, 0.2, 0.2, Flashcard.Cover.GRID));
        assertEquals(List.of("r0", "r1"), card.keys());
    }

    @Test
    void changingTheTypeKeepsTheText() {
        Flashcard card = new Flashcard();
        card.setFront("Capital da França");
        card.setBack("Paris");
        card.setType(FlashcardType.TYPE_ANSWER);
        assertEquals("Capital da França", card.front());
        assertEquals("Paris", card.back());
        card.setType(FlashcardType.OCCLUSION);
        assertEquals("Capital da França", card.front(), "the Pergunta");
        assertEquals("Paris", card.back(), "the Resposta");
    }

    @Test
    void aDeckMayHaveNoCardAndIsPutInAGraphOnlyWhereAsked() {
        Deck deck = new Deck("track", "Fórmulas");
        assertTrue(deck.cards().isEmpty());
        assertNull(deck.placementIn(null));
        deck.place(null, 10, 20);
        deck.place(null, 30, 40);
        assertEquals(new Deck.Placement(null, 30, 40), deck.placementIn(null), "moved, not doubled");
        assertEquals(1, deck.placements().size());
        deck.unplace(null);
        assertTrue(deck.placements().isEmpty());
    }

    @Test
    void theCountsOfTodayComeFromEachQuestion() {
        Deck deck = new Deck("track", "Fórmulas");
        Flashcard a = new Flashcard();
        a.setInverter(true);
        Flashcard b = new Flashcard();
        b.setItem(new Fsrs(0.9).next(ReviewItem.fresh("front"), Answer.GOOD, NOW.minusSeconds(3600)));
        deck.flashcards().addAll(List.of(a, b));
        assertEquals(new Study.Today(2, 1, 0), deck.today(NOW, TODAY, 20, 200));
        assertFalse(deck.upToDate(NOW, TODAY, 20, 200));
        assertTrue(new Deck("track", "Vazio").upToDate(NOW, TODAY, 20, 200));
    }

    @Test
    void theDeckIsKeptInItsOwnFile() throws Exception {
        DeckStore store = new DeckStore(root);
        Deck deck = new Deck("track", "Fórmulas");
        deck.setColor("#3574f0");
        deck.cards().add("card-1");
        deck.place("card-2", 5, 6);
        Flashcard basic = new Flashcard();
        basic.setFront("d/dx sen(x)");
        basic.setBack("cos(x)");
        basic.backImages().add(".secondbrain/library/grafico.png");
        ReviewItem good = new Fsrs(0.9).next(basic.item("front"), Answer.GOOD, NOW);
        basic.answered(good, Answer.GOOD, NOW);
        Flashcard choice = new Flashcard();
        choice.setType(FlashcardType.CHOICE);
        choice.choices().add(new Flashcard.Choice("2", false));
        choice.choices().add(new Flashcard.Choice("4", true));
        Flashcard occlusion = new Flashcard();
        occlusion.setType(FlashcardType.OCCLUSION);
        occlusion.setImage(".secondbrain/library/mapa.png");
        occlusion.regions().add(new Flashcard.Region(0.1, 0.2, 0.3, 0.4, Flashcard.Cover.HATCH));
        deck.flashcards().addAll(List.of(basic, choice, occlusion));
        store.save(deck);
        assertTrue(Files.exists(root.resolve(".secondbrain/decks/" + deck.id() + ".yaml")));

        Deck read = store.load().getFirst();
        assertEquals("Fórmulas", read.name());
        assertEquals("#3574f0", read.color());
        assertEquals(Set.of("card-1"), read.cards());
        assertEquals(new Deck.Placement("card-2", 5, 6), read.placementIn("card-2"));
        Flashcard back = read.flashcard(basic.id());
        assertEquals("cos(x)", back.back());
        assertEquals(List.of(".secondbrain/library/grafico.png"), back.backImages());
        assertEquals(good, back.item("front"));
        assertEquals(List.of(new Flashcard.Review(NOW, "front", Answer.GOOD, good.interval())), back.history());
        assertEquals(List.of(new Flashcard.Choice("2", false), new Flashcard.Choice("4", true)),
                read.flashcard(choice.id()).choices());
        assertEquals(Flashcard.Cover.HATCH, read.flashcard(occlusion.id()).regions().getFirst().cover());

        store.forgetTrack(new java.util.ArrayList<>(List.of(read)), "other");
        assertEquals(1, store.load().size(), "another track's deletion leaves it");
        java.util.List<Deck> all = new java.util.ArrayList<>(store.load());
        store.forgetTrack(all, "track");
        assertTrue(all.isEmpty() && store.load().isEmpty(), "its track's deletion takes it away");
    }
}
