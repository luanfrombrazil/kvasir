package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.deck.Deck;
import io.github.luanfrombrazil.kvasir.deck.DeckStore;
import io.github.luanfrombrazil.kvasir.deck.Flashcard;
import io.github.luanfrombrazil.kvasir.ui.Hands;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;

/**
 * On screen: a deck studied while a pull renames it and changes the question asked: the review
 * goes on with the version from outside, and the answer keeps it. Only runs with:
 * mvn test -Dcapture=true -Dtest=DeckReloadScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class DeckReloadScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    @TempDir
    Path root;

    private MainView view;

    @Test
    void theReviewGoesOnWithTheDeckFromOutside() throws Exception {
        try (Vault vault = Vault.open(root)) {
            vault.createTrack("Cálculo");
            Hands.play(() -> view = new MainView(vault), 1440, 900, CSS, hands -> {
                hands.then(() -> disk(() -> {
                    DeckController decks = view.deckController();
                    decks.createDeck("Fórmulas");
                    Deck deck = decks.all().getFirst();
                    for (String front : List.of("Derivada de sen(x)", "Derivada de cos(x)")) {
                        Flashcard card = new Flashcard();
                        card.setFront(front);
                        card.setBack("resposta");
                        deck.flashcards().add(card);
                    }
                    decks.save(deck);
                    decks.startStudy(List.of(deck.id()));
                }));
                hands.pause(30);
                hands.capture("baralho-antes-de-baixar.png");
                hands.then(() -> disk(() -> {
                    DeckStore outside = new DeckStore(root);
                    Deck theirs = outside.load().getFirst();
                    theirs.setName("Fórmulas de fora");
                    theirs.flashcards().getFirst().setFront("Derivada de sen(x), mudada no outro computador");
                    outside.save(theirs);
                    view.deckController().reload();
                }));
                hands.pause(30);
                hands.capture("baralho-depois-de-baixar.png");
                hands.check(() -> view.deckController().all().getFirst().name().equals("Fórmulas de fora"),
                        () -> "the deck did not take the version from outside");
            });
        }
    }

    private interface DiskStep {
        void run() throws IOException;
    }

    private static void disk(DiskStep step) {
        try {
            step.run();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
