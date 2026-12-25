package io.github.luanfrombrazil.kvasir.shelf;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Clicking outside the shelves and then on a shelf, again and again, must not make the shelves
 * taller. Only runs with: mvn test -Dcapture=true -Dtest=ShelfHeightTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class ShelfHeightTest {

    @Test
    void theShelvesKeepTheirHeight() throws Exception {
        CompletableFuture<List<Double>> done = new CompletableFuture<>();
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.runLater(() -> {
            try {
                ShelfView shelf = new ShelfView(new ShelfView.Host() {
                    @Override
                    public void open(String id) {
                    }

                    @Override
                    public void openFolder() {
                    }

                    @Override
                    public void copy(String text) {
                    }
                });
                List<ShelfView.Book> books = List.of(
                        book("a", ShelfView.Kind.BOOK, "Antifrágil", 0.36),
                        book("b", ShelfView.Kind.BOOK, "Competente o Suficiente", 0),
                        book("c", ShelfView.Kind.SLIDES, "Regra da cadeia", 1));
                Scene scene = new Scene(shelf, 1200, 800);
                scene.getStylesheets().add(getClass().getResource(
                        "/io/github/luanfrombrazil/kvasir/app/kvasir.css").toExternalForm());
                javafx.stage.Stage stage = new javafx.stage.Stage();
                stage.setScene(scene);
                stage.show();
                shelf.show(books, true);
                shelf.setKind(null);
                shelf.setCarousel(false);
                settle(shelf);
                List<Node> rows = new ArrayList<>(shelf.lookupAll(".shelf-row"));
                List<Double> heights = new ArrayList<>();
                rows.forEach(r -> heights.add(r.getLayoutBounds().getHeight()));
                for (int i = 0; i < 20; i++) {
                    // Outside the shelves, then on the strip of a shelf, then on a cover.
                    click(shelf, shelf);
                    settle(shelf);
                    click(rows.get(i % rows.size()), rows.get(i % rows.size()));
                    settle(shelf);
                    shelf.select(i % 2 == 0 ? "a" : "b");
                    settle(shelf);
                    // A shelf asking for more room than it has would grow at the next layout, and the next.
                    for (Node row : rows) {
                        double min = ((javafx.scene.layout.Region) row).getMinHeight();
                        if (min > row.getLayoutBounds().getHeight() + 0.5) {
                            throw new AssertionError("A shelf asks for " + min + " and has " + row.getLayoutBounds().getHeight());
                        }
                    }
                }
                List<Double> after = new ArrayList<>();
                rows.forEach(r -> after.add(r.getLayoutBounds().getHeight()));
                if (!heights.equals(after)) {
                    throw new AssertionError("The shelves grew: " + heights + " became " + after);
                }
                done.complete(after);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(60, TimeUnit.SECONDS);
    }

    private static void settle(javafx.scene.Parent root) {
        for (int i = 0; i < 3; i++) {
            root.applyCss();
            root.layout();
        }
    }

    private static void click(Node target, Node at) {
        for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED)) {
            javafx.event.Event.fireEvent(target, new MouseEvent(type, 5, 5, 5, 5, MouseButton.PRIMARY, 1,
                    false, false, false, false, true, false, false, false, false, true, null));
        }
        if (at.isFocusTraversable() || at.getParent() == null) {
            at.requestFocus();
        } else {
            at.getParent().requestFocus();
        }
    }

    private static ShelfView.Book book(String id, ShelfView.Kind kind, String title, double progress) {
        return new ShelfView.Book(id, kind, title, "Autor", "EPUB", null, "2026", 300, null, null,
                Color.web("#455a64"), null, progress, 0, false, List.of(), title + ".epub", "Biblioteca",
                List.of(), null, null, null, null, null);
    }
}
