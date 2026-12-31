package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.PropertyKind;
import io.github.luanfrombrazil.kvasir.shell.Shortcuts;
import io.github.luanfrombrazil.kvasir.ui.Menus;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A página inicial, Ir para arquivo, Buscar livro e Comandos: o que se abre de qualquer lugar para achar um card, um livro ou uma ação. */
final class HomeController {

    private final MainView main;

    HomeController(MainView main) {
        this.main = main;
    }

    io.github.luanfrombrazil.kvasir.home.HomeView.Actions homeActions() {
        return new io.github.luanfrombrazil.kvasir.home.HomeView.Actions() {
            @Override
            public void newNote() {
                main.fromHome(HomeController.this::newNote);
            }

            @Override
            public void newTrack() {
                main.fromHome(main.tracks::createTrack);
            }

            @Override
            public void today() {
                main.fromHome(main::openTodayNote);
            }

            @Override
            public void goToFile() {
                main.fromHome(HomeController.this::goToFileSearch);
            }

            @Override
            public void commands() {
                main.fromHome(() -> showCommands(main.homeView));
            }

            @Override
            public void openCard(String id) {
                main.fromHome(() -> openCardNote(id));
            }

            @Override
            public void openBook(String id) {
                main.fromHome(() -> main.library.openBook(id));
            }
        };
    }

    /** Nova nota: a card at the root of the open track, with its title ready to be typed. */
    void newNote() {
        if (main.editor == null) {
            main.tracks.createTrack();
            return;
        }
        main.showView("graph");
        main.createCardInTrack(main.editor.track());
    }

    /** Ctrl Espaço, Ir para arquivo: the runner, a box in the middle of the window that finds cards and passages of notes in every track. */
    final javafx.stage.Popup runner = new javafx.stage.Popup();

    void goToFileSearch() {
        if (main.getScene() == null) {
            return;
        }
        javafx.stage.Window window = main.getScene().getWindow();
        main.searchPanel.getStylesheets().setAll(main.getScene().getStylesheets());
        runner.show(window, window.getX() + (window.getWidth() - 560) / 2, window.getY() + 120);
        main.searchPanel.focusField();
    }

    /** Compor documento, from the cards selected in the graph. */
    void composeDocument() {
        if (main.editor == null) {
            return;
        }
        List<String> selected = main.selectedCards();
        main.showView("graph");
        main.closeCardEditor();
        main.workspace.setRight(null);
        main.composer.start(main.editor.track(), main.editor.level(),
                main.editor.parent() == null ? main.editor.track().name() : main.editor.parent().title(), selected);
    }

    private static io.github.luanfrombrazil.kvasir.bibliography.BookSource bookSource =
            new io.github.luanfrombrazil.kvasir.bibliography.OnlineBooks();

    /** For tests: what answers instead of the network. */
    static void useBookSource(io.github.luanfrombrazil.kvasir.bibliography.BookSource source) {
        bookSource = source;
    }

    private final javafx.stage.Popup librarySearch = new javafx.stage.Popup();

    /** Buscar livro: for a card, what is picked joins its bibliography; with no card, it opens. */
    void searchLibrary(Card card, String text) {
        if (main.getScene() == null || main.editor == null) {
            return;
        }
        io.github.luanfrombrazil.kvasir.bibliography.LibrarySearch panel =
                new io.github.luanfrombrazil.kvasir.bibliography.LibrarySearch(
                        card == null ? main.editor.track().name() : card.title(), text,
                        new io.github.luanfrombrazil.kvasir.bibliography.LibrarySearch.Host() {
            @Override
            public List<io.github.luanfrombrazil.kvasir.bibliography.LibrarySearch.Row> works() {
                Map<String, Integer> uses = main.bibliography.uses();
                var mine = card == null ? null : card.property(
                        io.github.luanfrombrazil.kvasir.property.BibliographyProperty.class).orElse(null);
                return main.bibliography.works().stream()
                        .map(work -> new io.github.luanfrombrazil.kvasir.bibliography.LibrarySearch.Row(work,
                                uses.getOrDefault(work.id(), 0), mine != null && mine.has(work.id()),
                                main.library.covers.containsKey(work.id()) ? main.library.covers.get(work.id()).toUri().toString() : null))
                        .toList();
            }

            @Override
            public List<io.github.luanfrombrazil.kvasir.bibliography.Reference> online(String query) throws IOException {
                return bookSource.find(query);
            }

            @Override
            public void pick(io.github.luanfrombrazil.kvasir.bibliography.Reference work) {
                librarySearch.hide();
                if (card == null) {
                    main.notes.openWork(work.id());
                } else {
                    link(work);
                }
            }

            @Override
            public void add(io.github.luanfrombrazil.kvasir.bibliography.Reference work) {
                main.attempt(() -> main.bibliography.add(work));
                if (card != null) {
                    link(work);
                }
            }

            private void link(io.github.luanfrombrazil.kvasir.bibliography.Reference work) {
                main.attempt(() -> {
                    main.editor.add(card, PropertyKind.BIBLIOGRAPHY, p -> p.add(new io.github.luanfrombrazil.kvasir.property.BibliographyProperty.Work(
                            work.id(), work.title(), work.author(), false)));
                    main.afterEdit();
                });
                if (main.cardEditor != null && main.cardEditor.card() == card) {
                    main.cardEditor.refresh();
                }
            }

            @Override
            public void remove(io.github.luanfrombrazil.kvasir.bibliography.Reference work) {
                main.attempt(() -> main.bibliography.remove(work.id()));
                if (main.cardEditor != null) {
                    main.cardEditor.refresh();
                }
            }

            @Override
            public void close() {
                librarySearch.hide();
            }
        });
        // Over the whole window, which goes dark; a click outside the box closes it.
        StackPane shade = new StackPane(panel);
        shade.getStyleClass().addAll("root", "library-search-shade");
        shade.getStylesheets().setAll(main.getScene().getStylesheets());
        shade.setPrefSize(main.getWidth(), main.getHeight());
        StackPane.setAlignment(panel, javafx.geometry.Pos.TOP_CENTER);
        StackPane.setMargin(panel, new Insets(90, 0, 0, 0));
        shade.setOnMouseClicked(e -> {
            if (e.getTarget() == shade) {
                librarySearch.hide();
            }
        });
        librarySearch.setAutoHide(true);
        librarySearch.getContent().setAll(shade);
        javafx.geometry.Bounds box = main.localToScreen(main.getBoundsInLocal());
        librarySearch.show(main, box.getMinX(), box.getMinY());
        panel.focusField();
    }

