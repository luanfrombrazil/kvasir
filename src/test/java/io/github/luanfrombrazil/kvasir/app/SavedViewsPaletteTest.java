package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * The saved views have no menu on the bar, only the filter; they are saved, opened and deleted
 * from the palette (D-112), and a view saved before still opens from there.
 * Only runs with: mvn test -Dcapture=true -Dtest=SavedViewsPaletteTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class SavedViewsPaletteTest {

    @TempDir
    Path root;

    @Test
    void theViewsLiveInThePalette() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            new LevelEditor(vault, track).createCard("Primeiro", null);
            // A view saved before, as an older version of the app left it.
            SavedViews.of(track, "list", "Lista").saveAs("Antiga");
            SavedViews.of(track, "list", "Lista").select(SavedViews.of(track, "list", "Lista").all().getFirst().id());
            vault.saveTrack(track);
            CompletableFuture<Void> done = new CompletableFuture<>();
            try {
                Platform.startup(() -> {
                });
            } catch (IllegalStateException alreadyStarted) {
                // started by another test
            }
            Platform.setImplicitExit(false);
            Platform.runLater(() -> {
                try {
                    MainView view = new MainView(vault);
                    Scene scene = new Scene(view, 1200, 800);
                    scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                    javafx.stage.Stage stage = new javafx.stage.Stage();
                    stage.setScene(scene);
                    stage.show();
                    view.showView("list");
                    view.applyCss();
                    view.layout();
                    check(view.lookup(".views-button") == null, "the views menu is still on the bar");
                    check(texts(view).contains("Salvar visualização"), "no Salvar visualização: " + texts(view));
                    check(texts(view).contains("Abrir visualização › Antiga"), "the old view is not offered: " + texts(view));
                    check(!texts(view).contains("Abrir visualização › Lista"), "the view shown is offered to open");
                    fire(view, "Abrir visualização › Antiga");
                    check(SavedViews.of(track, "list", "Lista").current().name().equals("Antiga"), "Antiga did not open");
                    fire(view, "Salvar visualização");
                    TextField name = (TextField) view.lookup(".inline-name");
                    check(name != null, "no field for the name");
                    name.setText("Nova");
                    name.fireEvent(new javafx.event.ActionEvent());
                    check(SavedViews.of(track, "list", "Lista").all().size() == 3, "Nova was not saved");
                    fire(view, "Excluir visualização › Antiga");
                    check(SavedViews.of(track, "list", "Lista").all().stream().noneMatch(v -> v.name().equals("Antiga")),
                            "Antiga was not deleted");
                    fire(view, "Excluir visualização › Nova");
                    // With only one left, there is nothing to open or delete.
                    check(texts(view).stream().noneMatch(t -> t.startsWith("Excluir visualização")), "the last one can be deleted");
                    // The filter has no Salvar como visualização either.
                    view.views.toggleFilter();
                    check(view.views.filterPanel() != null && view.views.filterPanel().lookupAll(".button").stream()
                            .noneMatch(b -> b instanceof javafx.scene.control.Button button
                                    && "Salvar como visualização".equals(button.getText())), "the filter still saves views");
                    view.views.toggleFilter();
                    stage.close();
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(60, TimeUnit.SECONDS);
        }
    }

    private static List<String> texts(MainView view) {
        List<MenuItem> items = new ArrayList<>();
        ContextMenus.flatten(view.views.viewItems(), "", items);
        return items.stream().map(MenuItem::getText).toList();
    }

    private static void fire(MainView view, String text) {
        List<MenuItem> items = new ArrayList<>();
        ContextMenus.flatten(view.views.viewItems(), "", items);
        items.stream().filter(i -> i.getText().equals(text)).findFirst()
                .orElseThrow(() -> new AssertionError("no " + text)).fire();
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }
}
