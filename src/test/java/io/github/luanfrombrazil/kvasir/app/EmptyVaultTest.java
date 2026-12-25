package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The vault may have no track at all: the last one goes like the others, nothing makes one on
 * its own, and every module shows the way to make one. Only runs with:
 * mvn test -Dcapture=true -Dtest=EmptyVaultTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class EmptyVaultTest {

    @TempDir
    Path root;

    @Test
    void theLastTrackGoesAndEveryModuleShowsTheEmptyState() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            new LevelEditor(vault, track).createCard("Limites", null);
            // The folder would go to the system trash; here it is removed first.
            try (var files = Files.walk(root.resolve(track.folder()))) {
                for (Path file : files.sorted(java.util.Comparator.reverseOrder()).toList()) {
                    Files.delete(file);
                }
            }
            run(vault, (view, scene) -> {
                view.showView("graph");
                view.tracks.removeTrack(track);
                assertTrue(vault.tracks().isEmpty(), "the last track went");
                for (String module : List.of("graph", "kanban", "list", "explorer")) {
                    view.showView(module);
                    assertTrue(emptyState(scene), module + " shows the empty state");
                }
                view.showView("graph");
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                write(scene.snapshot(null), Files.createDirectories(Path.of("target", "captures")).resolve("acervo-vazio.png"));
                view.showView("calendar");
                assertFalse(emptyState(scene), "the calendar keeps its days");
                assertFalse(view.calendar.canCreateCard(), "no card can be made on a day");
                view.home.paletteActions();
                view.views.viewItems();
                view.openSettings(SettingsWindow.STATES, null);
                Node button = view.settingsWindow().scene().getRoot().lookup(".settings-empty");
                assertTrue(button instanceof Button, "Estados offers Nova trilha");
                view.settingsWindow().hide();
                // The + of the empty state makes a track, named in the side panel.
                view.showView("graph");
                ((Button) scene.getRoot().lookup(".empty-state-button")).fire();
                Track made = vault.createTrack("Álgebra");
                view.openTrack(made);
                assertFalse(emptyState(scene), "the new track takes the place of the empty state");
            });
        }
        try (Vault vault = Vault.open(root)) {
            assertEquals(List.of("Álgebra"), vault.tracks().stream().map(Track::name).toList());
        }
    }

    @Test
    void anEmptyVaultStaysEmpty() throws Exception {
        try (Vault vault = Vault.open(root)) {
            run(vault, (view, scene) -> {
                for (String module : List.of("graph", "kanban", "list", "explorer")) {
                    view.showView(module);
                    assertTrue(emptyState(scene), module + " shows the empty state");
                }
                view.showView("calendar");
            });
            assertTrue(vault.tracks().isEmpty(), "nothing made a track");
        }
        try (Vault vault = Vault.open(root)) {
            assertTrue(vault.tracks().isEmpty(), "nothing made a track on opening again");
        }
    }

    private interface Body {
        void run(MainView view, Scene scene) throws Exception;
    }

    private static void write(javafx.scene.image.WritableImage image, Path file) throws java.io.IOException {
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        java.awt.image.BufferedImage output = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                output.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
        }
        javax.imageio.ImageIO.write(output, "png", file.toFile());
    }

    private static boolean emptyState(Scene scene) {
        Node found = scene.getRoot().lookup(".empty-state");
        return found != null && found.getScene() != null && found.isVisible();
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
                Scene scene = new Scene(view, 1200, 800);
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
}
