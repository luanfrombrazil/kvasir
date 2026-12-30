package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.calendar.CalendarView;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.filter.Filter;
import io.github.luanfrombrazil.kvasir.graph.layout.Layout;
import io.github.luanfrombrazil.kvasir.graph.view.backdrop.Backdrop;
import io.github.luanfrombrazil.kvasir.graph.view.backdrop.Backdrops;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Menus;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** As ferramentas das visões dos módulos: disposição e fundo do grafo, agrupamento do kanban, colunas da lista, visões salvas, filtro e o olho. */
final class ViewsController {

    private final MainView main;

    ViewsController(MainView main) {
        this.main = main;
    }

    void kanbanTools() {
        main.grouping.setConverter(main.named(g -> main.editor == null ? "" : "Agrupar por: " + g.name(main.editor.track())));
        main.grouping.setOnAction(e -> kanbanChoiceChanged());
        main.sorting.getItems().setAll(KanbanBridge.Sort.values());
        main.sorting.setConverter(main.named(s -> "Ordenar: " + s));
        main.sorting.setOnAction(e -> kanbanChoiceChanged());
        main.descending.setOnAction(e -> {
            main.descending.setText(main.descending.isSelected() ? "↑" : "↓");
            kanbanChoiceChanged();
        });
        // As in the screens, the board's choices sit behind icon buttons; the combos only keep the values.
        Button group = iconButton("group", "Agrupar por");
        group.setOnAction(e -> {
            ToggleGroup choices = new ToggleGroup();
            List<javafx.scene.control.MenuItem> items = new ArrayList<>(List.of(heading("Agrupar por")));
            for (KanbanBridge.Grouping option : main.grouping.getItems()) {
                javafx.scene.control.RadioMenuItem item = new javafx.scene.control.RadioMenuItem(option.name(main.editor.track()));
                item.setToggleGroup(choices);
                item.setSelected(option.equals(main.grouping.getValue()));
                item.setOnAction(a -> {
                    main.grouping.setValue(option);
                    kanbanChoiceChanged();
                });
                items.add(item);
            }
            showMenu(group, items);
        });
        Button sort = iconButton("sort", "Ordenar");
        sort.setOnAction(e -> {
            ToggleGroup by = new ToggleGroup();
            List<javafx.scene.control.MenuItem> items = new ArrayList<>(List.of(heading("Ordenar por")));
            for (KanbanBridge.Sort option : KanbanBridge.Sort.values()) {
                javafx.scene.control.RadioMenuItem item = new javafx.scene.control.RadioMenuItem(option.toString());
                item.setToggleGroup(by);
                item.setSelected(option == main.sorting.getValue());
                item.setOnAction(a -> {
                    main.sorting.setValue(option);
                    kanbanChoiceChanged();
                });
                items.add(item);
            }
            items.add(new javafx.scene.control.SeparatorMenuItem());
            ToggleGroup direction = new ToggleGroup();
            for (boolean down : new boolean[]{false, true}) {
                javafx.scene.control.RadioMenuItem item = new javafx.scene.control.RadioMenuItem(down ? "Decrescente" : "Crescente");
                item.setToggleGroup(direction);
                item.setSelected(main.descending.isSelected() == down);
                item.setOnAction(a -> {
                    main.descending.setSelected(down);
                    kanbanChoiceChanged();
                });
                items.add(item);
            }
            showMenu(sort, items);
        });
        main.kanbanTools.getChildren().setAll(group, sort);
        main.kanbanTools.setVisible(false);
        main.kanbanTools.setManaged(false);
    }

    private Backdrop currentBackdrop = Backdrops.DEFAULT;

    /** The menu of the bar applies the choice at once, without a combo box in between. */
    void chooseLayout(Layout layout) {
        if (layout != main.graphView.currentLayout()) {
            main.graphView.reorganize(layout);
        }
        keepDisplay(d -> d.withLayout(layout.name()));
    }

    void chooseBackdrop(Backdrop backdrop) {
        currentBackdrop = backdrop;
        main.graphView.setBackdrop(backdrop);
        keepDisplay(d -> d.withBackdrop(backdrop.name()));
    }

    /** Each track keeps its own layout, backdrop and what it draws (item 19). */
    void keepDisplay(java.util.function.UnaryOperator<Track.Display> change) {
        if (main.editor == null) {
            return;
        }
        Track track = main.editor.track();
        track.setDisplay(change.apply(track.display()));
        keepGraphChoices(views("graph"));
        main.attempt(() -> main.vault.saveTrack(track));
    }

