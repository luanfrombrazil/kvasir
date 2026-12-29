package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardTree;
import io.github.luanfrombrazil.kvasir.shell.Shortcuts;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Menus;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

/** O explorador (D-113): a árvore das trilhas e dos cards, a busca, arrastar entre trilhas e recolher. */
final class ExplorerController {

    private final MainView main;

    ExplorerController(MainView main) {
        this.main = main;
    }

    javafx.scene.Node explorerPanel() {
        main.explorer.setShowRoot(false);
        main.explorer.setCellFactory(tree -> {
            TreeCell<MainView.Entry> cell = new TreeCell<>() {
                @Override
                protected void updateItem(MainView.Entry entry, boolean empty) {
                    super.updateItem(entry, empty);
                    setText(null);
                    if (empty || entry == null) {
                        setGraphic(null);
                        return;
                    }
                    if (entry.track() == null) {
                        // The row of a track being named, where it will be.
                        setGraphic(main.tracks.trackNameField);
                        if (main.tracks.trackNameField != null) {
                            javafx.application.Platform.runLater(main.tracks.trackNameField::requestFocus);
                        }
                        return;
                    }
                    // The row fits the panel, so a long name shortens instead of pushing the + away.
                    HBox row = (HBox) explorerRow(entry);
                    int depth = main.explorer.getTreeItemLevel(getTreeItem());
                    row.setMinWidth(0);
                    row.prefWidthProperty().bind(main.explorer.widthProperty().subtract(28 + 18 * depth));
                    row.maxWidthProperty().bind(row.prefWidthProperty());
                    setGraphic(row);
                }
            };
            dragBetweenTracks(cell);
            // Right click on a card or a track: its menu (menus de contexto, 2.1 and 2.2).
            cell.setOnContextMenuRequested(e -> {
                MainView.Entry entry = cell.getItem();
                if (entry == null || entry.track() == null || proposed(entry)) {
                    e.consume();
                    return;
                }
                if (entry.card() == null && entry.track() == main.vault.inbox()) {
                    e.consume();
                    return;
                }
                if (entry.card() != null) {
                    main.contextMenus.explorerCard(entry.card().id(), cell, e.getScreenX(), e.getScreenY());
                } else {
                    main.contextMenus.explorerTrack(entry.track(), cell, e.getScreenX(), e.getScreenY());
                }
                e.consume();
            });
            return cell;
        });
        // Right click below the rows: the menu of the explorer itself (2.4).
        main.explorer.setOnContextMenuRequested(e -> {
            main.contextMenus.explorerSpace(main.explorer, e.getScreenX(), e.getScreenY());
            e.consume();
        });
        // Writing is the center of the app: a double click on a card opens the card and its note together.
        // Read from the selection, not from the cell, because the tree may be rebuilt between the clicks.
        main.explorer.setOnMouseClicked(e -> {
            TreeItem<MainView.Entry> item = main.explorer.getSelectionModel().getSelectedItem();
            if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY && e.getClickCount() == 2 && item != null
                    && item.getValue() != null && item.getValue().card() != null && !proposed(item.getValue())) {
                MainView.Entry entry = item.getValue();
                main.reveal(entry);
                main.notes.closeNoteEditor();
                main.openCard(entry.card().id());
                main.notes.openNoteEditor(entry.card());
            }
        });
        main.explorer.getSelectionModel().selectedItemProperty().addListener((o, a, item) -> {
            if (item != null && item.getValue() != null && !main.syncingSelection) {
                main.reveal(item.getValue());
            }
        });
        // Ctrl and a click pick several rows; the graph shows the same cards selected.
        main.explorer.getSelectionModel().setSelectionMode(javafx.scene.control.SelectionMode.MULTIPLE);
        main.explorer.getSelectionModel().getSelectedItems().addListener(
                (javafx.collections.ListChangeListener<TreeItem<MainView.Entry>>) change -> {
                    if (main.syncingSelection || main.editor == null) {
                        return;
                    }
                    List<String> ids = new ArrayList<>();
                    for (TreeItem<MainView.Entry> item : List.copyOf(main.explorer.getSelectionModel().getSelectedItems())) {
                        if (item != null && item.getValue() != null && item.getValue().card() != null
                                && !proposed(item.getValue()) && main.cardIn(item.getValue().card().id()) != null) {
                            ids.add(item.getValue().card().id());
                        }
                    }
                    if (ids.size() > 1) {
                        // After the row's own reveal, which focuses only the last card.
                        javafx.application.Platform.runLater(() -> main.graphView.setSelection(ids));
                    }
                });
        VBox.setVgrow(main.explorer, Priority.ALWAYS);

