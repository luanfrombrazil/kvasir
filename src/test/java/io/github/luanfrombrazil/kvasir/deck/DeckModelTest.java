package io.github.luanfrombrazil.kvasir.deck;

import io.github.luanfrombrazil.kvasir.flashcard.Answer;
import io.github.luanfrombrazil.kvasir.flashcard.FlashcardType;
import io.github.luanfrombrazil.kvasir.flashcard.Fsrs;
import io.github.luanfrombrazil.kvasir.flashcard.Phase;
import io.github.luanfrombrazil.kvasir.flashcard.ReviewItem;
import io.github.luanfrombrazil.kvasir.flashcard.ReviewItems;
import io.github.luanfrombrazil.kvasir.flashcard.Study;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
        assertEquals(2, card.keys().size(), "one question a gap");
        card.setType(FlashcardType.TYPE_ANSWER);
        assertEquals(List.of("front"), card.keys());
        card.setType(FlashcardType.CHOICE);
        assertEquals(List.of("front"), card.keys());
        card.setType(FlashcardType.OCCLUSION);
        card.regions().add(new Flashcard.Region(0.1, 0.1, 0.2, 0.2, Flashcard.Cover.BLUR));
        card.regions().add(new Flashcard.Region(0.5, 0.5, 0.2, 0.2, Flashcard.Cover.GRID));
        assertEquals(card.regions().stream().map(Flashcard.Region::key).toList(), card.keys(), "one question an area");
    }

    @Test
    void aGapPutBeforeAnotherLeavesItItsSchedule() {
        Flashcard card = new Flashcard();
        card.setType(FlashcardType.CLOZE);
        card.setFront("A capital é {Paris}.");
        card.setItem(reviewed(card.keys().getFirst()));
        card.setFront("{França}: a capital é {Paris}.");
        assertEquals(List.of(Phase.NEW, Phase.REVIEW), phases(card), "França is new, Paris keeps its review");
        card.setFront("A capital é {Paris}.");
        assertEquals(List.of(Phase.REVIEW), phases(card), "taking França out gives Paris back its own");
    }

    @Test
    void anAreaTakenOutLeavesTheOthersTheirSchedule() {
        Flashcard card = new Flashcard();
        card.setType(FlashcardType.OCCLUSION);
        card.regions().add(new Flashcard.Region(0.1, 0.1, 0.2, 0.2, Flashcard.Cover.BLUR));
        card.regions().add(new Flashcard.Region(0.5, 0.5, 0.2, 0.2, Flashcard.Cover.GRID));
        card.setItem(reviewed(card.keys().get(1)));
        card.regions().removeFirst();
        assertEquals(List.of(Phase.REVIEW), phases(card), "the area left keeps its review");
        card.regions().set(0, card.regions().getFirst().covered(Flashcard.Cover.HATCH));
        assertEquals(List.of(Phase.REVIEW), phases(card), "another cover is the same area");
    }

    @Test
    void questionsKeptByTheirNumberKeepTheirSchedule() {
        Map<String, Object> gaps = new LinkedHashMap<>();
        gaps.put("type", FlashcardType.CLOZE.key());
        gaps.put("front", "{França}: a capital é {Paris}.");
        gaps.put("items", Map.of("c2", ReviewItems.toData(reviewed("c2"))));
        gaps.put("history", List.of(Map.of("at", NOW.toString(), "key", "c2", "answer", 3, "interval", 3)));
        Flashcard cloze = Flashcard.fromData(gaps);
        assertEquals(List.of(Phase.NEW, Phase.REVIEW), phases(cloze));
        cloze.setFront("A capital é {Paris}.");
        assertEquals(List.of(Phase.REVIEW), phases(cloze), "once named, the gap goes on being Paris");
        assertEquals(cloze.keys(), cloze.history().stream().map(Flashcard.Review::key).toList());

        Map<String, Object> areas = new LinkedHashMap<>();
        areas.put("type", FlashcardType.OCCLUSION.key());
        areas.put("regions", List.of(Map.of("x", 0.1, "y", 0.1, "w", 0.2, "h", 0.2, "cover", "blur"),
                Map.of("x", 0.5, "y", 0.5, "w", 0.2, "h", 0.2, "cover", "grid")));
        areas.put("items", Map.of("r1", ReviewItems.toData(reviewed("r1"))));
        Flashcard occlusion = Flashcard.fromData(Flashcard.fromData(areas).toData());
        assertEquals(List.of(Phase.NEW, Phase.REVIEW), phases(occlusion), "the names stay through the file");
        occlusion.regions().removeFirst();
        assertEquals(List.of(Phase.REVIEW), phases(occlusion));
    }

    private static ReviewItem reviewed(String key) {
        return new ReviewItem(key, Phase.REVIEW, NOW.plus(Duration.ofDays(3)), 3, 0, ReviewItem.START_EASE, 3, 5, 1,
                0, null, NOW);
    }

    private static List<Phase> phases(Flashcard card) {
        return card.reviewItems().stream().map(ReviewItem::phase).toList();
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
        basic.backImages().add("grafico.png");
        ReviewItem good = new Fsrs(0.9).next(basic.item("front"), Answer.GOOD, NOW);
        basic.answered(good, Answer.GOOD, NOW);
        Flashcard choice = new Flashcard();
        choice.setType(FlashcardType.CHOICE);
        choice.choices().add(new Flashcard.Choice("2", false));
        choice.choices().add(new Flashcard.Choice("4", true));
        Flashcard occlusion = new Flashcard();
        occlusion.setType(FlashcardType.OCCLUSION);
        occlusion.setImage("mapa.png");
        occlusion.regions().add(new Flashcard.Region(0.1, 0.2, 0.3, 0.4, Flashcard.Cover.HATCH));
        deck.flashcards().addAll(List.of(basic, choice, occlusion));
        store.save(deck);
        assertTrue(Files.exists(root.resolve(".kvasir/decks/" + deck.id() + ".yaml")));

        Deck read = store.load().getFirst();
        assertEquals("Fórmulas", read.name());
        assertEquals("#3574f0", read.color());
        assertEquals(Set.of("card-1"), read.cards());
        assertEquals(new Deck.Placement("card-2", 5, 6), read.placementIn("card-2"));
        Flashcard back = read.flashcard(basic.id());
        assertEquals("cos(x)", back.back());
        assertEquals(List.of("grafico.png"), back.backImages());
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
