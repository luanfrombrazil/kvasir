package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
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
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * The Explorador is a view in the center with the vault's files in detail, and the side panel
 * opens and closes only by its own button, kept between sessions (D-113).
 * Only runs with: mvn test -Dcapture=true -Dtest=ExplorerViewCaptureTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class ExplorerViewCaptureTest {

    @TempDir
    Path root;

    @Test
    void theExplorerIsAViewAndThePanelHasItsOwnButton() throws Exception {
        Path folder = Path.of("target", "captures");
        Files.createDirectories(folder);
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor editor = new LevelEditor(vault, track);
            Card module = editor.createCard("Derivadas", null);
            editor.createCard("Integrais", null);
            editor.open(module);
            editor.createCard("Regra da cadeia", null);
            editor.open(null);
            Path picture = vault.root().resolve(track.folder()).resolve("grafico.png");
            Files.write(picture, new byte[2048]);
            Files.writeString(vault.root().resolve(track.folder()).resolve("nota.aux"), "x");
            run(vault, (view, scene) -> {
                boolean open = !view.explorerPane.sideCollapsed();
                // The module of the bar shows the view; the side panel stays as it was.
                view.moduleBar().modules().stream().filter(m -> m.id().equals("explorer")).findFirst()
                        .ifPresent(m -> view.moduleBar().withButton("explorer", b -> ((javafx.scene.control.Button) b).fire()));
                check("explorer".equals(view.centerShows()), "the Explorador is not in the center: " + view.centerShows());
                check(view.explorerPane.sideCollapsed() == !open, "the Explorador changed the side panel");
                List<String> names = view.explorerView().rowNames();
                check(names.containsAll(List.of("Cálculo", "Derivadas", "Regra da cadeia", "Integrais", "Biblioteca", "grafico.png")),
                        "rows " + names + " files " + listing(vault.root()));
                check(!names.contains("nota.aux"), "LaTeX's leftovers show: " + names);
                check(names.indexOf("Regra da cadeia") == names.indexOf("Derivadas") + 1, "the inner graph is not inside its card: " + names);
                view.applyCss();
                view.layout();
                write(scene.snapshot(null), folder.resolve("explorador.png"));
                view.explorerView().toggle(module.id());
                check(!view.explorerView().rowNames().contains("Regra da cadeia"), "the card did not close");
                // The panel: its own button only, on the bar while closed.
                view.explorerPane.setExplorerCollapsed(false);
                check(!view.moduleBar().panelButtonShown(), "the bar shows the panel's button with the panel open");
                view.explorerPane.setExplorerCollapsed(true);
                check(view.moduleBar().panelButtonShown(), "no panel button on the bar with the panel closed");
                view.showView("graph");
                check(view.explorerPane.sideCollapsed(), "another module opened the panel");
                view.applyCss();
                view.layout();
                write(scene.snapshot(null), folder.resolve("painel-recolhido.png"));
            });
            // Kept between sessions.
            run(vault, (view, scene) -> {
                check(view.explorerPane.sideCollapsed() && view.moduleBar().panelButtonShown(), "the closed panel was not kept");
                view.moduleBar().clickPanelButton();
                check(!view.explorerPane.sideCollapsed() && !view.moduleBar().panelButtonShown(), "the bar's button did not open the panel");
            });
            run(vault, (view, scene) -> check(!view.explorerPane.sideCollapsed(), "the open panel was not kept"));
        }
    }

    private interface Body {
        void run(MainView view, Scene scene) throws Exception;
    }

    private static void run(Vault vault, Body body) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        Platform.runLater(() -> {
            javafx.stage.Stage stage = new javafx.stage.Stage();
            try {
                MainView view = new MainView(vault);
                Scene scene = new Scene(view, 1300, 800);
                scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                stage.setScene(scene);
                stage.show();
                body.run(view, scene);
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            } finally {
                stage.close();
            }
        });
        done.get(60, TimeUnit.SECONDS);
    }

    private static String listing(Path root) {
        try (var walk = Files.walk(root)) {
            return walk.map(p -> root.relativize(p).toString()).toList().toString();
        } catch (IOException e) {
            return e.toString();
        }
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    private static void write(WritableImage image, Path file) throws IOException {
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