    /** The graph's view holds what the graph shows now, so another view of it can be different. */
    private void keepGraphChoices(SavedViews saved) {
        saved.update(saved.current().withOption("display", main.editor.track().display().toData()));
    }

    /** Another view of the module was chosen: its choices come with it, besides its filter. */
    private void viewChosen(String module) {
        Track track = main.editor.track();
        if ("graph".equals(module) && views(module).current().options().get("display") instanceof Map<?, ?> data) {
            track.setDisplay(Track.Display.fromData(data));
            Layout before = main.graphView.currentLayout();
            applyDisplay(track);
            if (main.graphView.currentLayout() != before) {
                main.graphView.reorganize(main.graphView.currentLayout());
            }
        } else if (MainView.KANBAN.equals(module)) {
            fillKanbanTools();
        }
        main.attempt(() -> main.vault.saveTrack(track));
        applyView(module);
    }

    /** The track's display, field by field, or the default of the settings, or the app's own. */
    void applyDisplay(Track track) {
        Track.Display own = track.display();
        String layoutName = own.layout() != null ? own.layout() : main.defaultDisplay.layout();
        Layout layout = main.layouts.stream().filter(l -> l.name().equals(layoutName)).findFirst().orElse(main.layouts.getFirst());
        main.graphView.useLayout(layout);
        String backdropName = own.backdrop() != null ? own.backdrop() : main.defaultDisplay.backdrop();
        currentBackdrop = Backdrops.ALL.stream().filter(b -> b.name().equals(backdropName)).findFirst()
                .orElse(Backdrops.DEFAULT);
        main.graphView.setBackdrop(currentBackdrop);
        main.explorerPane.showsConnections = own.connections() != null ? own.connections()
                : main.defaultDisplay.connections() == null || main.defaultDisplay.connections();
        main.explorerPane.showsLinks = own.links() != null ? own.links() : main.defaultDisplay.links() == null || main.defaultDisplay.links();
        main.graphView.setShowConnections(main.explorerPane.showsConnections);
        main.graphView.setShowLinks(main.explorerPane.showsLinks);
    }

    /** A square button with one of the screens' icons and a tooltip. */
    static Button iconButton(String icon, String tip) {
        Button button = new Button();
        button.setGraphic(io.github.luanfrombrazil.kvasir.ui.Icons.icon(icon,
                io.github.luanfrombrazil.kvasir.ui.Icons.TOOLBAR));
        button.getStyleClass().add("icon-button");
        button.setTooltip(new javafx.scene.control.Tooltip(tip));
        button.setAccessibleText(tip);
        return button;
    }

    static javafx.scene.control.MenuItem heading(String text) {
        javafx.scene.control.MenuItem item = new javafx.scene.control.MenuItem(text);
        item.setDisable(true);
        item.getStyleClass().add("menu-heading");
        return item;
    }

    private static void showMenu(Button under, List<javafx.scene.control.MenuItem> items) {
        javafx.scene.control.ContextMenu menu = new javafx.scene.control.ContextMenu();
        menu.getItems().setAll(items);
        menu.show(under, javafx.geometry.Side.BOTTOM, 0, 4);
    }

    private static void showMenu(Button under, List<javafx.scene.control.MenuItem> items, javafx.geometry.Side side) {
        javafx.scene.control.ContextMenu menu = new javafx.scene.control.ContextMenu();
        menu.getItems().setAll(items);
        menu.show(under, side, 0, -4);
    }

    private void kanbanChoiceChanged() {
        if (main.fillingKanbanTools || main.editor == null || main.grouping.getValue() == null || main.sorting.getValue() == null) {
            return;
        }
        changeView(MainView.KANBAN, view -> view.withOption("group", main.grouping.getValue().key())
                .withOption("sort", main.sorting.getValue().name()).withOption("descending", main.descending.isSelected()));
    }

