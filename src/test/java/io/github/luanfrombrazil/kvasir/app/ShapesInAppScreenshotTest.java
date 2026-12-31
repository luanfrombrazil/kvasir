package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.card.NoteColor;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.property.PropertyKind;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Fonts;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

/** The shapes in the real app, from the vault to the graph. Only runs with: mvn test -Dcapture=true -Dtest=ShapesInAppScreenshotTest */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class ShapesInAppScreenshotTest {

    @TempDir
    Path root;

    @Test
    void typesWithShapesAreDrawnWithThem() throws Exception {
        Path folder = Path.of("target", "captures");
        Files.createDirectories(folder);
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Engenharia de Computação");
            LevelEditor setup = new LevelEditor(vault, track);
            CardShape course = CardShape.CONTAINER;
            CardShape activity = CardShape.TASK;
            CardShape note = CardShape.NOTE;

            Card calculus = setup.createCard("Cálculo II", null);
            setup.setShape(calculus, course);
            Card limits = setup.createInnerCard(calculus, "Limites");
            Card derivatives = setup.createInnerCard(calculus, "Derivadas");
            Card integrals = setup.createInnerCard(calculus, "Integrais");
            derivatives.dependencies().add(limits.id());
            integrals.dependencies().add(derivatives.id());
            vault.saveCards(track, java.util.List.of(derivatives, integrals));
            String done = track.firstOption(StateOption.Category.DONE).orElseThrow().id();
            setup.setState(limits, done);
            setup.setState(calculus, track.firstOption(StateOption.Category.IN_PROGRESS).orElseThrow().id());

            Card list = setup.createCard("Lista 3", null);
            setup.setShape(list, activity);
            setup.addTask(list, "Questões 1 a 5");
            setup.addTask(list, "Passar a limpo");
            setup.change(list, PropertyKind.TASKS, p -> p.setDone(0, true));
            setup.addDate(list, DateProperty.onDay("Entrega", LocalDate.now().plusDays(4)));
            setup.connect(calculus.id(), list.id());

            Card idea = setup.createCard("Ideia para o TCC", null);
            setup.setShape(idea, note);
            setup.setNoteColor(idea, NoteColor.YELLOW);
            Card doubt = setup.createCard("Dúvida da aula", null);
            setup.setShape(doubt, note);
            setup.setNoteColor(doubt, NoteColor.LILAC);
            setup.connect(list.id(), doubt.id());

            CompletableFuture<Void> finished = new CompletableFuture<>();
            Runnable run = () -> {
                try {
                    Fonts.load();
                    MainView view = new MainView(vault);
                    Scene scene = new Scene(view, 1500, 900);
                    scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                    view.applyCss();
                    view.layout();
                    assertInstanceOf(Look.Container.class, view.graphView().card(calculus.id()).look());
                    assertInstanceOf(Look.Task.class, view.graphView().card(list.id()).look());
                    assertInstanceOf(Look.Note.class, view.graphView().card(idea.id()).look());
                    view.openCard(idea.id());
                    view.applyCss();
                    view.layout();
                    view.graphView().settle();
                    view.graphView().camera().zoomAtCursor(600, 450, 1 / view.graphView().camera().scale());
                    view.graphView().focusCard(list.id());
                    view.graphView().settle();
                    view.graphView().drawNow();
                    write(scene.snapshot(null), folder.resolve("shapes-in-app.png"));
                    finished.complete(null);
                } catch (Throwable e) {
                    finished.completeExceptionally(e);
                }
            };
            try {
                Platform.startup(run);
            } catch (IllegalStateException alreadyStarted) {
                Platform.runLater(run);
            }
            finished.get(60, TimeUnit.SECONDS);
        }
    }

    private static void write(WritableImage image, Path file) throws java.io.IOException {
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        BufferedImage output = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        PixelReader reader = image.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                output.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        ImageIO.write(output, "png", file.toFile());
    }
}
