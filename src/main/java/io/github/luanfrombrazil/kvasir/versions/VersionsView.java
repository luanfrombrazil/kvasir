package io.github.luanfrombrazil.kvasir.versions;

import io.github.luanfrombrazil.kvasir.ui.Icons;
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

        /** The id of the track open now, whose row shows Exportar; null when none is. */
        default String openTrackId() {
            return null;
        }

        /** Exportar trilha: the .zip of the track's folder. */
        default void exportTrack(String trackId) {
        }

        /** The title of a card of the track, to name its files; null when the app does not know it. */
        default String cardTitle(String trackId, String cardId) {
            return null;
        }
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
    /** The rows whose files are open, by id ("" for the Acervo geral), kept across refreshes. */
    private final java.util.Set<String> open = new java.util.HashSet<>();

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
            showMessage("Git não encontrado", null, null, null);
            return;
        }
        if (!versions.started()) {
            showMessage("Sem versões", null,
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
        if (row.id() != null && row.id().equals(host.openTrackId())) {
            Button export = new Button("Exportar");
            export.getStyleClass().addAll("deck-new", "versions-action");
            export.setOnAction(e -> host.exportTrack(row.id()));
            box.getChildren().add(export);
        }
        VaultVersions.Action action = row.status().action();
        if (action != VaultVersions.Action.NONE) {
            Button button = new Button(action.label());
            button.getStyleClass().addAll(action == VaultVersions.Action.SAVE ? "primary-button" : "deck-new", "versions-action");
            button.setOnAction(e -> act(row, action));
            box.getChildren().add(button);
        }
        box.setAlignment(Pos.CENTER_LEFT);
        box.setPadding(new Insets(12, 8, 12, 8));
        if (!row.status().detailed()) {
            box.getStyleClass().add("deck-row");
            return box;
        }
        String key = row.id() == null ? "" : row.id();
        VBox details = details(row);
        Button toggle = new Button(open.contains(key) ? "Ocultar arquivos" : "Ver arquivos");
        toggle.getStyleClass().add("versions-files");
        box.getChildren().add(box.getChildren().indexOf(state) + 1, toggle);
        details.setVisible(open.contains(key));
        details.setManaged(open.contains(key));
        toggle.setOnAction(e -> {
            boolean now = !open.remove(key);
            if (now) {
                open.add(key);
            }
            details.setVisible(now);
            details.setManaged(now);
            toggle.setText(now ? "Ocultar arquivos" : "Ver arquivos");
        });
        VBox whole = new VBox(0, box, details);
        whole.getStyleClass().add("deck-row");
        return whole;
    }

    /** The files under a row: what is not saved yet, what is saved and not sent, what came. */
    private VBox details(Row row) {
        VBox box = new VBox(2);
        box.getStyleClass().add("versions-details");
        box.setPadding(new Insets(0, 8, 12, 34));
        section(box, row, "Ainda não salvo", row.status().unsaved());
        section(box, row, "Salvo, para enviar", row.status().toSend());
        section(box, row, "Novidades para baixar", row.status().incoming());
        return box;
    }

    private void section(VBox box, Row row, String title, List<VaultVersions.FileChange> changes) {
        if (changes.isEmpty()) {
            return;
        }
        Label head = new Label(title);
        head.getStyleClass().add("versions-section");
        box.getChildren().add(head);
        for (Item item : items(row.id(), changes, cardId -> row.id() == null ? null : host.cardTitle(row.id(), cardId))) {
            Label badge = new Label(item.change().label());
            badge.getStyleClass().addAll("versions-badge", "versions-" + item.change().name().toLowerCase(java.util.Locale.ROOT));
            badge.setMinWidth(Label.USE_PREF_SIZE);
            Label name = new Label(item.name());
            name.getStyleClass().add("versions-file");
            Label where = new Label(item.where());
            where.getStyleClass().add("home-meta");
            where.setMinWidth(0);
            HBox line = new HBox(10, badge, name, where);
            line.setAlignment(Pos.CENTER_LEFT);
            box.getChildren().add(line);
        }
    }

    /** A line of the list: a card (its note and its properties together) or another file. */
    record Item(VaultVersions.Change change, String name, String where) {
    }

    /** For tests: the lines a row would show, as "Novo · Limites · nota". */
    static List<String> lines(String trackId, List<VaultVersions.FileChange> changes,
                              java.util.function.Function<String, String> titles) {
        return items(trackId, changes, titles).stream().map(i -> i.change().label() + " · " + i.name() + " · " + i.where()).toList();
    }

    static List<Item> items(String trackId, List<VaultVersions.FileChange> changes,
                            java.util.function.Function<String, String> titles) {
        Map<String, List<VaultVersions.FileChange>> byCard = new java.util.LinkedHashMap<>();
        List<Item> items = new ArrayList<>();
        for (VaultVersions.FileChange change : changes) {
            if (change.cardId() != null) {
                byCard.computeIfAbsent(change.cardId(), id -> new ArrayList<>()).add(change);
            }
        }
        java.util.Set<String> done = new java.util.HashSet<>();
        for (VaultVersions.FileChange change : changes) {
            if (change.cardId() == null) {
                String where = change.before() == null ? change.path() : change.before() + " → " + change.path();
                items.add(new Item(change.change(), fileName(change.path()), where));
                continue;
            }
            if (!done.add(change.cardId())) {
                continue;
            }
            List<VaultVersions.FileChange> files = byCard.get(change.cardId());
            VaultVersions.FileChange note = files.stream().filter(f -> !f.path().startsWith(".properties/")).findFirst().orElse(null);
            boolean properties = files.stream().anyMatch(f -> f.path().startsWith(".properties/"));
            VaultVersions.Change shown = files.stream().anyMatch(f -> f.change() == VaultVersions.Change.NEW
                    && f.path().startsWith(".properties/")) ? VaultVersions.Change.NEW
                    : files.stream().anyMatch(f -> f.change() == VaultVersions.Change.DELETED && f.path().startsWith(".properties/"))
                    ? VaultVersions.Change.DELETED : note != null ? note.change() : files.getFirst().change();
            String title = titles.apply(change.cardId());
            String name = title != null ? title : note != null ? stem(note.path()) : "Card";
            String what = note != null && properties ? "nota e propriedades" : note != null ? "nota" : "propriedades";
            String where = note == null ? what : what + " · " + (note.before() == null ? note.path() : note.before() + " → " + note.path());
            items.add(new Item(shown, name, where));
        }
        return items;
    }

    /** The name a person gives a file of the app, or the file's own name. */
    static String fileName(String path) {
        if (path.equals(".properties/track.yaml")) {
            return "Configuração da trilha";
        }
        if (path.equals(".properties/track.bib")) {
            return "Bibliografia";
        }
        if (path.startsWith(".properties/decks/")) {
            return "Baralho";
        }
        if (path.equals(".gitmodules")) {
            return "Lista das trilhas";
        }
        if (path.startsWith(".kvasir/")) {
            return "Dados do app (" + stem(path) + ")";
        }
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private static String stem(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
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
        VBox box = new VBox(10, head);
        if (text != null) {
            Label body = new Label(text);
            body.getStyleClass().add("home-meta");
            body.setWrapText(true);
            box.getChildren().add(body);
        }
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
