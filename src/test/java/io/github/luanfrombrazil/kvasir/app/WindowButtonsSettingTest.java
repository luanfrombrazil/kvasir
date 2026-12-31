package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Aparência › Botões da janela: on by default; off hides minimize, maximize and close, also after reopening. */
class WindowButtonsSettingTest {

    @TempDir
    Path root;

    @Test
    void theWindowButtonsHideWhenTurnedOffAndStayHidden() throws Exception {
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
                    MainView first = shown(vault);
                    assertTrue(first.windowButtonsShown);
                    assertEquals(3, visibleButtons(first), "on by default");
                    first.windowButtonsShown = false;
                    first.showWindowButtons();
                    first.saveSettings();
                    layout(first);
                    assertEquals(0, visibleButtons(first), "hidden");
                    first.close();

                    MainView reopened = shown(vault);
                    assertFalse(reopened.windowButtonsShown);
                    assertEquals(0, visibleButtons(reopened), "still hidden after reopening");
                    reopened.close();
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(30, TimeUnit.SECONDS);
        }
    }

    private static MainView shown(Vault vault) throws IOException {
        MainView view = new MainView(vault);
        Scene scene = new Scene(view, 1200, 800);
        scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
        layout(view);
        return view;
    }

    private static void layout(MainView view) {
        view.applyCss();
        view.layout();
    }

    /** The window buttons the top bar draws: visible and laid out, all their parents too. */
    private static long visibleButtons(MainView view) {
        return view.lookupAll(".window-button").stream().filter(WindowButtonsSettingTest::drawn).count();
    }

    private static boolean drawn(Node node) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (!n.isVisible() || !n.isManaged()) {
                return false;
            }
        }
        return true;
    }
}
