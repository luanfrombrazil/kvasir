package io.github.luanfrombrazil.kvasir.app;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Configurações in three groups (Kvasir, Trilha, Módulos), with no window shown. */
class SettingsGroupsTest {

    @Test
    void theCategoriesComeInThreeGroups() {
        assertEquals(List.of("Kvasir", "Trilha", "Módulos"),
                SettingsWindow.GROUPS.stream().map(SettingsWindow.Group::title).toList());
        assertEquals(List.of(SettingsWindow.GENERAL, SettingsWindow.EDITOR, SettingsWindow.ACTIONS,
                SettingsWindow.APPEARANCE, SettingsWindow.NOTICES, SettingsWindow.GIT, SettingsWindow.AI), SettingsWindow.APP.categories());
        assertEquals(List.of(SettingsWindow.STATES, SettingsWindow.NOTE, SettingsWindow.DEFAULT_VIEW),
                SettingsWindow.TRACK.categories());
        assertEquals(List.of(SettingsWindow.LIBRARY, SettingsWindow.GRAPH, SettingsWindow.CALENDAR,
                SettingsWindow.FLASHCARDS, SettingsWindow.FOCUS), SettingsWindow.MODULE.categories());
        assertEquals(SettingsWindow.CATEGORIES.size(), new HashSet<>(SettingsWindow.CATEGORIES).size(), "no category twice");
    }

    @Test
    void thePageOfAModuleTurnedOffLeavesTheList() throws Exception {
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
                Map<String, Supplier<Node>> pages = new LinkedHashMap<>();
                for (String category : SettingsWindow.CATEGORIES) {
                    pages.put(category, () -> new Label(category));
                }
                Set<String> off = new HashSet<>(Set.of(SettingsWindow.GRAPH));
                SettingsWindow window = new SettingsWindow(null, List.of(), pages, c -> !off.contains(c),
                        () -> new ComboBox<String>());
                window.select(SettingsWindow.NOTE);
                assertEquals(List.of("Kvasir", "Trilha", "Módulos"), window.groupTitles());
                assertEquals(SettingsWindow.NOTE, window.selected());
                javafx.scene.Parent root = window.scene().getRoot();
                root.applyCss();
                root.layout();
                assertNotNull(root.lookup(".settings-track-choice"), "the trilha to choose, in the group Trilha");
                assertEquals(3, root.lookupAll(".settings-categories").size());
                assertFalse(window.listed().contains(SettingsWindow.GRAPH));
                window.select(SettingsWindow.GRAPH);
                assertEquals(SettingsWindow.GENERAL, window.selected(), "a page not listed falls to the first");
                off.clear();
                window.select(SettingsWindow.GRAPH);
                root.applyCss();
                root.layout();
                assertEquals(SettingsWindow.GRAPH, window.selected());
                long chosen = root.lookupAll(".settings-categories").stream()
                        .filter(n -> ((ListView<?>) n).getSelectionModel().getSelectedItem() != null).count();
                assertEquals(1, chosen, "one category chosen in all the groups");
                assertTrue(root.lookupAll(".label").stream()
                        .anyMatch(n -> n instanceof Label l && SettingsWindow.GRAPH.equals(l.getText())));
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(20, TimeUnit.SECONDS);
    }

    @Test
    void theGraphPageKeepsThePhysicsClosedUnderAdvanced() throws Exception {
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
                Label wheel = new Label("roda");
                javafx.scene.layout.VBox page = GraphSettingsWindow.pane(
                        io.github.luanfrombrazil.kvasir.graph.layout.Layouts.createAll(),
                        new io.github.luanfrombrazil.kvasir.graph.view.ViewParameters(), layout -> {
                        }, () -> {
                        }, wheel);
                assertEquals("Setas", ((Label) page.getChildren().getFirst()).getText());
                assertTrue(page.getChildren().contains(wheel));
                var advanced = (javafx.scene.control.TitledPane) page.getChildren().getLast();
                assertEquals("Avançado", advanced.getText());
                assertFalse(advanced.isExpanded());
                assertTrue(page.getChildren().indexOf(wheel) < page.getChildren().indexOf(advanced));
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(20, TimeUnit.SECONDS);
    }
}
