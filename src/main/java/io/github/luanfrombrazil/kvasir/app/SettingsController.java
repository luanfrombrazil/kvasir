package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.calendar.CalendarView;
import io.github.luanfrombrazil.kvasir.flashcard.FlashcardSettings;
import io.github.luanfrombrazil.kvasir.graph.layout.Layout;
import io.github.luanfrombrazil.kvasir.graph.view.WheelKeys;
import io.github.luanfrombrazil.kvasir.graph.view.backdrop.Backdrop;
import io.github.luanfrombrazil.kvasir.graph.view.backdrop.Backdrops;
import io.github.luanfrombrazil.kvasir.note.NoteDocument;
import io.github.luanfrombrazil.kvasir.note.NoteEditorPane;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Icons;
import io.github.luanfrombrazil.kvasir.ui.Menus;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Map;

/** Configurações (D-117): its window, its pages and the track its group Trilha is about. */
final class SettingsController {

    private final MainView main;
    private final Vault vault;
    private SettingsWindow settingsWindow;
    /** The track whose states and preamble the settings show. */
    private Track settingsTrack;

    SettingsController(MainView main, Vault vault) {
        this.main = main;
        this.vault = vault;
    }

    /** Configurações in its own window, at that category, for that track when it has one. */
    void open(String category, Track track) {
        if (track != null) {
            settingsTrack = track;
        }
        if (settingsWindow == null) {
            Map<String, java.util.function.Supplier<Node>> pages = new java.util.LinkedHashMap<>();
            pages.put(SettingsWindow.GENERAL, this::generalPage);
            pages.put(SettingsWindow.STATES, () -> trackPage(this::statesPage));
            // Editor and LaTeX are one page: what the main.editor does, then how the notes compile.
            pages.put(SettingsWindow.EDITOR, () -> new VBox(14, editorPage(), SettingsPages.heading("LaTeX"),
                    SettingsPages.latexPage(main::saveSettings)));
            pages.put(SettingsWindow.NOTE, () -> trackPage(this::latexPage));
            pages.put(SettingsWindow.ACTIONS, this::actionsPage);
            pages.put(SettingsWindow.DEFAULT_VIEW, this::defaultViewPage);
            pages.put(SettingsWindow.GRAPH, this::graphPage);
            pages.put(SettingsWindow.CALENDAR, this::calendarPage);
            pages.put(SettingsWindow.FLASHCARDS, this::flashcardsPage);
            pages.put(SettingsWindow.MODULES, this::modulesPage);
            pages.put(SettingsWindow.LIBRARY, main.library::libraryOption);
            pages.put(SettingsWindow.AI, () -> main.ai.page(java.nio.file.Path.of(System.getProperty("user.home"))));
            pages.put(SettingsWindow.APPEARANCE, this::appearancePage);
            pages.put(SettingsWindow.SHORTCUTS, this::shortcutsPage);
            settingsWindow = new SettingsWindow(main.getScene().getWindow(), main.getScene().getStylesheets(), pages,
                    this::settingsShown, this::trackChoice);
        }
        settingsWindow.show(category);
    }

    /** The page of a module is in Configurações only while the module is on the bar. */
    private boolean settingsShown(String category) {
        return switch (category) {
            case SettingsWindow.GRAPH -> main.moduleBar.isShown("graph");
            case SettingsWindow.CALENDAR -> main.moduleBar.isShown(MainView.CALENDAR);
            case SettingsWindow.FLASHCARDS -> main.moduleBar.isShown(MainView.DECK);
            default -> true;
        };
    }

    /** For tests: the settings window, once it was opened. */
    SettingsWindow window() {
        return settingsWindow;
    }

    /** The track the settings show: the one chosen there, or the open one, or the first. */
    private Track settingsTrack() {
        if (settingsTrack == null || !vault.tracks().contains(settingsTrack)) {
            settingsTrack = main.editor != null ? main.editor.track() : vault.tracks().isEmpty() ? null : vault.tracks().getFirst();
        }
        return settingsTrack;
    }

