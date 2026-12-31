package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.deck.Deck;
import io.github.luanfrombrazil.kvasir.deck.DeckPageView;
import io.github.luanfrombrazil.kvasir.deck.DeckStore;
import io.github.luanfrombrazil.kvasir.deck.Flashcard;
import io.github.luanfrombrazil.kvasir.flashcard.FlashcardSettings;
import io.github.luanfrombrazil.kvasir.flashcard.FlashcardType;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Pane;
import javafx.scene.input.KeyEvent;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The decks and their review in the Flashcards module (N-15), with no window. */
class DeckControllerTest {

    @TempDir
    Path root;

    private interface Steps {
        void run(DeckController decks, Track track) throws Exception;
    }

    @Test
    void desfazerPutsBackOnlyTheDeletedAmongWhatCameAfter() throws Exception {
        onFx((decks, track) -> {
            Deck deck = deck(decks, "Fórmulas", "a", "b");
            Deck other = deck(decks, "Outro", "x");
            decks.openDeck(deck.id());
            Flashcard a = deck.flashcards().getFirst();
            decks.deleteFlashcards(List.of(a.id()));
            Flashcard added = flashcard("c");
            deck.flashcards().add(added);
            decks.save(deck);
            decks.area().lookupAll(".button").stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(button -> "Desfazer".equals(button.getText())).findFirst().orElseThrow().fire();

            assertEquals(List.of("a", "b", "c"), deck.flashcards().stream().map(Flashcard::front).toList(),
                    "what came after the deletion was lost");
            assertEquals(List.of("x"), other.flashcards().stream().map(Flashcard::front).toList());
            Deck saved = new DeckStore(root).load().stream().filter(d -> d.id().equals(deck.id())).findFirst().orElseThrow();
            assertEquals(3, saved.flashcards().size());
        });
    }

    @Test
    void aDeckDeletedDuringItsReviewStaysDeleted() throws Exception {
        onFx((decks, track) -> {
            Deck deck = deck(decks, "Fórmulas", "a", "b");
            decks.startStudy(List.of(deck.id()));
            decks.studyView().applyCss();
            decks.studyView().lookupAll(".hyperlink").stream().filter(Hyperlink.class::isInstance).map(Hyperlink.class::cast)
                    .filter(link -> "Editar".equals(link.getText())).findFirst().orElseThrow().fire();
            assertEquals(2, decks.area().getChildren().size() == 1
                    ? ((Pane) decks.area().getChildren().getFirst()).getChildren().size() : 0, "Editar opens the fields");
            decks.deleteDecks(List.of(deck.id()));
            assertTrue(decks.area().getChildren().contains(decks.studyView())
                    && decks.area().getChildren().size() == 1, "the fields of a flashcard of the deck deleted are open");
            press(decks.studyView(), KeyCode.SPACE, false);
            press(decks.studyView(), KeyCode.DIGIT3, false);
            assertTrue(new DeckStore(root).load().isEmpty(), "an answer wrote the deck deleted again");
        });
    }

    @Test
    void aGapTakenOutWhileEditedIsNotAnswered() throws Exception {
        onFx((decks, track) -> {
            Deck deck = deck(decks, "Capitais");
            Flashcard cloze = new Flashcard();
            cloze.setType(FlashcardType.CLOZE);
            cloze.setFront("{França}: a capital é {Paris}.");
            deck.flashcards().add(cloze);
            decks.save(deck);
            decks.startStudy(List.of(deck.id()));
            decks.studyView().applyCss();
            decks.studyView().lookupAll(".hyperlink").stream().filter(Hyperlink.class::isInstance).map(Hyperlink.class::cast)
                    .filter(link -> "Editar".equals(link.getText())).findFirst().orElseThrow().fire();
            cloze.setFront("A capital é {Paris}.");
            decks.area().applyCss();
            decks.area().lookupAll(".deck-back").stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .findFirst().orElseThrow().fire();
            press(decks.studyView(), KeyCode.SPACE, false);
            press(decks.studyView(), KeyCode.DIGIT3, false);
            Flashcard saved = new DeckStore(root).load().getFirst().flashcards().getFirst();
            assertEquals(saved.keys(), saved.history().stream().map(Flashcard.Review::key).toList(),
                    "the answer went to the gap taken out");
        });
    }

