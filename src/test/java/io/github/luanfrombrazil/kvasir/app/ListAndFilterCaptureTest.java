package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.filter.Filter;
import io.github.luanfrombrazil.kvasir.list.ListRow;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.property.PropertyKind;
import io.github.luanfrombrazil.kvasir.track.Selection;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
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
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * The Lista with its columns and its order, a filter with rules that holds in the list, the board
 * and the graph (faded there), and the saved views kept in the track's file. Only runs with:
 * mvn test -Dcapture=true -Dtest=ListAndFilterCaptureTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class ListAndFilterCaptureTest {

    @TempDir
    Path root;

    @Test
    void theListTheFilterAndTheViews() throws Exception {
        Path folder = Path.of("target", "screenshots");
        Files.createDirectories(folder);
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Engenharia");
            LevelEditor setup = new LevelEditor(vault, track);
            String course = "task";
            String lab = "note";
            Selection term = setup.createSelection("Semestre", List.of("2026/2", "2027/1"));
            String done = track.firstOption(StateOption.Category.DONE).orElseThrow().id();
            String doing = track.firstOption(StateOption.Category.IN_PROGRESS).orElseThrow().id();
            Card calculus = setup.createCard("Cálculo II", null, LevelEditor.NEW_SHAPE + course);
            Card physics = setup.createCard("Física I", null, LevelEditor.NEW_SHAPE + course);
            Card circuits = setup.createCard("Circuitos", null, LevelEditor.NEW_SHAPE + lab);
            Card algebra = setup.createCard("Álgebra Linear", null, LevelEditor.NEW_SHAPE + course);
            setup.setState(calculus, doing);
            setup.setState(algebra, done);
            setup.setSelection(calculus, term.id(), term.options().get(0).id());
            setup.setSelection(physics, term.id(), term.options().get(1).id());
            setup.addTask(calculus, "Lista 1");
            setup.addTask(calculus, "Lista 2");
            setup.change(calculus, PropertyKind.TASKS, p -> p.setDone(0, true));
            setup.addDate(physics, DateProperty.onDay("Prova 1", LocalDate.now().plusDays(4)));
            setup.addDate(calculus, DateProperty.onDay("Entrega", LocalDate.now().plusDays(20)));

            CompletableFuture<Void> finished = new CompletableFuture<>();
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
                    Scene scene = new Scene(view, 1400, 820);
                    scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                    javafx.stage.Stage stage = new javafx.stage.Stage();
                    stage.setScene(scene);
                    stage.show();
                    view.showView("list");
                    view.applyCss();
                    view.layout();
                    check(titles(view).size() == 4, "The list does not show the four cards: " + titles(view));
                    check(view.views.listView().shownColumns().equals(ListBridge.DEFAULT_COLUMNS),
                            "Not the default columns: " + view.views.listView().shownColumns());
                    // A click on Título sorts, as the heading does; it is kept in the view.
                    view.views.changeView("list", v -> v.withOption("sort", "title").withOption("descending", false));
                    check(titles(view).equals(List.of("Álgebra Linear", "Cálculo II", "Circuitos", "Física I")),
                            "Not sorted by title: " + titles(view));
                    view.views.changeView("list", v -> v.withOption("columns",
                            List.of("state", "type", "selection:" + term.id(), "next-date", "progress", "tasks")));
                    // Estado não é Concluído E Tipo é Disciplina.
                    Filter.Group courses = new Filter.Group(Filter.Join.ALL, false, List.of(
                            new Filter.Rule(FilterBridge.STATE, Filter.Operator.IS_NOT, List.of(done)),
                            new Filter.Rule(FilterBridge.TYPE, Filter.Operator.IS, List.of(course))));
                    // The current view is saved as a new one first, so the first keeps no filter.
                    view.views.nameView("list", null);
                    TextField name = (TextField) view.lookup(".inline-name");
                    name.setText("Disciplinas em curso");
                    name.fireEvent(new javafx.event.ActionEvent());
                    view.views.changeView("list", v -> v.withFilter(courses));
                    check(titles(view).equals(List.of("Cálculo II", "Física I")), "The filter did not hold: " + titles(view));
                    view.applyCss();
                    view.layout();
                    write(scene.snapshot(null), folder.resolve("list.png"));
                    view.views.toggleFilter();
                    var panel = view.views.filterPanel();
                    check(panel != null && panel.filter().equals(courses), "The filter panel does not show the rules");
                    panel.applyCss();
                    panel.layout();
                    write(panel.getScene().snapshot(null), folder.resolve("filter-panel.png"));
                    view.views.toggleFilter();

                    // The same rules on the board and on the graph, each in its own view.
                    view.showView("kanban");
                    view.views.changeView("kanban", v -> v.withFilter(courses));
                    long onBoard = view.kanbanView().columns().stream().mapToLong(c -> c.cards().size()).sum();
                    check(onBoard == 2, "The board shows " + onBoard + " cards");
                    view.showView("graph");
                    view.views.changeView("graph", v -> v.withFilter(courses));
                    check(view.graphView().faded().equals(java.util.Set.of(circuits.id(), algebra.id())),
                            "The graph does not fade the cards left out: " + view.graphView().faded());
                    view.applyCss();
                    view.layout();
                    view.graphView().settle();
                    view.graphView().focusCard(calculus.id());
                    view.graphView().settle();
                    view.graphView().drawNow();
                    write(scene.snapshot(null), folder.resolve("graph-filtered.png"));
                    stage.close();
                    finished.complete(null);
                } catch (Throwable e) {
                    finished.completeExceptionally(e);
                }
            });
            finished.get(60, TimeUnit.SECONDS);
        }
        // The views, their filters and the list's columns are in the track's file.
        try (Vault reopened = Vault.open(root)) {
            Track track = reopened.tracks().getFirst();
            SavedViews list = SavedViews.of(track, "list", "Lista");
            check(list.all().size() == 2, "Not two views of the list: " + list.all());
            check(list.current().name().equals("Disciplinas em curso"), "Not the view shown: " + list.current());
            check(Filter.ruleCount(list.current().filter()) == 2, "The filter was not kept");
            check(Filter.isEmpty(list.all().getFirst().filter()), "The first view took the filter too");
            check(list.current().options().get("columns") instanceof List<?> c && c.size() == 6, "The columns were not kept");
            check(Filter.ruleCount(SavedViews.of(track, "graph", "Grafo").current().filter()) == 2, "The graph's filter was not kept");
        }
    }

    private static List<String> titles(MainView view) {
        return view.views.listView().shownRows().stream().map(ListRow::title).toList();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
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
