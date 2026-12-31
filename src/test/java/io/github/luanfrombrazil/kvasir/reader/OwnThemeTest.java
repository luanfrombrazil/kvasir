package io.github.luanfrombrazil.kvasir.reader;

import javafx.application.Platform;
import javafx.scene.Scene;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Flashbang! answer "Modo Escuro" is for that book alone: later changes in the Aa panel are
 * saved for every book with their own theme, and a theme chosen in the Aa panel is for every book
 * again. No window opens.
 */
class OwnThemeTest {

    @TempDir
    Path folder;

    @Test
    void aThemeForThisBookAloneNeverBecomesTheOneOfEveryBook() throws Exception {
        Path pdf = ReaderSelectionTest.pdf(folder.resolve("aula.pdf"));
        List<ReaderSettings> saved = new ArrayList<>();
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
                ReaderSettings every = ReaderSettings.DEFAULT.with(ReaderSettings.Theme.LIGHT);
                ReaderView reader = ReaderView.open(pdf, "Aula", every, 0, 0, new ReaderView.Host() {
                    @Override
                    public void back() {
                    }

                    @Override
                    public void moved(int chapter, double fraction, int page, int pages, double progress) {
                    }

                    @Override
                    public void settingsChanged(ReaderSettings before, ReaderSettings settings) {
                        saved.add(settings);
                    }
                });
                new Scene(reader, 900, 700);
                reader.useThemeHere(ReaderSettings.Theme.DARK);
                assertEquals(ReaderSettings.Theme.DARK, reader.settings().theme(), "the book shows its own theme");
                assertTrue(saved.isEmpty(), "nothing saved for every book: " + saved);

                // A change of size in the Aa panel: saved for every book, with their theme.
                reader.use(reader.settings().withSize(reader.settings().size() + 2));
                assertEquals(1, saved.size());
                assertEquals(ReaderSettings.Theme.LIGHT, saved.getLast().theme(), "the book's own theme leaked");
                assertEquals(reader.settings().size(), saved.getLast().size());
                assertEquals(ReaderSettings.Theme.DARK, reader.settings().theme(), "the book kept its own theme");

                // A theme chosen in the Aa panel is for every book again.
                reader.use(reader.settings().with(ReaderSettings.Theme.SEPIA));
                assertEquals(ReaderSettings.Theme.SEPIA, saved.getLast().theme());
                reader.use(reader.settings().withSize(reader.settings().size() + 2));
                assertEquals(ReaderSettings.Theme.SEPIA, saved.getLast().theme());
                reader.close();
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }
}
