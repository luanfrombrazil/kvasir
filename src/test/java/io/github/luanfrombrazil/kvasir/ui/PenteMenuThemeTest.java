package io.github.luanfrombrazil.kvasir.ui;

import io.github.luanfrombrazil.kvasir.Reports;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

@EnabledIfSystemProperty(named = "capture", matches = "true")
class PenteMenuThemeTest {
    @Test
    void everyMenuTakesTheTheme() throws Exception {
        try { Platform.startup(() -> {}); } catch (IllegalStateException e) { }
        Platform.setImplicitExit(false);
        List<String> out = Collections.synchronizedList(new ArrayList<>());
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            Stage stage = new Stage();
            StackPane pane = new StackPane();
            Scene scene = new Scene(pane, 400, 300);
            scene.getStylesheets().add(getClass().getResource("/io/github/luanfrombrazil/kvasir/app/kvasir.css").toExternalForm());
            stage.setScene(scene);
            Themes.install();
            Themes.use(Themes.Theme.DARK, false);
            stage.show();
            ContextMenu warm = Menus.menu(List.of(new MenuItem("x"), Menus.sub("Sub", List.of(new MenuItem("y")))));
            warm.show(pane, stage.getX() + 50, stage.getY() + 50);
            warm.hide();
            Themes.use(Themes.Theme.LIGHT, false);
            List<ContextMenu> menus = new ArrayList<>();
            Runnable[] next = new Runnable[1];
            int[] n = {0};
            next[0] = () -> {
                if (!menus.isEmpty()) {
                    ContextMenu m = menus.getLast();
                    m.getScene().getRoot().applyCss();
                    Region content = m.getScene().getRoot().lookupAll(".context-menu").stream().filter(x -> x instanceof Region r && r.getBackground() != null).map(x -> (Region) x).findFirst().orElse(null);
                    out.add("menu " + n[0] + " classes " + m.getScene().getRoot().getStyleClass() + " fundo "
                            + (content == null || content.getBackground() == null ? null : content.getBackground().getFills().getFirst().getFill()));
                    m.hide();
                }
                if (n[0]++ == 4) { stage.close(); done.complete(null); return; }
                ContextMenu menu = Menus.menu(List.of(new MenuItem("Um"), Menus.sub("Novo", List.of(new MenuItem("Dois")))));
                menus.add(menu);
                menu.show(pane, stage.getX() + 50, stage.getY() + 50);
                javafx.animation.PauseTransition p = new javafx.animation.PauseTransition(javafx.util.Duration.millis(400));
                p.setOnFinished(e -> next[0].run());
                p.play();
            };
            javafx.animation.PauseTransition first = new javafx.animation.PauseTransition(javafx.util.Duration.millis(500));
            first.setOnFinished(e -> next[0].run());
            first.play();
        });
        done.get(30, TimeUnit.SECONDS);
        Reports.write("pente-menu-tema.txt", out);
        // Each menu shown after the theme changed has the same background, the one of the theme now.
        List<String> backgrounds = out.stream().map(line -> line.substring(line.indexOf(" fundo ") + 7)).distinct().toList();
        if (backgrounds.size() != 1 || backgrounds.getFirst().equals("null")) {
            throw new AssertionError("menus with other backgrounds: " + out);
        }
    }
}