    /** Comandos: every action of the app in one menu. */
    void showCommands(javafx.scene.Node near) {
        List<javafx.scene.control.MenuItem> items = new ArrayList<>(List.of(ViewsController.heading("Comandos")));
        items.add(command("Nova nota", "Ctrl N", this::newNote));
        items.add(command("Nova trilha", "Ctrl Shift N", main.tracks::createTrack));
        items.add(command("Ir para arquivo", "Ctrl Space", this::goToFileSearch));
        for (var module : main.moduleBar.modules()) {
            if (module.kind() == io.github.luanfrombrazil.kvasir.shell.BarModule.Kind.VIEW && main.moduleBar.isShown(module.id())) {
                items.add(command("Abrir " + module.name(), module.shortcut() == null ? ""
                        : module.shortcut().getDisplayText().replace('+', ' '), () -> main.openModule(module)));
            }
        }
        if (main.editor != null) {
            items.add(command("Buscar livro", "", () -> searchLibrary(null, "")));
            items.add(command("Compor documento", "", this::composeDocument));
        }
        if (main.editor != null) {
            items.add(command("Preâmbulo da trilha", "", main::editPreamble));
        }
        items.add(command("Configurações", "", main::openSettings));
        // What the right-click menus offer here: the selected cards, the graph, the open tab (rule 7).
        List<javafx.scene.control.MenuItem> actions = new ArrayList<>(paletteActions());
        if (!actions.isEmpty()) {
            items.add(ViewsController.heading("Ações"));
            for (javafx.scene.control.MenuItem action : actions) {
                items.add(command(action.getText(), action.getAccelerator() == null ? "" : Shortcuts.text(action.getAccelerator()),
                        action::fire));
            }
        }
        javafx.scene.control.ContextMenu menu = new javafx.scene.control.ContextMenu();
        menu.getItems().setAll(items);
        javafx.geometry.Bounds box = near.localToScreen(near.getBoundsInLocal());
        if (box != null) {
            menu.show(near, box.getMinX() + box.getWidth() / 2 - 140, box.getMinY() + 150);
        }
    }

    /** The items of the menus that apply now, flattened for the palette. */
    List<javafx.scene.control.MenuItem> paletteActions() {
        List<javafx.scene.control.MenuItem> actions = new ArrayList<>();
        if (main.activeDoc == null && "graph".equals(main.openView) && main.editor != null) {
            actions.addAll(main.contextMenus.paletteItems());
        }
        if (main.activeDoc != null) {
            ContextMenus.flatten(main.tabItems(main.activeDoc.key()), "Aba › ", actions);
        }
        ContextMenus.flatten(List.of(Menus.item("Recolher tudo no explorador", main.explorerPane::collapseExplorer)), "", actions);
        ContextMenus.flatten(main.views.viewItems(), "", actions);
        return actions;
    }

    private static javafx.scene.control.MenuItem command(String name, String keys, Runnable action) {
        Label label = new Label(name);
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        Label hint = new Label(keys);
        hint.getStyleClass().add("menu-shortcut");
        HBox row = new HBox(10, label, space, hint);
        row.setMinWidth(280);
        javafx.scene.control.CustomMenuItem item = new javafx.scene.control.CustomMenuItem(row);
        item.setOnAction(e -> action.run());
        return item;
    }

    /** A card of the start page: its note opens straight away, in a tab, with the card beside it. */
    void openCardNote(String id) {
        java.util.Optional<MainView.Located> found = openLevelOf(id);
        if (found.isEmpty()) {
            return;
        }
        main.graphView.focusCard(id);
        main.notes.openNoteEditor(found.get().card());
    }

    /** Opens the track and the level where the card lives, when they are not the ones shown; empty when there is no such card. */
    java.util.Optional<MainView.Located> openLevelOf(String id) {
        java.util.Optional<MainView.Located> found = main.locate(id);
        found.ifPresent(where -> main.attempt(() -> {
            if (main.editor == null || main.editor.track() != where.track()) {
                main.openTrack(where.track());
            }
            if (main.editor.parent() != where.parent()) {
                main.editor.open(where.parent());
                main.showLevel(true);
            }
        }));
        return found;
    }

    /** Clicking a card of the start page or of the search: its track opens and the camera flies to it. */
    void openCardInGraph(String id) {
        if (openLevelOf(id).isEmpty()) {
            return;
        }
        main.showView("graph");
        main.graphView.focusCard(id);
    }
}