    /** The trilha the group Trilha of Configurações is about, under its title; none without trilhas. */
    private Node trackChoice() {
        Track track = settingsTrack();
        if (track == null) {
            return null;
        }
        ComboBox<Track> choice = new ComboBox<>();
        choice.getItems().setAll(vault.tracks());
        choice.setConverter(MainView.named(Track::name));
        choice.setValue(track);
        choice.getStyleClass().add("chip");
        choice.setOnAction(e -> {
            if (choice.getValue() != null && choice.getValue() != settingsTrack) {
                settingsTrack = choice.getValue();
                settingsWindow.refresh();
            }
        });
        return choice;
    }

    /** A page about one track: the page of the trilha chosen, or a way to make the first. */
    private Node trackPage(java.util.function.Function<Track, Node> page) {
        Track track = settingsTrack();
        if (track == null) {
            Button add = new Button("Nova trilha", Icons.icon("plus", 16));
            add.getStyleClass().addAll("empty-state-button", "settings-empty");
            add.setOnAction(e -> {
                settingsWindow.hide();
                main.tracks.createTrack();
            });
            return new VBox(add);
        }
        return page.apply(track);
    }

    /** Editor: the Vim mode of the note main.editor. */
    private Node editorPage() {
        CheckBox vim = new CheckBox();
        vim.setSelected(NoteEditorPane.vimOn());
        vim.setOnAction(e -> {
            NoteEditorPane.setVimOn(vim.isSelected());
            if (main.noteEditor != null) {
                main.noteEditor.vimChanged();
            }
            main.saveSettings();
        });
        CheckBox suggestions = new CheckBox();
        suggestions.setSelected(!GhostPause.hidden(System.currentTimeMillis()));
        suggestions.setOnAction(e -> {
            if (suggestions.isSelected()) {
                GhostPause.show();
            } else {
                GhostPause.hide(System.currentTimeMillis(), null);
            }
            main.graphView.setGhosts(main.suggestions.ghosts());
            main.graphView.setNoteGhosts(main.suggestions.noteGhosts());
            main.saveSettings();
        });
        return new VBox(0, SettingsPages.row("Modo Vim", vim), SettingsPages.row("Sugestões de cards", suggestions));
    }

    /** Ações (D-118): what the double click and Enter do on each type, on a file and on a deck. */
    private Node actionsPage() {
        VBox page = new VBox(14);
        for (CardActions.Target target : CardActions.Target.values()) {
            List<CardActions.Action> options = target.options();
            page.getChildren().add(SettingsPages.row(target.title(), SettingsPages.segmented(options,
                    options.stream().map(CardActions.Action::title).toList(), CardActions.of(target), List.of(),
                    action -> {
                        CardActions.set(target, action);
                        main.saveSettings();
                    })));
        }
        return page;
    }

    /** Geral: the vault, the author of the notes, what a dropped file does, the orphan notes. */
    private Node generalPage() {
        Label root = new Label(vault.root().toString());
        root.getStyleClass().add("settings-path");
        root.setTextOverrun(javafx.scene.control.OverrunStyle.LEADING_ELLIPSIS);
        root.setMinWidth(0);
        TextField author = new TextField(NoteDocument.author());
        author.setPrefColumnCount(18);
        Runnable keepAuthor = () -> {
            if (!author.getText().strip().equals(NoteDocument.author())) {
                NoteDocument.setAuthor(author.getText());
                main.saveSettings();
            }
        };
        author.setOnAction(e -> keepAuthor.run());
        author.focusedProperty().addListener((o, was, now) -> {
            if (!now) {
                keepAuthor.run();
            }
        });
        HBox drop = SettingsPages.segmented(List.of(MainView.FileDrop.values()),
                java.util.Arrays.stream(MainView.FileDrop.values()).map(MainView.FileDrop::toString).toList(), main.fileDrop, List.of(),
                chosen -> {
                    main.fileDrop = chosen;
                    main.saveSettings();
                });
        CheckBox inner = new CheckBox();
        inner.setSelected(main.showInnerCards);
        inner.setOnAction(e -> {
            main.showInnerCards = inner.isSelected();
            main.explorerPane.rebuildExplorer();
            main.saveSettings();
        });
        List<SettingsPages.Orphan> orphans = SettingsPages.orphans(vault.tracks(), vault::notePath);
        Label count = new Label(String.valueOf(orphans.size()));
        count.getStyleClass().add("settings-path");
        HBox orphansRow = SettingsPages.row("Propriedades órfãs", count);
        orphansRow.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("alert"), !orphans.isEmpty());
        return new VBox(0, SettingsPages.row("Pasta do acervo", root),
                SettingsPages.row("Autor padrão", author),
                SettingsPages.row("Ao adicionar arquivos", drop),
                SettingsPages.row("Cards internos no explorador", inner),
                SettingsPages.githubToken(token -> {
                    try {
                        return new io.github.luanfrombrazil.kvasir.project.GitHubSource().check(token);
                    } catch (java.io.IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                }), orphansRow,
                SettingsPages.orphansList(orphans, this::relink));
    }