    @Test
    void anEmptyReviewAskedLeavesTheOneGoingOn() throws Exception {
        onFx((decks, track) -> {
            Deck deck = deck(decks, "Fórmulas", "a");
            Deck empty = deck(decks, "Vazio");
            decks.startStudy(List.of(deck.id()));
            decks.startStudy(List.of(empty.id()));
            press(decks.studyView(), KeyCode.SPACE, false);
            press(decks.studyView(), KeyCode.DIGIT3, false);
            Flashcard saved = new DeckStore(root).load().stream().filter(d -> d.id().equals(deck.id()))
                    .findFirst().orElseThrow().flashcards().getFirst();
            assertEquals(1, saved.history().size(), "the review going on lost its answer");
        });
    }

    @Test
    void aDeckMadeWithTheCaixaDeEntradaOpenIsInTheList() throws Exception {
        onFx((decks, track) -> {
            open = vaultOpen.inbox();
            decks.createDeck("Na caixa");
            Deck deck = decks.all().stream().filter(d -> d.name().equals("Na caixa")).findFirst().orElseThrow();
            assertEquals(track.id(), deck.track(), "the deck went to the Caixa de entrada, where the list does not show it");
        });
    }

    /** What is open in the app: a track, or the Caixa de entrada. */
    private Track open;
    private Vault vaultOpen;

    private void onFx(Steps steps) throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            vaultOpen = vault;
            open = track;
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
                    DeckController decks = new DeckController(vault, host(vault, () -> open));
                    new Scene(decks.area(), 1200, 800);
                    steps.run(decks, track);
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(30, TimeUnit.SECONDS);
        }
    }

    private static Deck deck(DeckController decks, String name, String... fronts) throws IOException {
        decks.createDeck(name);
        Deck deck = decks.all().stream().filter(d -> d.name().equals(name)).findFirst().orElseThrow();
        for (String front : fronts) {
            deck.flashcards().add(flashcard(front));
        }
        decks.save(deck);
        return deck;
    }

    private static Flashcard flashcard(String front) {
        Flashcard flashcard = new Flashcard();
        flashcard.setFront(front);
        flashcard.setBack("resposta");
        return flashcard;
    }

    private static void press(Node node, KeyCode code, boolean ctrl) {
        node.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, ctrl, false, false));
    }

    /** A host of the module with no window: every question answered yes, the open track as given. */
    static DeckController.Host host(Vault vault, Supplier<Track> open) {
        return new DeckController.Host() {
            @Override
            public Vault vault() {
                return vault;
            }

            @Override
            public FlashcardSettings settings() {
                return FlashcardSettings.DEFAULT;
            }

            @Override
            public void attempt(MainView.Action action) {
                try {
                    action.run();
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }

            @Override
            public boolean confirm(String question, String yes) {
                return true;
            }

            @Override
            public Window window() {
                return null;
            }

            @Override
            public Optional<String> cardTitle(String cardId) {
                return Optional.empty();
            }

            @Override
            public Track currentTrack() {
                return open.get();
            }

            @Override
            public void showModule() {
            }

            @Override
            public void levelChanged() {
            }

            @Override
            public List<DeckPageView.Proposed> proposed(Deck deck) {
                return List.of();
            }

            @Override
            public void proposalAnswered(DeckPageView.Proposed proposed, boolean accept) {
            }

            @Override
            public void deckMenu(List<String> deckIds, Node owner, double screenX, double screenY) {
            }

            @Override
            public void flashcardMenu(List<String> flashcardIds, Node owner, double screenX, double screenY) {
            }
        };
    }
}