    /** Fills the board's controls with the open track's selections and its saved choice. */
    void fillKanbanTools() {
        main.fillingKanbanTools = true;
        Track track = main.editor.track();
        // Kept in the view; before there were views, it was in the settings.
        Map<String, Object> choice = views(MainView.KANBAN).current().options();
        if (!choice.containsKey("group")) {
            choice = main.kanbanChoices.getOrDefault(track.id(), Map.of());
        }
        List<KanbanBridge.Grouping> options = new ArrayList<>(List.of(KanbanBridge.Grouping.STATE));
        track.selections().forEach(s -> options.add(KanbanBridge.Grouping.selection(s.id())));
        options.add(KanbanBridge.Grouping.TYPE);
        main.grouping.getItems().setAll(options);
        main.grouping.setValue(KanbanBridge.Grouping.fromKey((String) choice.get("group"), track));
        KanbanBridge.Sort sort = KanbanBridge.Sort.TITLE;
        if (choice.get("sort") instanceof String name) {
            try {
                sort = KanbanBridge.Sort.valueOf(name);
            } catch (IllegalArgumentException unknown) {
                // keeps the title
            }
        }
        main.sorting.setValue(sort);
        main.descending.setSelected(Boolean.TRUE.equals(choice.get("descending")));
        main.descending.setText(main.descending.isSelected() ? "↑" : "↓");
        main.fillingKanbanTools = false;
    }

    void showBoard() {
        main.kanbanView.show(KanbanBridge.build(main.editor.track(), filtered(MainView.KANBAN), main.grouping.getValue(), main.sorting.getValue(),
                main.descending.isSelected(), main.notes::readNote));
    }

    /** The saved views of a module of the open track; each module starts with one, named after it. */
    SavedViews views(String module) {
        String first = switch (module) {
            case MainView.KANBAN -> "Kanban";
            case MainView.LIST -> "Lista";
            case MainView.DECK -> "Flashcards";
            case MainView.CALENDAR -> "Calendário";
            default -> "Grafo";
        };
        return SavedViews.of(main.editor.track(), module, first);
    }

    /** The module shown in the center, when it has views and a filter. */
    String filteredModule() {
        return main.activeDoc == null && MainView.CALENDAR.equals(main.openView) ? MainView.CALENDAR : shownModule();
    }

    void refreshCalendar() {
        if (main.editor != null && views(MainView.CALENDAR).current().options().get("mode") instanceof String mode
                && !mode.equals(main.calendarView.mode().name())) {
            main.calendarView.setMode("WEEK".equals(mode) ? CalendarView.Mode.WEEK
                    : "DAY".equals(mode) ? CalendarView.Mode.DAY : CalendarView.Mode.MONTH);
        } else {
            main.calendarView.refresh();
        }
    }

    /** The module shown in the center, when it is one of the track's views. */
    String shownModule() {
        return main.activeDoc == null && main.isTrackView(main.openView) ? main.openView : null;
    }

    /** Changes the view shown of a module, keeps it in the track's file and shows the result. */
    void changeView(String module, java.util.function.UnaryOperator<SavedViews.View> change) {
        if (main.editor == null) {
            return;
        }
        SavedViews saved = views(module);
        saved.update(change.apply(saved.current()));
        Track track = main.editor.track();
        main.attempt(() -> main.vault.saveTrack(track));
        applyView(module);
    }

    /** Shows a module again as its view says: the filter, and the list's columns and order. */
    private void applyView(String module) {
        switch (module) {
            case MainView.KANBAN -> showBoard();
            case MainView.LIST -> showList();
            case MainView.CALENDAR -> refreshCalendar();
            case MainView.DECK -> main.deckController.show();
            default -> fadeFiltered();
        }
        refreshViewTools();
    }

    /** The cards of the open level that pass the filter of the module's view. */
    List<Card> filtered(String module) {
        Filter.Group filter = views(module).current().filter();
        Track track = main.editor.track();
        return main.editor.level().stream().filter(card -> FilterBridge.accepts(filter, track, card, main.aiCards)).toList();
    }

    /** In the graph, the cards the filter leaves out stay in their place, faded (the layout does not change). */
    void fadeFiltered() {
        if (main.editor == null) {
            main.graphView.setFaded(java.util.Set.of());
            return;
        }
        if (main.composer.active()) {
            main.composer.fade();
            return;
        }
        java.util.Set<String> kept = filtered("graph").stream().map(Card::id).collect(java.util.stream.Collectors.toSet());
        main.graphView.setFaded(main.editor.level().stream().map(Card::id).filter(id -> !kept.contains(id))
                .collect(java.util.stream.Collectors.toSet()));
    }

    @SuppressWarnings("unchecked")
    void showList() {
        if (main.editor == null) {
            return;
        }
        SavedViews.View view = views(MainView.LIST).current();
        List<String> columns = view.options().get("columns") instanceof List<?> chosen
                ? chosen.stream().map(String::valueOf).toList() : ListBridge.DEFAULT_COLUMNS;
        String sort = view.options().get("sort") instanceof String key ? key : null;
        boolean down = Boolean.TRUE.equals(view.options().get("descending"));
        main.listView.show(ListBridge.columns(main.editor.track()), columns, ListBridge.rows(main.editor.track(), filtered(MainView.LIST)),
                sort, down);
    }

