package io.github.luanfrombrazil.kvasir.deck;

import io.github.luanfrombrazil.kvasir.flashcard.Answer;
import io.github.luanfrombrazil.kvasir.flashcard.FlashcardType;
import io.github.luanfrombrazil.kvasir.ui.Fonts;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The review (R1 to R3, 5.11), without a window. The pictures only with -Dcapture=true. */
class StudyViewTest {

    @TempDir
    Path folder;

    private static final Map<Answer, String> WAITS = new EnumMap<>(Map.of(Answer.AGAIN, "< 1 min",
            Answer.HARD, "6 min", Answer.GOOD, "10 min", Answer.EASY, "4 d"));

    @Test
    void eachTypeAsksItsQuestion() {
        Flashcard basic = new Flashcard();
        basic.setFront("Derivada de sen(x)");
        basic.setBack("cos(x)");
        basic.setInverter(true);
        var inverted = StudyPrompts.prompt("Cálculo", basic, "back", "1 de 4 hoje", WAITS, p -> null);
        assertEquals("cos(x)", inverted.question().getFirst().text());
        assertEquals("Derivada de sen(x)", inverted.answer().getFirst().text());

        Flashcard cloze = new Flashcard();
        cloze.setType(FlashcardType.CLOZE);
        cloze.setFront("A derivada de {x²} é {2x}.");
        var second = StudyPrompts.prompt("Cálculo", cloze, cloze.keys().get(1), "", WAITS, p -> null);
        assertEquals("Lacuna 2 de 2", second.detail());
        assertTrue(second.question().stream().anyMatch(p -> p.marked() && p.text().equals("[...]")));

        Flashcard typed = new Flashcard();
        typed.setType(FlashcardType.TYPE_ANSWER);
        typed.setFront("Capital da Austrália");
        typed.setBack("Canberra");
        assertEquals("Canberra", StudyPrompts.prompt("Geo", typed, "front", "", WAITS, p -> null).expected());

        Flashcard choice = new Flashcard();
        choice.setType(FlashcardType.CHOICE);
        choice.setFront("Qual é primo?");
        choice.choices().addAll(List.of(new Flashcard.Choice("4", false), new Flashcard.Choice("7", true)));
        var asked = StudyPrompts.prompt("Mat", choice, "front", "", WAITS, p -> null);
        assertEquals(List.of("4", "7"), asked.choices());
        assertEquals(1, asked.correct());

        Flashcard occlusion = new Flashcard();
        occlusion.setType(FlashcardType.OCCLUSION);
        occlusion.setImage("Flashcards/a.png");
        occlusion.regions().add(new Flashcard.Region(0.1, 0.1, 0.2, 0.2, Flashcard.Cover.HATCH));
        occlusion.regions().add(new Flashcard.Region(0.5, 0.5, 0.2, 0.2, Flashcard.Cover.GRID));
        var region = StudyPrompts.prompt("Anatomia", occlusion, occlusion.keys().get(1), "", WAITS,
                p -> "file:/" + p);
        assertNotNull(region.picture());
        assertEquals(1, region.picture().asked());
        assertEquals("hatch", region.picture().areas().getFirst().cover());
        assertNull(StudyPrompts.prompt("Anatomia", occlusion, occlusion.keys().getFirst(), "", WAITS, p -> null).picture(),
                "a picture that is gone is not shown");
    }

    @Test
    void theAnswerOfAGapShowsTheVersoAfterTheText() {
        Flashcard cloze = new Flashcard();
        cloze.setType(FlashcardType.CLOZE);
        cloze.setFront("A derivada de {x²} é 2x.");
        cloze.setBack("Pela regra da potência.");
        var prompt = StudyPrompts.prompt("Cálculo", cloze, cloze.keys().getFirst(), "", WAITS, p -> null);
        String answer = prompt.answer().stream().map(StudyView.Piece::text).reduce("", String::concat);
        assertEquals("A derivada de x² é 2x.\n\nPela regra da potência.", answer);
        assertFalse(prompt.question().stream().anyMatch(p -> p.text().contains("regra")), "the Verso is the answer's");
    }

