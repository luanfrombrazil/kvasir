package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.track.Track;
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

/** Only runs with: mvn test -Dcapture=true -Dtest=ModuleScreenshotTest. The Cálculo II of the screens, closed and open. */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class ModuleScreenshotTest {

    @TempDir
    Path root;

    @Test
    void theModuleOpensSideBySideWithTheContentOfItsInnerCards() throws Exception {
        Path folder = Path.of("target", "captures");
        Files.createDirectories(folder);
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Engenharia de Computação");
            LevelEditor setup = new LevelEditor(vault, track);
            Card calc1 = setup.createCard("Cálculo I", null);
            Card calc2 = setup.createCard("Cálculo II", null);
            Card calc3 = setup.createCard("Cálculo III", null);
            Card edo = setup.createCard("Equações Diferenciais", null);
            setup.connect(calc1.id(), calc2.id());
            setup.connect(calc2.id(), calc3.id());
            setup.connect(calc2.id(), edo.id());
            setup.addTask(calc2, "Resumo de limites");
            setup.addTask(calc2, "Revisar regra da cadeia");
            setup.change(calc2, io.github.luanfrombrazil.kvasir.property.PropertyKind.TASKS, p -> p.setDone(0, true));
            setup.addDate(calc2, DateProperty.onDay("Prova 1", LocalDate.now().plusDays(5)));
            Card limits = setup.createInnerCard(calc2, "Limites");
            Card derivatives = setup.createInnerCard(calc2, "Derivadas");
            Card list2 = setup.createInnerCard(calc2, "Lista 2");
            Card chain = setup.createInnerCard(calc2, "Regra da cadeia");
            Card exam = setup.createInnerCard(calc2, "Prova 1");
            setup.open(calc2);
            setup.connect(limits.id(), derivatives.id());
            setup.connect(derivatives.id(), list2.id());
            setup.connect(derivatives.id(), chain.id());
            setup.connect(list2.id(), exam.id());
            setup.connect(chain.id(), exam.id());
            setup.addTask(derivatives, "Definição pelo limite");
            setup.addTask(derivatives, "Derivada implícita");
            setup.change(derivatives, io.github.luanfrombrazil.kvasir.property.PropertyKind.TASKS, p -> p.setDone(0, true));
            setup.addProperty(derivatives, new io.github.luanfrombrazil.kvasir.property.TextProperty("Vídeo", "Derivada, intuição"));
            setup.addDate(exam, DateProperty.onDay("Prova", LocalDate.now().plusDays(12)));
            setup.open(null);

            CompletableFuture<Void> done = new CompletableFuture<>();
            Platform.startup(() -> {
                try {
                    MainView view = new MainView(vault);
                    Scene scene = new Scene(view, 1500, 900);
                    scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                    view.showView("graph");
                    view.applyCss();
                    view.layout();
                    var graph = view.graphView();
                    graph.settle();
                    graph.focusCard(calc2.id());
                    while (graph.camera().scale() < 0.9) {
                        graph.camera().zoomAtCursor(700, 450, 1.25);
                    }
                    graph.settle();
                    graph.drawNow();
                    write(scene.snapshot(null), folder.resolve("module-closed.png"));
                    // Two slow clicks: the title is edited in place, and Enter keeps it.
                    view.renameCard(calc1.id(), 400, 300, 200);
                    var field = (javafx.scene.control.TextField) view.lookup(".rename-field");
                    field.setText("Cálculo 1");
                    field.fireEvent(new javafx.event.ActionEvent());
                    if (!"Cálculo 1".equals(calc1.title())) {
                        throw new AssertionError("The title was not renamed in place: " + calc1.title());
                    }
                    graph.showExpanded(calc2.id());
                    graph.drawNow();
                    graph.settle();
                    graph.drawNow();
                    if (!graph.isExpanded(calc2.id())) {
                        throw new AssertionError("The Módulo did not open");
                    }
                    write(scene.snapshot(null), folder.resolve("module-open.png"));
                    // A task of an inner card, ticked from the open Módulo.
                    view.taskToggled(derivatives.id(), 1);
                    if (!derivatives.property(io.github.luanfrombrazil.kvasir.property.TasksProperty.class)
                            .orElseThrow().tasks().get(1).done()) {
                        throw new AssertionError("The inner card's task was not ticked");
                    }
                    // Inside: the topic Derivadas open, with its tasks and its blocks.
                    graph.setExpanded(calc2.id(), false);
                    view.openInnerGraph(calc2.id());
                    graph.settle();
                    graph.showExpanded(derivatives.id());
                    graph.drawNow();
                    graph.settle();
                    graph.drawNow();
                    write(scene.snapshot(null), folder.resolve("inner-expanded.png"));

                    // The eye shows when the mouse comes near its corner, and hides while cards are handled.
                    var eye = view.lookup(".floating-eye");
                    var canvas = graph.canvas();
                    var corner = canvas.localToScene(canvas.getWidth() - 40, canvas.getHeight() - 40);
                    javafx.event.Event.fireEvent(canvas, new javafx.scene.input.MouseEvent(
                            javafx.scene.input.MouseEvent.MOUSE_MOVED, corner.getX(), corner.getY(), corner.getX(), corner.getY(),
                            javafx.scene.input.MouseButton.NONE, 0, false, false, false, false,
                            false, false, false, false, false, false, null));
                    if (eye == null || eye.isMouseTransparent()) {
                        throw new AssertionError("The eye did not show near its corner");
                    }
                    javafx.event.Event.fireEvent(canvas, new javafx.scene.input.MouseEvent(
                            javafx.scene.input.MouseEvent.MOUSE_DRAGGED, 300, 300, 300, 300,
                            javafx.scene.input.MouseButton.PRIMARY, 1, false, false, false, false,
                            true, false, false, false, false, false, null));
                    if (!eye.isMouseTransparent()) {
                        throw new AssertionError("The eye did not hide while dragging");
                    }

                    // A double click on a card opens its editor and its note; on a narrow window the
                    // note gives way, and the explorer and the card editor keep their width.
                    view.editCard(derivatives.id());
                    if (!view.editingNoteWithCard()) {
                        throw new AssertionError("The double click did not open the note with the card");
                    }
                    view.resize(1100, 800);
                    view.applyCss();
                    view.layout();
                    double explorerWidth = view.lookup(".explorer").getBoundsInParent().getWidth();
                    double editorWidth = view.lookup(".card-editor").getBoundsInParent().getWidth();
                    if (explorerWidth < 279 || editorWidth < 300) {
                        throw new AssertionError("Squeezed: explorer " + explorerWidth + ", card editor " + editorWidth);
                    }
                    write(view.snapshot(null, null), folder.resolve("note-narrow.png"));
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(60, TimeUnit.SECONDS);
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
