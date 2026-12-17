package io.github.luanfrombrazil.secondbrain.versions;

import io.github.luanfrombrazil.secondbrain.ui.Icons;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The Versões module (D-87, 2.7 and 5.14): one row per track, the Acervo geral first, in plain
 * words: "5 cards alterados" with Salvar versão, "3 novidades" with Baixar, "Só neste
 * computador" with Publicar, or Sincronizado. On top, Sincronizar tudo and Importar trilha.
 * Git runs away from the screen; a row shows "…" while it works.
 */
public final class VersionsView extends VBox {

    /** What the app gives the screen: the tracks, and what only the app can do. */
    public interface Host {
        /** The tracks of the vault, as the versions see them. */
        List<VaultVersions.Line> lines();

        void importTrack();

        /**
         * Asks where to publish: the link of an empty repository, or one made on GitHub. Empty
         * when the user gave up.
         *
         * @param name the track's name, or "Acervo" for the vault
         */
        Optional<String> publishLink(String name);

        /** The files of a track changed on disk by Baixar: the app reads it again (null for the vault). */
        void changed(String trackId);
    }

    /** A row of the screen: null id for the Acervo geral. */
    record Row(String id, String name, VaultVersions.Status status) {
    }

    private final VaultVersions versions;
    private final Host host;
    private final VBox rows = new VBox();
    private final Label note = new Label();
    private final Button syncAll = new Button("Sincronizar tudo", Icons.icon("sync", 14));
    private boolean busy;
    private List<Row> shown = List.of();

