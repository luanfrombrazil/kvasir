package io.github.luanfrombrazil.kvasir.reader;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Sumário: uma seção dentro do capítulo cai na página dela, vindo de outro capítulo ou do mesmo, com e sem janela. */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class PenteTocTest {

    @Test
    void sectionsLandOnTheirPage() throws Exception {
        List<String> report = new ArrayList<>();
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException started) {
            // already
        }
        Platform.setImplicitExit(false);
        Path folder = Path.of("/tmp/claude-1000/s/044485149695/scratchpad/livros");
        for (String book : List.of("The Discovery of Dynamics - Julian Barbour.epub", "Essencialismo.epub")) {
            CompletableFuture<Void> done = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    io.github.luanfrombrazil.kvasir.ui.Fonts.load();
                    ReaderView reader = ReaderView.open(folder.resolve(book), book, ReaderSettings.DEFAULT, 0, 0, new ReaderView.Host() {
                        public void back() {
                        }

                        public void moved(int chapter, double fraction, int page, int pages, double progress) {
                        }

                        public void settingsChanged(ReaderSettings settings) {
                        }
                    });
                    Scene scene = new Scene(reader, 1400, 860);
                    scene.getStylesheets().add(getClass().getResource("/io/github/luanfrombrazil/kvasir/app/kvasir.css").toExternalForm());
                    Stage stage = new Stage();
                    stage.setScene(scene);
                    stage.show();
                    reader.applyCss();
                    reader.layout();
                    Pages pages = reader.pagesForTest();
                    int n = 0;
                    for (Pages.Place place : pages.contents()) {
                        if (place.depth() == 0 || n++ > 40) {
                            continue;
                        }
                        pages.go(new Pages.Position(0, 0));
                        reader.layout();
                        Pages.Position far = pages.positionOf(place.at());
                        pages.go(far);
                        reader.layout();
                        String fromFar = pages.where();
                        pages.go(new Pages.Position(place.at().chapter(), 0));
                        reader.layout();
                        Pages.Position near = pages.positionOf(place.at());
                        pages.go(near);
                        reader.layout();
                        String fromNear = pages.where() + " pos=" + near + " far=" + far + " topOf block=" + place.at().block();
                        report.add(String.format("%s | %s | de outro capítulo: %s | do mesmo: %s | detalhe %s",
                                book.substring(0, 12), place.title(), fromFar, fromNear, place.detail()));
                    }
                    stage.close();
                    reader.close();
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(300, TimeUnit.SECONDS);
        }
        Files.createDirectories(Path.of("target"));
        Files.write(Path.of("target", "pente-toc.txt"), report);
    }
}