        Button add = main.views.iconButton("plus", "Nova trilha");
        add.setOnAction(e -> {
            javafx.geometry.Bounds at = add.localToScreen(add.getBoundsInLocal());
            io.github.luanfrombrazil.kvasir.ui.Menus.menu(List.of(
                    io.github.luanfrombrazil.kvasir.ui.Menus.withIcon(io.github.luanfrombrazil.kvasir.ui.Menus.item(
                            "Nova trilha", Shortcuts.NEW_TRACK, main.tracks::createTrack), "layers"),
                    io.github.luanfrombrazil.kvasir.ui.Menus.withIcon(io.github.luanfrombrazil.kvasir.ui.Menus.item(
                            "Importar trilha…", main.tracks::importTrack), "git-branch")))
                    .show(add, at.getMinX(), at.getMaxY());
        });
        Button collapse = main.views.iconButton("panel", "Recolher o painel lateral");
        collapse.setOnAction(e -> setExplorerCollapsed(true));
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox header = new HBox(4, space, add, collapse);
        header.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        // The header lines up with the bar on top, so it moves the window too.
        io.github.luanfrombrazil.kvasir.ui.WindowFrame.makeDraggable(header);

        searchField.setPromptText("Buscar");
        searchField.getStyleClass().add("search-field");
        searchField.textProperty().addListener((o, before, now) -> rebuildExplorer());
        Label shortcut = new Label("Ctrl F");
        shortcut.getStyleClass().add("shortcut-hint");
        javafx.scene.Node searchIcon = io.github.luanfrombrazil.kvasir.ui.Icons.icon("search", 14);
        StackPane search = new StackPane(searchField, searchIcon, shortcut);
        StackPane.setAlignment(searchIcon, javafx.geometry.Pos.CENTER_LEFT);
        StackPane.setMargin(searchIcon, new Insets(0, 0, 0, 10));
        StackPane.setAlignment(shortcut, javafx.geometry.Pos.CENTER_RIGHT);
        StackPane.setMargin(shortcut, new Insets(0, 10, 0, 0));
        shortcut.setMouseTransparent(true);

        // The + of the header already creates tracks, so there is no big button at the bottom.
        VBox panel = new VBox(8, header, search, main.explorer);
        panel.setPadding(new Insets(8, 12, 12, 12));
        panel.setPrefWidth(280);
        panel.setMinWidth(280);
        panel.getStyleClass().add("explorer");

