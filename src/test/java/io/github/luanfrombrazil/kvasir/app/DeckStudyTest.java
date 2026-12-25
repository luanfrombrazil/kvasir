package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.deck.DeckStore;
import io.github.luanfrombrazil.kvasir.deck.Flashcard;
import io.github.luanfrombrazil.kvasir.flashcard.Answer;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Estudar a deck (R1 to R3): each answer is saved at once, and the end says the deck is up to date. */
class DeckStudyTest {

    @TempDir
    Path root;

    @Test
    void studyingADeckSavesEachAnswerAndEndsUpToDate() throws Exception {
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
                    view.deckController().createDeck("Fórmulas");
                    var deck = view.deckController().all().getFirst();
                    Flashcard card = new Flashcard();
                    card.setFront("Derivada de sen(x)");
                    card.setBack("cos(x)");
                    deck.flashcards().add(card);
                    view.deckController().startStudy(List.of(deck.id()));
                    var study = view.deckController().studyView();
                    assertTrue(texts(study).contains("1 de 1 hoje"));
                    press(study, KeyCode.SPACE);
                    press(study, KeyCode.DIGIT4);
                    assertEquals(1, card.history().size());
                    assertEquals(Answer.EASY, card.history().getFirst().answer());
                    var saved = new DeckStore(root).load().getFirst().flashcards().getFirst();
                    assertEquals(1, saved.history().size(), "saved at once");
                    assertTrue(texts(study).contains("Fórmulas em dia"));
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(30, TimeUnit.SECONDS);
        }
    }

    @Test
    void theMenusOfTheDecksAndOfTheFlashcards() throws Exception {
        try (Vault vault = Vault.open(root)) {
            vault.createTrack("Cálculo");
            vault.createTrack("Física");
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
                    view.deckController().createDeck("Fórmulas");
                    var deck = view.deckController().all().getFirst();
                    Flashcard a = new Flashcard();
                    a.setFront("A");
                    Flashcard b = new Flashcard();
                    b.setFront("B");
                    deck.flashcards().addAll(List.of(a, b));
                    var menu = view.contextMenus().deckMenuItems(List.of(deck.id()));
                    assertEquals(List.of("Estudar", "Novo flashcard", "Abrir", "Renomear", "Copiar", "Ligar a card",
                            "Mover", "Exportar", "", "Excluir"), texts(menu));
                    menu = view.contextMenus().deckMenuItems(List.of());
                    assertEquals(List.of("Novo baralho", "Importar", "Colar", "Selecionar tudo"),
                            texts(menu));

                    view.deckController().copyDecks(List.of(deck.id()));
                    view.deckController().pasteDecks();
                    assertEquals(2, view.deckController().all().size());
                    assertTrue(view.deckController().all().stream().anyMatch(d -> d.name().equals("Fórmulas (cópia)")
                            && d.flashcards().size() == 2));

                    view.deckController().openDeck(deck.id());
                    menu = view.contextMenus().flashcardMenuItems(List.of(a.id()));
                    assertEquals(List.of("Editar", "Marcar como", "Suspender", "Copiar", "Mover", "Histórico",
                            "Reiniciar", "", "Excluir"), texts(menu));
                    view.deckController().suspend(List.of(a.id()), true);
                    assertTrue(a.suspended());
                    menu = view.contextMenus().flashcardMenuItems(List.of(a.id()));
                    assertTrue(texts(menu).contains("Reativar"), "Suspender only for the active");

                    view.deckController().deleteFlashcards(List.of(a.id()));
                    assertEquals(List.of(b), deck.flashcards());
                    press(view, KeyCode.Z, true);
                    assertEquals(List.of(a, b), deck.flashcards(), "Ctrl Z puts it back where it was");

                    view.deckController().moveDeck(deck.id(), vault.tracks().get(1).id());
                    assertEquals(vault.tracks().get(1).id(), new DeckStore(root).load().stream()
                            .filter(d -> d.id().equals(deck.id())).findFirst().orElseThrow().track());
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(30, TimeUnit.SECONDS);
        }
    }

    private static List<String> texts(List<javafx.scene.control.MenuItem> menu) {
        return menu.stream().map(i -> i.getText() == null ? "" : i.getText()).toList();
    }

    private static void press(javafx.scene.Node node, KeyCode code, boolean ctrl) {
        node.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, ctrl, false, false));
    }

    private static void press(javafx.scene.Node node, KeyCode code) {
        node.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    private static List<String> texts(javafx.scene.Node root) {
        root.applyCss();
        return root.lookupAll(".label").stream().filter(Label.class::isInstance).map(n -> ((Label) n).getText())
                .toList();
    }
}