    public VersionsView(VaultVersions versions, Host host) {
        this.versions = versions;
        this.host = host;
        getStyleClass().addAll("shelf", "versions");
        Label title = new Label("Versões");
        title.getStyleClass().add("shelf-title");
        Button bring = new Button("Importar trilha", Icons.icon("git-branch", 14));
        bring.getStyleClass().add("deck-new");
        bring.setOnAction(e -> host.importTrack());
        syncAll.getStyleClass().add("primary-button");
        syncAll.setOnAction(e -> work(null, () -> {
            Map<String, String> failed = versions.syncAll(host.lines());
            Platform.runLater(() -> {
                host.lines().forEach(line -> host.changed(line.id()));
                note.setText(failed.isEmpty() ? "" : "Não sincronizou: " + String.join("; ", failed.values()));
            });
        }));
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox header = new HBox(12, title, space, bring, syncAll);
        header.setAlignment(Pos.CENTER_LEFT);
        note.getStyleClass().add("home-meta");
        note.setWrapText(true);
        VBox top = new VBox(12, header, note);
        top.setPadding(new Insets(24, 32, 20, 32));
        rows.getStyleClass().add("deck-content");
        rows.setPadding(new Insets(0, 32, 32, 32));
        ScrollPane scroll = new ScrollPane(rows);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("shelf-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);
        getChildren().addAll(top, scroll);
    }

    /** Reads the state of every repository again; with fetch, asks the remotes for news too. */
    public void refresh(boolean fetch) {
        if (!Git.available()) {
            showMessage("O git não está instalado neste computador.",
                    "Instale o git (git-scm.com) e abra Versões de novo.", null, null);
            return;
        }
        if (!versions.started()) {
            showMessage("O acervo ainda não guarda versões.",
                    "Cada trilha vira um repositório git ligado ao do acervo. A Biblioteca e o cache ficam de fora.",
                    "Começar a guardar versões", () -> work(null, () -> versions.start(host.lines())));
            return;
        }
        if (busy) {
            return;
        }
        List<VaultVersions.Line> lines = host.lines();
        busy = true;
        Thread.ofVirtual().start(() -> {
            List<Row> found = new ArrayList<>();
            try {
                versions.attachNew(lines);
            } catch (IOException e) {
                Platform.runLater(() -> note.setText(e.getMessage()));
            }
            found.add(new Row(null, "Acervo geral", versions.vaultStatus(fetch)));
            for (VaultVersions.Line line : lines) {
                found.add(new Row(line.id(), line.name(), versions.status(line, fetch)));
            }
            Platform.runLater(() -> {
                busy = false;
                show(found);
            });
        });
    }

    /** For tests: the rows on screen. */
    List<Row> rows() {
        return shown;
    }

    void show(List<Row> found) {
        shown = List.copyOf(found);
        syncAll.setDisable(false);
        rows.getChildren().clear();
        for (Row row : found) {
            rows.getChildren().add(row(row));
        }
    }

    private Node row(Row row) {
        Label name = new Label(row.name(), Icons.icon(row.id() == null ? "vault" : "git-branch", 16));
        name.getStyleClass().add("deck-name");
        name.setGraphicTextGap(10);
        Label state = new Label(row.status().text());
        state.getStyleClass().add(row.status().action() == VaultVersions.Action.NONE && row.status().problem() == null
                ? "deck-up-to-date" : "home-meta");
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox box = new HBox(16, name, space, state);
        VaultVersions.Action action = row.status().action();
        if (action != VaultVersions.Action.NONE) {
            Button button = new Button(action.label());
            button.getStyleClass().addAll(action == VaultVersions.Action.SAVE ? "primary-button" : "deck-new", "versions-action");
            button.setOnAction(e -> act(row, action));
            box.getChildren().add(button);
        }
        box.setAlignment(Pos.CENTER_LEFT);
        box.setPadding(new Insets(12, 8, 12, 8));
        box.getStyleClass().add("deck-row");
        return box;
    }

    private void act(Row row, VaultVersions.Action action) {
        VaultVersions.Line line = row.id() == null ? null
                : host.lines().stream().filter(l -> l.id().equals(row.id())).findFirst().orElse(null);
        java.nio.file.Path folder = line == null ? versions.root() : line.folder();
        switch (action) {
            case SAVE -> work(row.id(), () -> {
                if (line == null) {
                    versions.saveVault();
                } else {
                    versions.save(line);
                }
            });
            case DOWNLOAD -> work(row.id(), () -> {
                versions.download(folder);
                Platform.runLater(() -> host.changed(row.id()));
            });
            case SEND -> work(row.id(), () -> versions.send(folder));
            case PUBLISH -> host.publishLink(row.name())
                    .ifPresent(link -> work(row.id(), () -> versions.publish(folder, link)));
            default -> {
            }
        }
    }

    interface Work {
        void run() throws IOException;
    }

    /** Runs git away from the screen and reads the rows again after it. */
    private void work(String id, Work work) {
        note.setText(id == null ? "Trabalhando…" : "");
        syncAll.setDisable(true);
        rows.getChildren().forEach(node -> node.setDisable(true));
        Thread.ofVirtual().start(() -> {
            String failure = null;
            try {
                work.run();
            } catch (IOException | RuntimeException e) {
                failure = e.getMessage();
            }
            String shownFailure = failure;
            Platform.runLater(() -> {
                note.setText(shownFailure == null ? "" : shownFailure);
                refresh(false);
            });
        });
    }

    private void showMessage(String title, String text, String button, Runnable action) {
        shown = List.of();
        rows.getChildren().clear();
        Label head = new Label(title);
        head.getStyleClass().add("deck-name");
        Label body = new Label(text);
        body.getStyleClass().add("home-meta");
        body.setWrapText(true);
        VBox box = new VBox(10, head, body);
        if (button != null) {
            Button start = new Button(button);
            start.getStyleClass().add("primary-button");
            start.setOnAction(e -> action.run());
            box.getChildren().add(start);
        }
        box.setAlignment(Pos.CENTER);
        box.setMaxWidth(460);
        StackPane center = new StackPane(box);
        center.setPadding(new Insets(80, 0, 0, 0));
        rows.getChildren().add(center);
        syncAll.setDisable(true);
    }
}
