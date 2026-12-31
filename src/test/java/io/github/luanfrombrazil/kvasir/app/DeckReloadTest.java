package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.deck.Deck;
import io.github.luanfrombrazil.kvasir.deck.DeckStore;
import io.github.luanfrombrazil.kvasir.deck.Flashcard;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A deck changed outside the app (a git pull) while it is studied: it is read again in place, so
 * the next answer goes into the version from outside and the file keeps both. No window opens.
 */
class DeckReloadTest {

    @TempDir
    Path root;

    @Test
    void anAnswerAfterTheDeckIsReadAgainKeepsWhatCameFromOutside() throws Exception {
        onScreen((view, decks) -> {
            Deck deck = deckWith(decks, "Derivada de sen(x)");
            Flashcard card = deck.flashcards().getFirst();
            decks.startStudy(List.of(deck.id()));
            // Another computer renamed the deck and added a flashcard, and a pull brought it.
            DeckStore outside = new DeckStore(root);
            Deck theirs = outside.load().getFirst();
            theirs.setName("Fórmulas de fora");
            Flashcard added = new Flashcard();
            added.setFront("Integral de cos(x)");
            theirs.flashcards().add(added);
            outside.save(theirs);
            decks.reload();
            assertSame(deck, decks.all().getFirst(), "the deck was replaced while it is studied");
            Node study = decks.studyView();
            press(study, KeyCode.SPACE);
            press(study, KeyCode.DIGIT4);
            Deck saved = new DeckStore(root).load().getFirst();
            assertEquals("Fórmulas de fora", saved.name(), "the answer wrote over the version from outside");
            assertEquals(2, saved.flashcards().size(), "the answer wrote over the version from outside");
            assertEquals(1, saved.flashcard(card.id()).history().size(), "the answer was lost");
        });
    }

    @Test
    void aFlashcardDeletedOutsideLeavesTheReviewAndTheNextOneIsAnswered() throws Exception {
        onScreen((view, decks) -> {
            Deck deck = deckWith(decks, "Primeira", "Segunda");
            decks.startStudy(List.of(deck.id()));
            Flashcard asked = deck.flashcards().getFirst();
            DeckStore outside = new DeckStore(root);
            Deck theirs = outside.load().getFirst();
            theirs.flashcards().removeIf(f -> f.id().equals(asked.id()));
            outside.save(theirs);
            decks.reload();
            Node study = decks.studyView();
            press(study, KeyCode.SPACE);
            press(study, KeyCode.DIGIT4);
            Deck saved = new DeckStore(root).load().getFirst();
            assertEquals(1, saved.flashcards().size(), "the flashcard deleted outside came back");
            assertEquals(1, saved.flashcards().getFirst().history().size(), "the next question was not answered");
        });
    }

    @Test
    void theFieldsOfAFlashcardShowItAsItCameFromOutside() throws Exception {
        onScreen((view, decks) -> {
            Deck deck = deckWith(decks, "Antes");
            Flashcard card = deck.flashcards().getFirst();
            decks.openDeck(deck.id());
            decks.editFlashcard(card.id());
            DeckStore outside = new DeckStore(root);
            Deck theirs = outside.load().getFirst();
            theirs.flashcards().getFirst().setFront("Depois");
            outside.save(theirs);
            decks.reload();
            view.applyCss();
            view.layout();
            List<String> fields = view.lookupAll(".text-area").stream().filter(TextArea.class::isInstance)
                    .map(n -> ((TextArea) n).getText()).toList();
            assertTrue(fields.contains("Depois"), "the fields still show the old front: " + fields);
            assertEquals("Depois", card.front());
        });
    }

    private Deck deckWith(DeckController decks, String... fronts) throws IOException {
        decks.createDeck("Fórmulas");
        Deck deck = decks.all().getFirst();
        for (String front : fronts) {
            Flashcard card = new Flashcard();
            card.setFront(front);
            card.setBack("verso");
            deck.flashcards().add(card);
        }
        decks.save(deck);
        return deck;
    }

    private interface Check {
        void run(MainView view, DeckController decks) throws Exception;
    }

    private void onScreen(Check check) throws Exception {
        try (Vault vault = Vault.open(root)) {
            vault.createTrack("Cálculo");
            try {
                Platform.startup(() -> {
                });
            } catch (IllegalStateException alreadyStarted) {
                // started by another test
            }
            Platform.setImplicitExit(false);
            CompletableFuture<Void> done = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    MainView view = new MainView(vault);
                    Scene scene = new Scene(view, 1200, 800);
                    scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                    check.run(view, view.deckController());
                    view.close();
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(30, TimeUnit.SECONDS);
        }
    }

    private static void press(Node node, KeyCode code) {
        node.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }
}