    @Test
    void theReviewShowsTheQuestionTheAnswerAndTheEnd() throws Exception {
        Path picture = folder.resolve("picture.png");
        java.awt.image.BufferedImage drawn = new java.awt.image.BufferedImage(600, 300,
                java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = drawn.createGraphics();
        g.setColor(new java.awt.Color(0x3a5a8c));
        g.fillRect(0, 0, 600, 300);
        g.setColor(java.awt.Color.WHITE);
        g.fillOval(200, 60, 200, 180);
        g.dispose();
        ImageIO.write(drawn, "png", picture.toFile());
        run(() -> {
            List<Answer> answers = new ArrayList<>();
            List<String> done = new ArrayList<>();
            StudyView view = new StudyView();
            view.setActions(new StudyView.Actions() {
                @Override
                public void answer(Answer answer) {
                    answers.add(answer);
                }

                @Override
                public void bury() {
                }

                @Override
                public void edit() {
                }

                @Override
                public void end() {
                }

                @Override
                public void studyNext() {
                    done.add("next");
                }
            });
            Scene scene = scene(view);
            Flashcard basic = new Flashcard();
            basic.setFront("Derivada de sen(x)");
            basic.setBack("cos(x)");
            view.show(StudyPrompts.prompt("Cálculo · fórmulas", basic, "front", "5 de 23 hoje", WAITS, p -> null));
            layout(scene);
            assertTrue(texts(view).contains("Cálculo · fórmulas"));
            capture(scene, "study-question.png");
            view.reveal();
            layout(scene);
            assertTrue(texts(view).stream().anyMatch(t -> t.contains("10 min")), "the interval of Bom");
            capture(scene, "study-answer.png");

            Flashcard choice = new Flashcard();
            choice.setType(FlashcardType.CHOICE);
            choice.setFront("Qual é primo?");
            choice.choices().addAll(List.of(new Flashcard.Choice("4", false), new Flashcard.Choice("7", true),
                    new Flashcard.Choice("9", false)));
            view.show(StudyPrompts.prompt("Mat", choice, "front", "1 de 1 hoje", WAITS, p -> null));
            layout(scene);
            assertEquals(3, view.lookupAll(".study-choice").size());
            view.choose(0);
            layout(scene);
            assertEquals(1, view.lookupAll(".study-choice-wrong").size(), "the one picked, wrong");
            assertEquals(1, view.lookupAll(".study-choice-right").size(), "and the right one");
            capture(scene, "study-choice.png");

            Flashcard occlusion = new Flashcard();
            occlusion.setType(FlashcardType.OCCLUSION);
            occlusion.setFront("O que está coberto?");
            occlusion.setImage("picture.png");
            occlusion.regions().add(new Flashcard.Region(0.05, 0.1, 0.25, 0.3, Flashcard.Cover.OUTLINE));
            occlusion.regions().add(new Flashcard.Region(0.35, 0.25, 0.3, 0.5, Flashcard.Cover.HATCH));
            occlusion.regions().add(new Flashcard.Region(0.7, 0.1, 0.25, 0.3, Flashcard.Cover.GRID));
            occlusion.regions().add(new Flashcard.Region(0.7, 0.6, 0.25, 0.3, Flashcard.Cover.BLUR));
            view.show(StudyPrompts.prompt("Anatomia", occlusion, occlusion.keys().get(1), "2 de 4 hoje", WAITS,
                    p -> folder.resolve(p).toUri().toString()));
            layout(scene);
            assertEquals(1, view.lookupAll(".study-area-hatch").size());
            capture(scene, "study-occlusion.png");

            view.showEnd(new StudyView.End("Cálculo · fórmulas", 23, 12, 87,
                    "Próxima revisão amanhã · 8 cartas", "Física", 5));
            layout(scene);
            assertTrue(texts(view).contains("Cálculo · fórmulas em dia"));
            assertTrue(view.lookupAll(".button").stream()
                    .anyMatch(n -> n instanceof javafx.scene.control.Button b && b.getText().equals("Estudar Física · 5")));
            capture(scene, "study-end.png");
            view.lookupAll(".primary-button").stream().map(javafx.scene.control.Button.class::cast)
                    .forEach(javafx.scene.control.Button::fire);
            assertEquals(List.of("next"), done);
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