    /** Religar: the user picks the note that is the card's now; the card points at it from then on. */
    private void relink(SettingsPages.Orphan orphan) {
        javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
        chooser.setTitle("Nota de " + orphan.card().title());
        chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Nota", "*.tex", "*.md"));
        java.nio.file.Path folder = vault.notePath(orphan.card()).getParent();
        while (folder != null && !java.nio.file.Files.isDirectory(folder)) {
            folder = folder.getParent();
        }
        if (folder != null && folder.startsWith(vault.root())) {
            chooser.setInitialDirectory(folder.toFile());
        }
        java.io.File chosen = chooser.showOpenDialog(main.getScene().getWindow());
        if (chosen == null) {
            return;
        }
        java.nio.file.Path note = chosen.toPath().toAbsolutePath();
        if (!note.startsWith(vault.root().toAbsolutePath())) {
            main.status.setText("A nota precisa estar dentro do acervo.");
            return;
        }
        main.attempt(() -> {
            orphan.card().setNotePath(vault.root().toAbsolutePath().relativize(note).toString().replace('\\', '/'));
            vault.saveCards(orphan.track(), List.of(orphan.card()));
            optionsChanged();
            settingsWindow.refresh();
        });
    }

    /** After a change made in Configurações: the open level and the explorer show it. */
    private void optionsChanged() {
        if (main.editor != null) {
            main.afterEdit();
        } else {
            main.explorerPane.rebuildExplorer();
        }
    }

    private Node statesPage(Track track) {
        return SettingsPages.statesPage(track, new TrackOptions(vault, track), change -> main.attempt(() -> {
            change.run();
            optionsChanged();
        }), () -> settingsWindow.refresh());
    }

    /** LaTeX: the track's preamble, what comes before the document in every note (D-78). */
    private Node latexPage(Track track) {
        HBox format = SettingsPages.segmented(List.of("md", "tex"), List.of(".md", ".tex"),
                io.github.luanfrombrazil.kvasir.vault.Vault.noteFormat(track).id(), List.of(),
                chosen -> main.attempt(() -> {
                    track.setNoteFormat(chosen);
                    vault.saveTrack(track);
                }));
        TextArea text = new TextArea(track.preamble());
        text.setPrefRowCount(18);
        Button save = new Button("Salvar");
        save.setDisable(true);
        text.textProperty().addListener((o, was, now) -> save.setDisable(now.equals(track.preamble())));
        save.setOnAction(e -> main.attempt(() -> {
            track.setPreamble(text.getText());
            vault.saveTrack(track);
            save.setDisable(true);
        }));
        return new VBox(8, SettingsPages.row("Formato da nota", format), SettingsPages.row("Preâmbulo", null), text, save);
    }

