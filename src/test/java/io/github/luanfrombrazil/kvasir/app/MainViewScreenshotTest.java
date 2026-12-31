package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.graph.view.GraphRenderer.Control;
import io.github.luanfrombrazil.kvasir.graph.view.GraphRenderer.Control.Kind;
import io.github.luanfrombrazil.kvasir.graph.view.GraphView;
import io.github.luanfrombrazil.kvasir.property.PropertyKind;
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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Only runs with: mvn test -Dcapture=true -Dtest=MainViewScreenshotTest */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class MainViewScreenshotTest {

    @TempDir
    Path root;

    @Test
    void mainScreenShowsAVaultAndAcceptsAConnection() throws Exception {
        Path folder = Path.of("target", "captures");
        Files.createDirectories(folder);
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Engenharia de Computação");
            LevelEditor setup = new LevelEditor(vault, track);
            Card first = setup.createCard("Cálculo I", null);
            Card second = setup.createCard("Cálculo II", null);
            Card third = setup.createCard("Estatística", null);
            setup.connect(first.id(), second.id());
            setup.createCard("Card solto", new double[]{500, 400});
            // Estatística is a Módulo: one card inside makes it thick in the graph and in the kanban.
            setup.createInnerCard(third, "Probabilidade");
            setup.addTask(first, "Lista 1");
            setup.addTask(first, "Lista 2");
            setup.addTask(first, "Revisão para a prova");
            setup.change(first, PropertyKind.TASKS, p -> p.setDone(0, true));
            setup.addProperty(first, new io.github.luanfrombrazil.kvasir.property.TextProperty("Professor", "Ana Souza"));
            setup.put(first, PropertyKind.PROGRESS, true ? new io.github.luanfrombrazil.kvasir.property.ProgressProperty() : null);
            java.time.LocalDate today = java.time.LocalDate.now();
            var exam = io.github.luanfrombrazil.kvasir.property.DateProperty.onDay("Prova", today.plusDays(3));
            setup.addDate(second, exam);
            setup.addDate(first, io.github.luanfrombrazil.kvasir.property.DateProperty
                    .at("Aula", today, java.time.LocalTime.of(10, 0)).withRecurrence("FREQ=WEEKLY"));
            Track languages = vault.createTrack("Idiomas");
            LevelEditor other = new LevelEditor(vault, languages);
            Card french = other.createCard("Francês", null);
            other.addDate(french, io.github.luanfrombrazil.kvasir.property.DateProperty
                    .at("Conversação", today.plusDays(1), java.time.LocalTime.of(19, 0)));
            Files.writeString(vault.notePath(first), io.github.luanfrombrazil.kvasir.note.NoteDocument.compose(
                    track.preamble(), first.title(), "\\begin{document}\n\\section{Limites}\n\\section{Derivadas}\n\\end{document}"));

            CompletableFuture<Void> done = new CompletableFuture<>();
            Platform.startup(() -> {
                try {
                    MainView view = new MainView(vault);
                    Scene scene = new Scene(view, 1500, 900);
                    scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                    // The app opens on the start page, in a tab of its own (D-84).
                    view.applyCss();
                    view.layout();
                    if (!"home".equals(view.centerShows())) {
                        throw new AssertionError("The app did not open on the start page");
                    }
                    write(scene.snapshot(null), folder.resolve("home.png"));
                    view.showView("graph");
                    view.connect(second.id(), third.id());
                    view.connect(first.id(), third.id());
                    assertEquals(2, third.dependencies().size());
                    view.applyCss();
                    view.layout();
                    view.graphView().camera().zoomAtCursor(700, 300, 1.6);
                    view.graphView().focusCard(first.id());
                    view.graphView().settle();
                    view.graphView().drawNow();
                    write(scene.snapshot(null), folder.resolve("main-view.png"));

                    view.setViewHidden("calendar", true);
                    if (view.visibleViews().contains("calendar")) {
                        throw new AssertionError("The menu did not hide the calendar module");
                    }
                    view.setViewHidden("calendar", false);
                    int cardsBefore = track.cards().size();
                    // Novo › Card makes the card at once, named "Novo card" until a name is typed.
                    view.createCardAt(0, 0, 300, 300);
                    if (track.cards().size() != cardsBefore + 1 || !"Novo card".equals(track.cards().getLast().title())) {
                        throw new AssertionError("Novo › Card did not make the card at once");
                    }

                    // Up close: the arrow expands the card, and a checkbox only visible expanded ticks a task.
                    var graph = view.graphView();
                    while (graph.camera().scale() < 1.3) {
                        graph.camera().zoomAtCursor(700, 450, 1.25);
                        graph.settle();
                    }
                    graph.focusCard(first.id());
                    graph.settle();
                    graph.drawNow();
                    click(graph, control(graph, first.id(), Kind.EXPAND, -1));
                    graph.drawNow();
                    if (!graph.isExpanded(first.id())) {
                        throw new AssertionError("The arrow did not expand the card");
                    }
                    write(scene.snapshot(null), folder.resolve("expanded-card.png"));
                    // Open, a second slow click on the title renames the card, as when it is closed.
                    click(graph, control(graph, first.id(), Kind.TITLE, -1));
                    click(graph, control(graph, first.id(), Kind.TITLE, -1));
                    if (!graph.renameWaiting()) {
                        throw new AssertionError("A second click on the title of the open card did not start renaming");
                    }
                    graph.drawNow();
                    click(graph, control(graph, first.id(), Kind.TASK, 2));
                    graph.drawNow();
                    if (!graph.card(first.id()).tasks().get(2).done()) {
                        throw new AssertionError("The checkbox did not tick the task");
                    }
                    write(scene.snapshot(null), folder.resolve("expanded-card-ticked.png"));
                    click(graph, control(graph, first.id(), Kind.EXPAND, -1));
                    if (graph.isExpanded(first.id())) {
                        throw new AssertionError("The arrow did not collapse the card");
                    }
                    graph.setExpanded(first.id(), true);
                    graph.camera().zoomAtCursor(700, 450, 0.7 / graph.camera().scale());
                    graph.settle();
                    graph.drawNow();
                    if (!graph.isExpanded(first.id())) {
                        throw new AssertionError("Zooming out to the medium level closed the open card");
                    }
                    write(scene.snapshot(null), folder.resolve("expanded-card-medium.png"));
                    graph.camera().zoomAtCursor(700, 450, 0.08 / graph.camera().scale());
                    graph.settle();
                    graph.drawNow();
                    if (graph.isExpanded(first.id())) {
                        throw new AssertionError("The dots did not close the open card");
                    }

                    // The board: the same cards, one column per state; a move changes the state.
                    view.showKanban(true);
                    view.applyCss();
                    view.layout();
                    write(scene.snapshot(null), folder.resolve("kanban.png"));
                    view.moveCard(third.id(), "done");
                    view.applyCss();
                    view.layout();
                    var doneColumn = view.kanbanView().columns().stream()
                            .filter(c -> "done".equals(c.id())).findFirst().orElseThrow();
                    if (doneColumn.cards().stream().noneMatch(c -> c.id().equals(third.id()))) {
                        throw new AssertionError("Moving the card did not put it in the Concluído column");
                    }
                    // Without a window there is no pulse, and the scroll pane would show its old cached picture.
                    write(view.kanbanView().getContent().snapshot(null, null), folder.resolve("kanban-moved.png"));

                    // The calendar: the dates of both tracks; a drag moves the exam one day later.
                    view.showCalendar();
                    view.applyCss();
                    view.layout();
                    write(scene.snapshot(null), folder.resolve("calendar-month.png"));
                    view.calendar.moveDate(second.id(), exam.uid(), today.plusDays(3), today.plusDays(4));
                    boolean moved = view.calendar.entries(today, today.plusDays(10)).stream()
                            .anyMatch(e -> e.dateUid().equals(exam.uid()) && e.day().equals(today.plusDays(4)));
                    if (!moved) {
                        throw new AssertionError("The drag did not move the exam to the next day");
                    }
                    if (view.calendar.entries(today, today.plusDays(10)).stream().noneMatch(e -> e.label().equals("Conversação · Francês"))) {
                        throw new AssertionError("The other track's date is missing");
                    }
                    view.calendarView().setMode(io.github.luanfrombrazil.kvasir.calendar.CalendarView.Mode.WEEK);
                    view.applyCss();
                    view.layout();
                    write(scene.snapshot(null), folder.resolve("calendar-week.png"));
                    view.calendarView().setMode(io.github.luanfrombrazil.kvasir.calendar.CalendarView.Mode.MONTH);
                    int beforeCreate = track.cards().size();
                    view.calendar.createCard("Lista 5", today.plusDays(2), java.time.LocalTime.of(14, 0));
                    if (track.cards().size() != beforeCreate + 1 || view.calendar.entries(today, today.plusDays(5)).stream()
                            .noneMatch(e -> e.label().equals("Lista 5") && e.day().equals(today.plusDays(2)))) {
                        throw new AssertionError("The double click on the calendar did not create a dated card");
                    }
                    view.showKanban(false);
                    @SuppressWarnings({"rawtypes", "unchecked"}) javafx.scene.control.TreeView tree = (javafx.scene.control.TreeView) view.explorer();
                    tree.getSelectionModel().select(((javafx.scene.control.TreeItem) tree.getRoot().getChildren().getFirst()).getChildren().getFirst());
                    javafx.event.Event.fireEvent(tree, new javafx.scene.input.MouseEvent(
                            javafx.scene.input.MouseEvent.MOUSE_CLICKED, 50, 50, 50, 50,
                            javafx.scene.input.MouseButton.PRIMARY, 2, false, false, false, false,
                            true, false, false, false, false, false, null));
                    if (!view.editingNoteWithCard()) {
                        throw new AssertionError("Double click in the explorer did not open the card and its note");
                    }
                    view.applyCss();
                    view.layout();
                    write(scene.snapshot(null), folder.resolve("card-and-note.png"));
                    view.showKanban(true);
                    if (view.editingNoteWithCard() || !"kanban".equals(view.centerShows())) {
                        throw new AssertionError("Choosing a view while writing did not show it");
                    }
                    int before = languages.cards().size();
                    view.createCardInTrack(languages);
                    if (languages.cards().size() != before + 1) {
                        throw new AssertionError("The + of the track did not create a card in it");
                    }
                    if (!languages.cards().getLast().id().equals(view.graphView().selectedCard())) {
                        throw new AssertionError("The new card is not selected in the graph");
                    }
                    view.openCard(second.id());
                    view.showKanban(false);
                    view.selectionChanged(java.util.Set.of(second.id(), third.id()));
                    if (view.explorer().getSelectionModel().getSelectedItems().size() != 2) {
                        throw new AssertionError("The explorer did not follow the selection of the graph");
                    }
                    int cards = track.cards().size();
                    // A card with an inner graph asks first (the app's own dialog): answered Excluir.
                    javafx.application.Platform.runLater(() -> javafx.stage.Window.getWindows().stream().filter(javafx.stage.Window::isShowing)
                            .map(w -> w.getScene().getRoot()).filter(r -> r.lookup(".app-dialog") != null)
                            .flatMap(r -> r.lookupAll(".button").stream()).map(javafx.scene.control.Button.class::cast)
                            .filter(b -> "Excluir".equals(b.getText())).findFirst().ifPresent(javafx.scene.control.Button::fire));
                    view.deleteSelected(java.util.List.of(second.id(), third.id()));
                    if (track.cards().size() != cards - 2) {
                        throw new AssertionError("Deleting the selection did not delete both cards");
                    }
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(60, TimeUnit.SECONDS);
        }
    }

    private static Control control(GraphView graph, String cardId, Kind kind, int index) {
        return graph.controls().stream()
                .filter(c -> c.cardId().equals(cardId) && c.kind() == kind && c.index() == index)
                .findFirst().orElseThrow(() -> new AssertionError("No " + kind + " " + index + " drawn on the card"));
    }

    private static void click(GraphView graph, Control control) {
        // The event takes scene coordinates; the controls are in the canvas's own.
        var point = graph.canvas().localToScene(control.x() + control.width() / 2, control.y() + control.height() / 2);
        double x = point.getX();
        double y = point.getY();
        javafx.event.Event.fireEvent(graph.canvas(), new javafx.scene.input.MouseEvent(
                javafx.scene.input.MouseEvent.MOUSE_CLICKED, x, y, x, y,
                javafx.scene.input.MouseButton.PRIMARY, 1, false, false, false, false,
                true, false, false, false, false, true, null));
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
