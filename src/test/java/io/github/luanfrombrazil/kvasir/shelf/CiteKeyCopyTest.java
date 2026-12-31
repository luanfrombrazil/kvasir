package io.github.luanfrombrazil.kvasir.shelf;

import javafx.application.Platform;
import javafx.scene.control.MenuItem;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Copiar chave \cite gives the key the app gives the book in the bibliography (N-25), not its path in the Biblioteca. */
class CiteKeyCopyTest {

    @Test
    void theKeyIsTheOneOfItsBibtex() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        List<String> copied = new ArrayList<>();
        CompletableFuture<Void> done = new CompletableFuture<>();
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
                        copied.add(text);
                    }

                    @Override
                    public String citeKey(String id) {
                        return id.equals("Livros/calculo.pdf") ? "stewart2013b" : null;
                    }
                });
                ShelfView.Book book = new ShelfView.Book("Livros/calculo.pdf", ShelfView.Kind.BOOK, "Cálculo",
                        "James Stewart", "PDF", null, "2013", 900, null, null, Color.GRAY, null, 0, 0, false, List.of(),
                        "calculo.pdf", "Biblioteca", List.of(), null, null, null, null, null);
                MenuItem cite = shelf.coverMenu(book).getItems().stream()
                        .filter(item -> "Copiar chave \\cite".equals(item.getText())).findFirst().orElseThrow();
                cite.fire();
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
        assertEquals(List.of("\\cite{stewart2013b}"), copied);
    }
}