    /** Visualização padrão: what a track without its own display shows, and a new track starts with. */
    private Node defaultViewPage() {
        ComboBox<Layout> layout = new ComboBox<>();
        layout.getItems().setAll(main.layouts);
        layout.setConverter(MainView.named(Layout::name));
        layout.setValue(main.layouts.stream().filter(l -> l.name().equals(main.defaultDisplay.layout())).findFirst()
                .orElse(main.layouts.getFirst()));
        layout.setOnAction(e -> {
            main.defaultDisplay = main.defaultDisplay.withLayout(layout.getValue().name());
            main.saveSettings();
        });
        ComboBox<Backdrop> backdrop = new ComboBox<>();
        backdrop.getItems().setAll(Backdrops.ALL);
        backdrop.setConverter(MainView.named(Backdrop::name));
        backdrop.setValue(Backdrops.ALL.stream().filter(b -> b.name().equals(main.defaultDisplay.backdrop())).findFirst()
                .orElse(Backdrops.DEFAULT));
        backdrop.setOnAction(e -> {
            main.defaultDisplay = main.defaultDisplay.withBackdrop(backdrop.getValue().name());
            main.saveSettings();
        });
        CheckBox connections = new CheckBox("Conexões");
        connections.setSelected(main.defaultDisplay.connections() == null || main.defaultDisplay.connections());
        connections.setOnAction(e -> {
            main.defaultDisplay = main.defaultDisplay.withConnections(connections.isSelected());
            main.saveSettings();
        });
        CheckBox links = new CheckBox("Links");
        links.setSelected(main.defaultDisplay.links() == null || main.defaultDisplay.links());
        links.setOnAction(e -> {
            main.defaultDisplay = main.defaultDisplay.withLinks(links.isSelected());
            main.saveSettings();
        });
        return new VBox(10, labeled("Disposição", layout), labeled("Fundo", backdrop), connections, links);
    }

    private Node calendarPage() {
        ComboBox<CalendarView.Mode> mode = new ComboBox<>();
        mode.getItems().setAll(CalendarView.Mode.values());
        mode.setConverter(MainView.named(m -> m == CalendarView.Mode.WEEK ? "Semana" : "Mês"));
        mode.setValue(main.calendarView.mode());
        mode.setOnAction(e -> {
            main.calendarView.setMode(mode.getValue());
            main.saveSettings();
        });
        VBox shown = new VBox(6);
        for (Track track : vault.tracks()) {
            CheckBox box = new CheckBox(track.name());
            box.setSelected(!main.hiddenCalendars.contains(track.id()));
            box.setOnAction(e -> main.calendar.trackShown(track.id(), box.isSelected()));
            shown.getChildren().add(box);
        }
        return new VBox(10, labeled("Visualização", mode), labeled("Trilhas no calendário", shown));
    }

    private Node modulesPage() {
        VBox page = new VBox(6);
        for (var module : main.moduleBar.modules()) {
            if (MainView.SETTINGS.equals(module.id())) {
                continue;
            }
            CheckBox box = new CheckBox(module.name());
            box.setSelected(main.moduleBar.isShown(module.id()));
            box.setOnAction(e -> {
                main.moduleBar.setHidden(module.id(), !box.isSelected());
                settingsWindow.categoriesChanged();
            });
            page.getChildren().add(box);
        }
        return page;
    }

    private Node appearancePage() {
        CheckBox bar = new CheckBox();
        bar.setSelected(main.barOnRight);
        bar.setOnAction(e -> {
            main.barOnRight = bar.isSelected();
            main.arrangeSides();
            main.saveSettings();
        });
        CheckBox panel = new CheckBox();
        panel.setSelected(main.panelOnRight);
        panel.setOnAction(e -> {
            main.panelOnRight = panel.isSelected();
            main.arrangeSides();
            main.saveSettings();
        });
        return SettingsPages.appearancePage(List.of(SettingsPages.row("Barra de módulos à direita", bar),
                SettingsPages.row("Painel lateral à direita", panel)), () -> main.attempt(() ->
                io.github.luanfrombrazil.kvasir.config.UserConfig.setTheme(io.github.luanfrombrazil.kvasir.ui.Themes.theme().id,
                        io.github.luanfrombrazil.kvasir.ui.Themes.contrast())));
    }

