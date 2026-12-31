package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.ui.Fonts;
import javafx.application.Platform;
import javafx.scene.Scene;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * Sumário: uma seção dentro do capítulo cai na página dela, vindo de outro capítulo ou do mesmo.
 * No window opens.
 */
class PenteTocTest {

    @TempDir
    Path root;

    @Test
    void sectionsLandOnTheirPage() throws Exception {
        Path book = TestBooks.epub(root.resolve("livro.epub"), "Limites", "Derivadas", "Integrais");
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException started) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                Fonts.load();
                ReaderView reader = ReaderView.open(book, "livro", ReaderSettings.DEFAULT, 0, 0, new ReaderView.Host() {
                    public void back() {
                    }

                    public void moved(int chapter, double fraction, int page, int pages, double progress) {
                    }

                    public void settingsChanged(ReaderSettings before, ReaderSettings settings) {
                    }
                });
                Scene scene = new Scene(reader, 1400, 860);
                scene.getStylesheets().add(getClass().getResource("/io/github/luanfrombrazil/kvasir/app/kvasir.css").toExternalForm());
                reader.applyCss();
                reader.layout();
                Pages pages = reader.pagesForTest();
                List<Pages.Place> sections = pages.contents().stream().filter(place -> place.depth() > 0).toList();
                assertFalse(sections.isEmpty(), "the contents have no section");
                for (Pages.Place place : sections) {
                    int chapter = place.at().chapter();
                    // From another chapter.
                    pages.go(new Pages.Position(chapter == 0 ? 1 : 0, 0));
                    reader.layout();
                    pages.go(pages.positionOf(place.at()));
                    reader.layout();
                    String fromFar = pages.where();
                    // From the start of its own chapter.
                    pages.go(new Pages.Position(chapter, 0));
                    reader.layout();
                    String start = pages.where();
                    pages.go(pages.positionOf(place.at()));
                    reader.layout();
                    String fromNear = pages.where();
                    assertEquals(fromNear, fromFar, place.title() + ": another page coming from another chapter");
                    assertNotEquals(start, fromNear, place.title() + ": stayed on the first page of its chapter");
                }
                reader.close();
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(120, TimeUnit.SECONDS);
    }
}