        expandedExplorer = panel;
        return panel;
    }

    private final TextField searchField = new TextField();
    javafx.scene.Node expandedExplorer;
    boolean showsConnections = true;
    boolean showsLinks = true;

    private static final String MOVE_DRAG = "kvasir-move:";

    /** A card dragged in the explorer onto a row of another track moves to the root of that track. */
    private void dragBetweenTracks(TreeCell<MainView.Entry> cell) {
        cell.setOnDragDetected(e -> {
            MainView.Entry entry = cell.getItem();
            if (entry == null || entry.card() == null || proposed(entry)) {
                return;
            }
            javafx.scene.input.Dragboard board = cell.startDragAndDrop(javafx.scene.input.TransferMode.MOVE);
            javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
            content.putString(MOVE_DRAG + entry.card().id());
            board.setContent(content);
            e.consume();
        });
        cell.setOnDragOver(e -> {
            Track target = cell.getItem() == null ? null : cell.getItem().track();
            String id = draggedCard(e.getDragboard());
            if (target != null && id != null && main.locate(id).map(found -> found.track() != target).orElse(false)) {
                e.acceptTransferModes(javafx.scene.input.TransferMode.MOVE);
            }
            e.consume();
        });
        cell.setOnDragEntered(e -> {
            if (cell.getItem() != null && draggedCard(e.getDragboard()) != null) {
                cell.getStyleClass().add("drop-target");
            }
        });
        cell.setOnDragExited(e -> cell.getStyleClass().remove("drop-target"));
        cell.setOnDragDropped(e -> {
            String id = draggedCard(e.getDragboard());
            boolean moved = id != null && cell.getItem() != null && moveCardToTrack(id, cell.getItem().track());
            e.setDropCompleted(moved);
            e.consume();
        });
    }

    private static String draggedCard(javafx.scene.input.Dragboard board) {
        return board.hasString() && board.getString().startsWith(MOVE_DRAG)
                ? board.getString().substring(MOVE_DRAG.length()) : null;
    }

    /** Moves the card to the root of the track; Ctrl Z in the card's old track puts it back. */
    boolean moveCardToTrack(String cardId, Track target) {
        java.util.Optional<MainView.Located> found = main.locate(cardId);
        if (found.isEmpty() || found.get().track() == target) {
            return false;
        }
        boolean[] moved = {false};
        main.attempt(() -> {
            MainView.Located from = found.get();
            if (main.cardEditor != null && main.cardEditor.card() == from.card()) {
                main.notes.closeNoteEditor();
                main.closeCardEditor();
            }
            moved[0] = main.editorFor(from.track()).moveToTrack(from.parent(), from.card(), target);
            if (moved[0]) {
                main.afterEdit();
                main.status.setText("“" + from.card().title() + "” foi para " + target.name()
                        + ". Ctrl Z em " + from.track().name() + " desfaz.");
            } else {
                main.status.setText("Ainda não dá para mover um card com grafo interno.");
            }
        });
        return moved[0];
    }

    /** The expand button of a row: the graph shows that card expanded, up close. */
    void expandInGraph(MainView.Entry entry) {
        main.showKanban(false);
        main.reveal(entry);
        main.graphView.showExpanded(entry.card().id());
    }

    static boolean isInside(javafx.scene.Node node, javafx.scene.Node container) {
        for (javafx.scene.Node n = node; n != null; n = n.getParent()) {
            if (n == container) {
                return true;
            }
        }
        return false;
    }

    /** Recolher tudo: every track and card of the explorer folds down to its own row. */
    void collapseExplorer() {
        collapse(main.explorer.getRoot());
    }

    private static void collapse(TreeItem<MainView.Entry> item) {
        if (item == null) {
            return;
        }
        for (TreeItem<MainView.Entry> child : item.getChildren()) {
            collapse(child);
            child.setExpanded(false);
        }
    }

    /** Collapsed, only the module bar is left on the side; only the room on screen changes. */
    /**
     * The side panel opens and closes only by its own button (D-113): on top of the bar while it
     * is closed, in the corner of the panel's header while it is open. Kept between sessions.
     */
    void setExplorerCollapsed(boolean collapsed) {
        boolean changed = main.sideCollapsed != collapsed;
        main.sideCollapsed = collapsed;
        main.arrangeSides();
        main.refreshBarMark();
        main.moduleBar.showPanelButton(collapsed);
        if (changed) {
            main.saveSettings();
        }
    }

    boolean sideCollapsed() {
        return main.sideCollapsed;
    }

    /** Ctrl F outside a note: the explorer opens, with its search field ready. */
    void focusExplorerSearch() {
        main.sidePanel.getChildren().setAll(expandedExplorer);
        setExplorerCollapsed(false);
        searchField.requestFocus();
        searchField.selectAll();
    }

    /** One row of the explorer: the icon of what it is, the name and, for a track, how many cards it has. */
    private javafx.scene.Node explorerRow(MainView.Entry entry) {
        if (proposed(entry)) {
            return proposedRow(entry);
        }
        Label name = new Label(entry.label());
        name.setMinWidth(0);
        name.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(name, Priority.ALWAYS);
        if (entry.card() != null && entry.card().id().equals(main.renamingInExplorer) && main.explorerRename != null) {
            // The new card's name, typed in its own row.
            HBox.setHgrow(main.explorerRename, Priority.ALWAYS);
            HBox row = new HBox(8, io.github.luanfrombrazil.kvasir.ui.Icons.icon("square", 14,
                    TrackGraphBridge.color(entry.track(), entry.card())), main.explorerRename);
            row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            TextField field = main.explorerRename;
            javafx.application.Platform.runLater(() -> {
                if (!field.isFocused()) {
                    field.requestFocus();
                }
            });
            return row;
        }
        HBox row = new HBox(8);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        if (entry.card() == null) {
            name.getStyleClass().add("explorer-track");
            Label count = new Label(String.valueOf(CardTree.count(entry.track().cards())));
            count.getStyleClass().add("explorer-count");
            // The name gives way first: the count and the + always show whole.
            count.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            Button add = main.views.iconButton("plus", "Novo card em " + entry.track().name());
            add.getStyleClass().add("explorer-add");
            add.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            add.setOnAction(e -> main.createCardInTrack(entry.track(), add));
            row.getChildren().addAll(io.github.luanfrombrazil.kvasir.ui.Icons.icon(
                    entry.track() == main.vault.inbox() ? "vault" : "layers", 14), name, count, add);
        } else {
            // Shown under the mouse: opens this card expanded in the graph, up close.
            Button expand = main.views.iconButton("chevron-down", "Expandir no grafo");
            expand.getStyleClass().add("row-expand");
            expand.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            expand.setOnAction(e -> expandInGraph(entry));
            Button inner = main.views.iconButton("maximize", "Abrir o grafo interno");
            inner.getStyleClass().add("row-expand");
            inner.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            inner.setOnAction(e -> {
                main.showKanban(false);
                main.reveal(entry);
                main.openInnerGraph(entry.card().id());
            });
            row.getChildren().addAll(io.github.luanfrombrazil.kvasir.ui.Icons.icon("square", 14,
                    TrackGraphBridge.color(entry.track(), entry.card())), name, expand);
            // Only a card with an inner graph has one to open.
            if (!entry.card().innerCards().isEmpty()) {
                row.getChildren().add(inner);
            }
        }
        return row;
    }

    /** The inbox comes first, while it has cards. */
    List<Track> tracksAndInbox() {
        List<Track> all = new ArrayList<>(main.vault.tracks());
        if (!main.vault.inbox().cards().isEmpty()) {
            all.addFirst(main.vault.inbox());
        }
        return all;
    }

    void rebuildExplorer() {
        main.explorerLevel = main.editor == null ? null : main.editor.parent();
        main.openPath.clear();
        if (main.editor != null && main.editor.parent() != null) {
            collectPath(main.editor.track().cards(), main.editor.parent());
        }
        TreeItem<MainView.Entry> root = new TreeItem<>();
        String search = searchField.getText() == null ? "" : searchField.getText().strip().toLowerCase(java.util.Locale.ROOT);
        for (Track track : tracksAndInbox()) {
            TreeItem<MainView.Entry> item = new TreeItem<>(new MainView.Entry(track, null, null));
            item.setExpanded(true);
            addCards(item, track, null, track.cards(), search);
            if (search.isEmpty() || !item.getChildren().isEmpty()) {
                root.getChildren().add(item);
            }
        }
        if (main.tracks.trackNameField != null) {
            root.getChildren().add(new TreeItem<>(new MainView.Entry(null, null, null)));
        }
        main.explorer.setRoot(root);
        if (main.activeDoc == null && main.EXPLORER.equals(main.openView)) {
            main.refreshExplorerView();
        }
    }

    /** While searching, every card whose title matches shows, with the cards above it, at any depth. */
    private void addCards(TreeItem<MainView.Entry> into, Track track, Card parent, List<Card> cards, String search) {
        List<Card> shown = ExplorerOrder.ordered(track, cards, main.vault::modified);
        for (Card card : shown) {
            if (search.isEmpty() && !ExplorerOrder.shown(track, card)) {
                continue;
            }
            TreeItem<MainView.Entry> item = new TreeItem<>(new MainView.Entry(track, card, parent));
            item.setExpanded(true);
            if (!search.isEmpty() || main.showInnerCards || main.openPath.contains(card)) {
                addCards(item, track, card, card.innerCards(), search);
            }
            if (search.isEmpty() || !item.getChildren().isEmpty()
                    || card.title().toLowerCase(java.util.Locale.ROOT).contains(search)) {
                into.getChildren().add(item);
            }
        }
        addProposed(into, track, parent == null ? null : parent.id(), search);
    }

    /** The cards the AI proposed at this level, after the real ones, with the cards proposed inside them (M-23). */
    private void addProposed(TreeItem<MainView.Entry> into, Track track, String parentId, String search) {
        if (main.ai == null) {
            return;
        }
        io.github.luanfrombrazil.kvasir.mcp.Draft draft = main.ai.draft();
        for (io.github.luanfrombrazil.kvasir.mcp.Draft.Change change : draft.changes()) {
            if (change.kind() != io.github.luanfrombrazil.kvasir.mcp.Draft.Kind.CREATE_CARD || !track.id().equals(change.trackId())
                    || !java.util.Objects.equals(parentId, change.text("parent"))) {
                continue;
            }
            Card preview = io.github.luanfrombrazil.kvasir.mcp.ProposedCard.preview(draft, change);
            TreeItem<MainView.Entry> item = new TreeItem<>(new MainView.Entry(track, preview, null));
            item.setExpanded(true);
            addProposed(item, track, preview.id(), search);
            if (search.isEmpty() || !item.getChildren().isEmpty()
                    || preview.title().toLowerCase(java.util.Locale.ROOT).contains(search)) {
                into.getChildren().add(item);
            }
        }
    }

    /** Whether the row is of a card the AI proposed, not yet accepted. */
    static boolean proposed(MainView.Entry entry) {
        return entry != null && entry.card() != null && entry.card().id().startsWith(io.github.luanfrombrazil.kvasir.mcp.Draft.REFERENCE);
    }

    /** The row of a proposed card: teal, with the check and the X of its ghost. */
    private javafx.scene.Node proposedRow(MainView.Entry entry) {
        Label name = new Label(entry.label());
        name.getStyleClass().add("explorer-proposed");
        name.setMinWidth(0);
        name.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(name, Priority.ALWAYS);
        String changeId = entry.card().id().substring(io.github.luanfrombrazil.kvasir.mcp.Draft.REFERENCE.length());
        Button accept = new Button("✓");
        accept.getStyleClass().add("proposal-accept");
        accept.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        accept.setOnAction(e -> main.ai.accept(List.of(changeId)));
        Button refuse = new Button("✕");
        refuse.getStyleClass().add("proposal-refuse");
        refuse.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        refuse.setOnAction(e -> main.ai.refuse(List.of(changeId)));
        HBox row = new HBox(8, io.github.luanfrombrazil.kvasir.ui.Icons.icon("square", 14,
                io.github.luanfrombrazil.kvasir.ui.Palette.PROPOSAL), name, accept, refuse);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        return row;
    }

    private boolean collectPath(List<Card> level, Card target) {
        for (Card card : level) {
            if (card == target || collectPath(card.innerCards(), target)) {
                main.openPath.add(card);
                return true;
            }
        }
        return false;
    }
}