    io.github.luanfrombrazil.kvasir.list.CardListView listView() {
        return main.listView;
    }

    void listTools() {
        Button columns = iconButton("list", "Colunas");
        columns.setOnAction(e -> main.listView.chooseColumns(columns));
        main.listTools.getChildren().setAll(columns);
        main.listTools.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        main.listTools.setVisible(false);
        main.listTools.setManaged(false);
    }

    /** Novo card on the list: at the root of the level, with its editor open to name it. */
    void createCardInList() {
        if (main.editor == null) {
            return;
        }
        main.attempt(() -> {
            Card card = main.editor.createCard("Novo card", null);
            main.afterEdit();
            main.listView.select(card.id());
            main.openCard(card.id());
        });
    }

    /**
     * The filter with the count of its rules. The saved views have no button on the bar (D-112):
     * they are saved, opened and deleted from the palette.
     */
    void viewTools() {
        main.filterButton.setOnAction(e -> toggleFilter());
        main.filterButton.setContentDisplay(javafx.scene.control.ContentDisplay.LEFT);
        main.viewTools.getChildren().setAll(main.filterButton);
        main.viewTools.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        main.viewTools.setVisible(false);
        main.viewTools.setManaged(false);
    }

    void refreshViewTools() {
        String module = filteredModule();
        if (module == null || main.editor == null) {
            return;
        }
        SavedViews.View view = views(module).current();
        int rules = Filter.ruleCount(view.filter());
        main.filterButton.setText(rules == 0 ? null : String.valueOf(rules));
        main.filterButton.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("active"), rules > 0);
    }

    /**
     * The saved views of the module shown, for the palette (D-112): Salvar visualização names the
     * one shown as a new one; Abrir and Excluir list the others. Nothing when no module with views is shown.
     */
    List<javafx.scene.control.MenuItem> viewItems() {
        String module = filteredModule();
        if (module == null || main.editor == null) {
            return List.of();
        }
        SavedViews saved = views(module);
        String current = saved.current().id();
        List<javafx.scene.control.MenuItem> open = new ArrayList<>();
        List<javafx.scene.control.MenuItem> delete = new ArrayList<>();
        for (SavedViews.View view : saved.all()) {
            open.add(Menus.disabled(Menus.item(view.name(), () -> openSavedView(module, view.id())), view.id().equals(current)));
            delete.add(Menus.disabled(Menus.item(view.name(), () -> deleteSavedView(module, view.id())), saved.all().size() <= 1));
        }
        return List.of(Menus.item("Salvar visualização", () -> nameView(module, null)),
                Menus.disabled(Menus.sub("Abrir visualização", open), saved.all().size() <= 1),
                Menus.disabled(Menus.sub("Excluir visualização", delete), saved.all().size() <= 1));
    }

    void openSavedView(String module, String id) {
        SavedViews saved = views(module);
        if ("graph".equals(module)) {
            keepGraphChoices(saved);
        }
        saved.select(id);
        viewChosen(module);
    }

    void deleteSavedView(String module, String id) {
        if (views(module).delete(id)) {
            viewChosen(module);
        }
    }

    /** The name of a new view, or of the one shown, typed on the bar, before the filter. */
    void nameView(String module, SavedViews.View renaming) {
        Runnable back = () -> {
            main.viewTools.getChildren().setAll(main.filterButton);
            refreshViewTools();
        };
        TextField field = renaming == null
                ? io.github.luanfrombrazil.kvasir.ui.InlineName.field("Nome da visualização", name -> {
                    SavedViews saved = views(module);
                    if ("graph".equals(module)) {
                        keepGraphChoices(saved);
                    }
                    saved.saveAs(name);
                    Track track = main.editor.track();
                    main.attempt(() -> main.vault.saveTrack(track));
                    applyView(module);
                }, back)
                : io.github.luanfrombrazil.kvasir.ui.InlineName.rename(renaming.name(), name -> {
                    views(module).rename(renaming.id(), name);
                    Track track = main.editor.track();
                    main.attempt(() -> main.vault.saveTrack(track));
                }, back);
        field.setPrefColumnCount(14);
        main.viewTools.getChildren().setAll(field, main.filterButton);
        field.requestFocus();
    }

    /** The filter of the view shown, under its button; each change applies at once. */
    void toggleFilter() {
        if (main.filterPopup != null && main.filterPopup.isShowing()) {
            main.filterPopup.hide();
            return;
        }
        String module = filteredModule();
        if (module == null || main.editor == null) {
            return;
        }
        io.github.luanfrombrazil.kvasir.filter.FilterPanel panel = new io.github.luanfrombrazil.kvasir.filter.FilterPanel(
                FilterBridge.fields(main.editor.track()), views(module).current().filter(),
                filter -> changeView(module, view -> view.withFilter(filter)), null);
        panel.getStylesheets().setAll(main.getScene() == null ? List.of() : main.getScene().getStylesheets());
        main.filterPopup = new javafx.stage.Popup();
        main.filterPopup.setAutoHide(true);
        main.filterPopup.setAnchorLocation(javafx.stage.PopupWindow.AnchorLocation.CONTENT_TOP_RIGHT);
        main.filterPopup.getContent().setAll(panel);
        // The lists of a rule keep Esc to themselves, even when they are closed.
        main.filterPopup.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE && !(panel.getScene().getFocusOwner()
                    instanceof javafx.scene.control.ComboBoxBase<?> list && list.isShowing())) {
                main.filterPopup.hide();
                e.consume();
            }
        });
        javafx.geometry.Bounds box = main.filterButton.localToScreen(main.filterButton.getBoundsInLocal());
        main.filterPopup.show(main.filterButton, box.getMaxX(), box.getMaxY() + 6);
    }

    /** For tests: the filter panel when it is open. */
    io.github.luanfrombrazil.kvasir.filter.FilterPanel filterPanel() {
        return main.filterPopup != null && main.filterPopup.isShowing()
                ? (io.github.luanfrombrazil.kvasir.filter.FilterPanel) main.filterPopup.getContent().getFirst() : null;
    }

    /** A card dropped on a column takes its value, with undo; the state counts as the user's choice. */
    void moveCard(String cardId, String columnId) {
        Card card = main.cardIn(cardId);
        KanbanBridge.Grouping by = main.grouping.getValue();
        if (card == null || by == null) {
            return;
        }
        main.attempt(() -> {
            setValue(card, by, columnId);
            main.afterEdit();
        });
    }

    private void setValue(Card card, KanbanBridge.Grouping by, String value) throws IOException {
        switch (by.kind()) {
            case STATE -> main.editor.setState(card, value);
            case TYPE -> {
                if (value != null) {
                    main.editor.setShape(card, io.github.luanfrombrazil.kvasir.card.CardShape.fromKey(value));
                }
            }
            case SELECTION -> main.editor.setSelection(card, by.selectionId(), value);
        }
    }

    /** The + of a column, or Novo card: a card at the root of the level, already in that column. */
    void createCardIn(String columnId) {
        if (main.editor == null) {
            main.status.setText("Crie uma trilha antes de criar cards.");
            return;
        }
        KanbanBridge.Grouping by = main.grouping.getValue();
        main.attempt(() -> {
            Card card = main.editor.createCard("Novo card", null);
            if (columnId != null && by != null) {
                setValue(card, by, columnId);
            }
            main.afterEdit();
            main.showNewCard(card, MainView.NewCardPlace.KANBAN);
        });
    }

    /** From this far from the eye, in pixels, it starts to show; nearer than EYE_FULL it is whole. */
    static final double EYE_REACH = 320;
    static final double EYE_FULL = 70;

    /** The eye's opacity for the mouse at that distance: the nearer, the clearer (item 17). */
    static double eyeOpacity(double distance) {
        if (distance <= EYE_FULL) {
            return 1;
        }
        if (distance >= EYE_REACH) {
            return 0;
        }
        return 1 - (distance - EYE_FULL) / (EYE_REACH - EYE_FULL);
    }
    private final Button eye = new Button();
    private final javafx.animation.FadeTransition eyeFade = new javafx.animation.FadeTransition(javafx.util.Duration.millis(180), eye);
    private final javafx.animation.PauseTransition eyeLinger = new javafx.animation.PauseTransition(javafx.util.Duration.seconds(1.2));

    /**
     * The eye floats in a corner of the infinite space, with the display, the layout and the
     * backdrop. It shows as the mouse comes near its corner, clearer the nearer it is, fades out
     * while cards are being handled, and fades away a moment after the mouse leaves the space.
     */
    void floatingEye() {
        eye.setGraphic(io.github.luanfrombrazil.kvasir.ui.Icons.icon("eye", 18));
        eye.getStyleClass().add("floating-eye");
        eye.setTooltip(new javafx.scene.control.Tooltip("Exibição"));
        eye.setAccessibleText("Exibição");
        eye.setFocusTraversable(false);
        eye.setOpacity(0);
        eye.setMouseTransparent(true);
        eye.setOnAction(e -> showMenu(eye, eyeMenu(), javafx.geometry.Side.TOP));
        StackPane.setAlignment(eye, javafx.geometry.Pos.BOTTOM_RIGHT);
        StackPane.setMargin(eye, new Insets(0, 18, 18, 0));
        main.graphArea.getChildren().add(eye);
        eyeLinger.setOnFinished(e -> fadeEye(false));
        main.graphArea.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_MOVED, e -> {
            double dx = main.graphArea.getWidth() - 18 - 20 - e.getX();
            double dy = main.graphArea.getHeight() - 18 - 20 - e.getY();
            // The opacity follows the distance at once; past the reach it is simply gone.
            double opacity = eyeOpacity(Math.hypot(dx, dy));
            eyeLinger.stop();
            eyeFade.stop();
            eye.setOpacity(opacity);
            eye.setMouseTransparent(opacity < 0.3);
        });
        // Handling cards (dragging them, connecting, moving the space) hides it at once.
        main.graphArea.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_DRAGGED, e -> {
            eyeLinger.stop();
            fadeEye(false);
        });
        main.graphArea.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_EXITED, e -> eyeLinger.playFromStart());
    }

    private void fadeEye(boolean show) {
        double target = show ? 1 : 0;
        if (eye.getOpacity() == target && eyeFade.getStatus() != javafx.animation.Animation.Status.RUNNING) {
            return;
        }
        eyeFade.stop();
        eyeFade.setFromValue(eye.getOpacity());
        eyeFade.setToValue(target);
        eye.setMouseTransparent(!show);
        eyeFade.playFromStart();
    }

    /** Exibição, Disposição and Fundo, in one menu. */
    private List<javafx.scene.control.MenuItem> eyeMenu() {
        List<javafx.scene.control.MenuItem> items = new ArrayList<>(List.of(heading("Exibição")));
        javafx.scene.control.CheckMenuItem connections = new javafx.scene.control.CheckMenuItem("Conexões");
        connections.setSelected(main.explorerPane.showsConnections);
        connections.setOnAction(a -> {
            main.explorerPane.showsConnections = connections.isSelected();
            main.graphView.setShowConnections(main.explorerPane.showsConnections);
            keepDisplay(d -> d.withConnections(main.explorerPane.showsConnections));
        });
        javafx.scene.control.CheckMenuItem links = new javafx.scene.control.CheckMenuItem("Links");
        links.setSelected(main.explorerPane.showsLinks);
        links.setOnAction(a -> {
            main.explorerPane.showsLinks = links.isSelected();
            main.graphView.setShowLinks(main.explorerPane.showsLinks);
            keepDisplay(d -> d.withLinks(main.explorerPane.showsLinks));
        });
        items.add(connections);
        items.add(links);
        items.add(new javafx.scene.control.SeparatorMenuItem());
        items.add(heading("Disposição"));
        ToggleGroup layoutGroup = new ToggleGroup();
        for (Layout option : main.layouts) {
            javafx.scene.control.RadioMenuItem item = new javafx.scene.control.RadioMenuItem(option.name());
            item.setToggleGroup(layoutGroup);
            item.setSelected(option == main.graphView.currentLayout());
            item.setOnAction(a -> chooseLayout(option));
            items.add(item);
        }
        items.add(new javafx.scene.control.SeparatorMenuItem());
        items.add(heading("Fundo"));
        ToggleGroup backdropGroup = new ToggleGroup();
        for (Backdrop option : Backdrops.ALL) {
            javafx.scene.control.RadioMenuItem item = new javafx.scene.control.RadioMenuItem(option.name());
            item.setToggleGroup(backdropGroup);
            item.setSelected(option == currentBackdrop);
            item.setOnAction(a -> chooseBackdrop(option));
            items.add(item);
        }
        items.add(new javafx.scene.control.SeparatorMenuItem());
        javafx.scene.control.MenuItem compose = new javafx.scene.control.MenuItem("Compor documento");
        compose.setDisable(main.editor == null);
        compose.setOnAction(a -> main.home.composeDocument());
        items.add(compose);
        return items;
    }
}
