package io.github.luanfrombrazil.kvasir.deck;

import io.github.luanfrombrazil.kvasir.flashcard.Answer;
import io.github.luanfrombrazil.kvasir.flashcard.FlashcardType;
import io.github.luanfrombrazil.kvasir.flashcard.Fsrs;
import io.github.luanfrombrazil.kvasir.flashcard.ReviewItem;
import io.github.luanfrombrazil.kvasir.ui.Fonts;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The page of a deck (D1, 5.11), without a window. The pictures only with -Dcapture=true. */
class DeckPageViewTest {

    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");

    @Test
    void thePageListsTheFlashcardsAndShowsTheAgendaAndTheHistory() throws Exception {
        run(() -> {
            Deck deck = new Deck("track", "Cálculo · fórmulas");
            Flashcard basic = new Flashcard();
            basic.setFront("Derivada de sen(x)");
            basic.setBack("cos(x)");
            Fsrs fsrs = new Fsrs(0.9);
            ReviewItem item = basic.item("front");
            Instant at = NOW.minusSeconds(86400 * 3);
            for (Answer answer : List.of(Answer.GOOD, Answer.GOOD, Answer.AGAIN)) {
                item = fsrs.next(item, answer, at);
                basic.answered(item, answer, at);
                at = at.plusSeconds(3600);
            }
            Flashcard cloze = new Flashcard();
            cloze.setType(FlashcardType.CLOZE);
            cloze.setFront("A derivada de {x²} é {2x}.");
            deck.flashcards().addAll(List.of(basic, cloze));
            List<String> edited = new ArrayList<>();
            DeckPageView page = new DeckPageView();
            page.setActions(new DeckPageView.Actions() {
                @Override
                public void edit(String flashcardId) {
                    edited.add(flashcardId);
                }
            });
            Scene scene = scene(page);
            page.show(deck, deck.today(NOW, NOW.atZone(ZoneOffset.UTC).toLocalDate(), 20, 200), NOW, ZoneOffset.UTC);
            layout(scene);
            assertEquals(2, page.lookupAll(".deck-row").size());
            assertTrue(texts(page).contains("A derivada de x² é 2x."), "the Lacuna reads without its braces");
            assertTrue(texts(page).contains("Novo"));
            page.select(basic.id());
            layout(scene);
            assertNotNull(page.getRight(), "the Agenda on the side");
            assertTrue(texts(page).stream().anyMatch(t -> t.startsWith("Reaprendendo")));
            capture(scene, "deck-page-agenda.png");
            page.setHistory(true);
            layout(scene);
            assertEquals(3, page.lookupAll(".deck-answer").size(), "one line per answer, of the flashcard as one");
            capture(scene, "deck-page-history.png");
            Node row = page.lookupAll(".deck-row").iterator().next();
            row.fireEvent(new javafx.scene.input.MouseEvent(javafx.scene.input.MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0,
                    javafx.scene.input.MouseButton.PRIMARY, 2, false, false, false, false, true, false, false,
                    true, false, false, null));
            assertEquals(List.of(basic.id()), edited, "a double click edits");
        });
    }

    @Test
    void anotherDeckShowsNothingOfTheOneBefore() throws Exception {
        run(() -> {
            Deck first = new Deck("track", "Cálculo");
            Flashcard flashcard = new Flashcard();
            flashcard.setFront("Derivada de sen(x)");
            first.flashcards().add(flashcard);
            Deck second = new Deck("track", "Física");
            DeckPageView page = new DeckPageView();
            new Scene(page, 1000, 700);
            page.show(first, first.today(NOW, NOW.atZone(ZoneOffset.UTC).toLocalDate(), 20, 200), NOW, ZoneOffset.UTC);
            page.select(flashcard.id());
            Label fields = new Label("campos do flashcard");
            page.showEditor(fields);
            page.setProposed(List.of(new DeckPageView.Proposed("m1", 0, "basic", "Proposta da IA")));
            assertNotNull(fields.getParent());

            page.show(second, second.today(NOW, NOW.atZone(ZoneOffset.UTC).toLocalDate(), 20, 200), NOW, ZoneOffset.UTC);
            assertEquals(null, fields.getParent(), "the fields of the deck before are still open");
            assertEquals(List.of(), page.proposed(), "the proposals of the deck before are still there");
            assertEquals(null, page.selected());
        });
    }

    private static Scene scene(javafx.scene.Parent view) {
        Fonts.load();
        Scene scene = new Scene(view, 1280, 720);
        scene.getStylesheets().add(DeckPageView.class.getResource(
                "/io/github/luanfrombrazil/kvasir/app/kvasir.css").toExternalForm());
        return scene;
    }

    private static void layout(Scene scene) {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
    }

    private static List<String> texts(Node root) {
        return root.lookupAll(".label").stream().filter(Label.class::isInstance).map(n -> ((Label) n).getText()).toList();
    }

    private static void capture(Scene scene, String name) throws Exception {
        if (!Boolean.getBoolean("capture")) {
            return;
        }
        // Without a window there is no pulse: the scroll pane lays its content out on the second pass.
        layout(scene);
        layout(scene);
        Path folder = Path.of("target", "captures");
        Files.createDirectories(folder);
        javafx.scene.image.WritableImage image = scene.snapshot(null);
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        java.awt.image.BufferedImage output = new java.awt.image.BufferedImage(w, h,
                java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                output.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
        }
        ImageIO.write(output, "png", folder.resolve(name).toFile());
    }

    private static void captureNode(Node node, String name) throws Exception {
        if (!Boolean.getBoolean("capture")) {
            return;
        }
        Scene scene = node.getScene();
        layout(scene);
        write(node.snapshot(null, null), name);
    }

    private static void write(javafx.scene.image.WritableImage image, String name) throws Exception {
        Path folder = Path.of("target", "captures");
        Files.createDirectories(folder);
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        java.awt.image.BufferedImage output = new java.awt.image.BufferedImage(w, h,
                java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                output.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
        }
        ImageIO.write(output, "png", folder.resolve(name).toFile());
    }

    private interface Step {
        void run() throws Exception;
    }

    private static void run(Step step) throws Exception {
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
                step.run();
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }
}
