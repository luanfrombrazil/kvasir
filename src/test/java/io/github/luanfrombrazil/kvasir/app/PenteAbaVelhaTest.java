package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Themes;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import io.github.luanfrombrazil.kvasir.Reports;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** A-1 na tela: a aba da nota guarda o card de antes de Baixar e grava ele por cima do que chegou. */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class PenteAbaVelhaTest {

    @TempDir
    Path root;

    @Test
    void theTabOfANoteAfterADownload() throws Exception {
        List<String> report = Collections.synchronizedList(new ArrayList<>());
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor ed = new LevelEditor(vault, track);
            Card limits = ed.createCard("Limites", null);
            Card other = ed.createCard("Derivadas", null);
            Path yaml;
            try (var files = Files.walk(root)) {
                yaml = files.filter(p -> p.toString().endsWith(limits.id() + ".yaml")).findFirst().orElseThrow();
            }
            try { Platform.startup(() -> { }); } catch (IllegalStateException started) { }
            Platform.setImplicitExit(false);
            CompletableFuture<Void> done = new CompletableFuture<>();
            Platform.runLater(() -> {
                Stage stage = new Stage();
                try {
                    Themes.install();
                    MainView view = new MainView(vault);
                    Scene scene = new Scene(view, 1400, 850);
                    scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                    stage.setScene(scene);
                    stage.show();
                    view.openCard(limits.id());
                    view.home.openCardNote(limits.id());
                    MainView.Doc noteTab = view.docs.stream().filter(d -> d.card() != null && d.card().id().equals(limits.id())).findFirst().orElseThrow();
                    report.add("aba aberta; arquivo antes: " + Files.readString(yaml).lines().filter(l -> l.startsWith("title")).toList());
                    // What Baixar brings: the card renamed there.
                    Files.writeString(yaml, Files.readString(yaml).replace("title: Limites", "title: Limites baixado"));
                    var after = MainView.class.getDeclaredMethod("afterDownload", String.class);
                    after.setAccessible(true);
                    view.openCard(other.id());
                    after.invoke(view, track.id());
                    report.add("depois de Baixar: arquivo " + Files.readString(yaml).lines().filter(l -> l.startsWith("title")).toList()
                            + "; card na trilha: " + view.editor.track().cards().stream().filter(c -> c.id().equals(limits.id())).findFirst().map(Card::title).orElse("?")
                            + "; card da aba é o mesmo objeto: " + view.editor.track().cards().stream().anyMatch(c -> c == noteTab.card()));
                    view.openHome();
                    view.showDoc(noteTab);
                    var area = io.github.luanfrombrazil.kvasir.note.NoteEditorPane.class.getDeclaredMethod("area");
                    area.setAccessible(true);
                    ((org.fxmisc.richtext.CodeArea) area.invoke(view.noteEditor)).insertText(0, "% escrito na aba\n");
                    view.noteEditor.saveNow();
                    javafx.animation.PauseTransition wait = new javafx.animation.PauseTransition(javafx.util.Duration.millis(800));
                    wait.setOnFinished(e -> {
                        try {
                            String now = Files.readString(yaml);
                            report.add("depois de escrever na aba: arquivo " + now.lines().filter(l -> l.startsWith("title")).toList()
                                    + (now.contains("Limites baixado") ? " (a mudança baixada ficou)" : " (a mudança baixada sumiu)"));
                            if (!now.contains("Limites baixado")) {
                                report.add("PROBLEMA a aba velha gravou o card por cima do que chegou");
                            }
                            done.complete(null);
                        } catch (Exception ex) {
                            done.completeExceptionally(ex);
                        } finally {
                            stage.close();
                        }
                    });
                    wait.play();
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                    stage.close();
                }
            });
            try {
                done.get(60, TimeUnit.SECONDS);
            } finally {
                Reports.write("pente-aba-velha.txt", report);
            }
        }
    }
}