    private Node shortcutsPage() {
        CheckBox shown = new CheckBox();
        shown.setSelected(Menus.shortcutsShown());
        shown.setOnAction(e -> {
            Menus.setShortcutsShown(shown.isSelected());
            main.saveSettings();
        });
        return new VBox(14, SettingsPages.row("Mostrar nos menus", shown),
                SettingsPages.shortcutsPage(main::saveSettings));
    }

    /** Grafo: the arrows and the mouse wheel, then the numbers of the main.layouts under Avançado. */
    private Node graphPage() {
        VBox wheel = new VBox(14);
        Runnable[] drawWheel = new Runnable[1];
        drawWheel[0] = () -> {
            List<WheelKeys.Key> keys =
                    List.of(WheelKeys.Key.values());
            List<String> names = keys.stream().map(Object::toString).toList();
            wheel.getChildren().setAll(
                    SettingsPages.row("Mover na horizontal com a roda", SettingsPages.segmented(keys, names,
                            WheelKeys.horizontal(), List.of(), key -> {
                                WheelKeys.setHorizontal(key);
                                main.saveSettings();
                                drawWheel[0].run();
                            })),
                    SettingsPages.row("Mover na vertical com a roda", SettingsPages.segmented(keys, names,
                            WheelKeys.vertical(), List.of(), key -> {
                                WheelKeys.setVertical(key);
                                main.saveSettings();
                                drawWheel[0].run();
                            })),
                    SettingsPages.row("Zoom com a roda", SettingsPages.segmented(keys, names,
                            WheelKeys.zoom(), List.of(), key -> {
                                WheelKeys.setZoom(key);
                                main.saveSettings();
                                drawWheel[0].run();
                            })));
        };
        drawWheel[0].run();
        return GraphSettingsWindow.pane(main.layouts, main.parameters, main::onLayoutSetting, main::onViewSetting, wheel);
    }

    private static Node labeled(String text, Node control) {
        Label label = new Label(text);
        label.getStyleClass().add("label-text");
        return new VBox(6, label, control);
    }

    private Node flashcardsPage() {
        var settings = main.flashcardSettings;
        javafx.scene.control.Spinner<Integer> retention = new javafx.scene.control.Spinner<>(70, 99,
                (int) Math.round(settings.retention() * 100));
        retention.setEditable(true);
        retention.setPrefWidth(90);
        retention.setDisable(FlashcardSettings.SM2.equals(settings.scheduler()));
        retention.valueProperty().addListener((o, was, value) -> {
            main.flashcardSettings = main.flashcardSettings.withRetention(value / 100.0);
            main.saveSettings();
        });
        HBox scheduler = SettingsPages.segmented(
                List.of(FlashcardSettings.FSRS,
                        FlashcardSettings.SM2),
                List.of("FSRS", "SM-2"), settings.scheduler(), List.of(), chosen -> {
                    main.flashcardSettings = main.flashcardSettings.withScheduler(chosen);
                    retention.setDisable(FlashcardSettings.SM2.equals(chosen));
                    main.saveSettings();
                });
        scheduler.setMaxWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        javafx.scene.control.Spinner<Integer> fresh = new javafx.scene.control.Spinner<>(0, 9999, settings.newPerDay(), 5);
        fresh.setEditable(true);
        fresh.setPrefWidth(100);
        fresh.valueProperty().addListener((o, was, value) -> {
            main.flashcardSettings = main.flashcardSettings.withNewPerDay(value);
            main.saveSettings();
            main.deckController().show();
        });
        javafx.scene.control.Spinner<Integer> reviews = new javafx.scene.control.Spinner<>(0, 9999, settings.reviewsPerDay(), 10);
        reviews.setEditable(true);
        reviews.setPrefWidth(100);
        reviews.valueProperty().addListener((o, was, value) -> {
            main.flashcardSettings = main.flashcardSettings.withReviewsPerDay(value);
            main.saveSettings();
            main.deckController().show();
        });
        Label percent = new Label("%");
        HBox retentionRow = new HBox(6, retention, percent);
        retentionRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        return new VBox(10, labeled("Agendador", scheduler), labeled("Retenção desejada", retentionRow),
                labeled("Novos por dia", fresh), labeled("Revisões por dia", reviews));
    }
}
