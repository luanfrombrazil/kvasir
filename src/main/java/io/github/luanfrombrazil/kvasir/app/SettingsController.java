package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.calendar.CalendarSettings;
import io.github.luanfrombrazil.kvasir.calendar.CalendarView;
import io.github.luanfrombrazil.kvasir.flashcard.FlashcardSettings;
import io.github.luanfrombrazil.kvasir.graph.layout.Layout;
import io.github.luanfrombrazil.kvasir.graph.view.WheelKeys;
import io.github.luanfrombrazil.kvasir.graph.view.backdrop.Backdrop;
import io.github.luanfrombrazil.kvasir.graph.view.backdrop.Backdrops;
import io.github.luanfrombrazil.kvasir.note.NoteDocument;
import io.github.luanfrombrazil.kvasir.note.NoteEditorPane;
import io.github.luanfrombrazil.kvasir.project.GitHubSource;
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

import java.time.ZoneId;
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
            // One page for the trilha chosen at its top: states and selections, note, display, repository.
            pages.put(SettingsWindow.TRACK_PAGE, () -> trackPage(t -> new VBox(14,
                    SettingsPages.row("Trilha", trackChoice()),
                    SettingsPages.heading("Estados e seleções"), statesPage(t),
                    SettingsPages.heading("Nota"), latexPage(t),
                    SettingsPages.heading("Visualização"), viewPage(t),
                    SettingsPages.heading("Repositório"), repositoryRow(t.name(), main.vault.root().resolve(t.folder())))));
            // Editor and LaTeX are one page: what the main.editor does, then how the notes compile.
            pages.put(SettingsWindow.EDITOR, () -> new VBox(14, editorPage(), SettingsPages.heading("LaTeX"),
                    SettingsPages.latexPage(main::saveSettings)));
            // Ações and Atalhos are one page: what the double click and Enter do, then the keys.
            pages.put(SettingsWindow.ACTIONS, () -> new VBox(14, actionsPage(), SettingsPages.heading("Atalhos"),
                    shortcutsPage()));
            pages.put(SettingsWindow.GIT, this::gitPage);
            pages.put(SettingsWindow.NOTICES, this::noticesPage);
            pages.put(SettingsWindow.FOCUS, this::focusPage);
            pages.put(SettingsWindow.GRAPH, this::graphPage);
            pages.put(SettingsWindow.CALENDAR, this::calendarPage);
            pages.put(SettingsWindow.FLASHCARDS, this::flashcardsPage);
            pages.put(SettingsWindow.LIBRARY, () -> new javafx.scene.layout.VBox(18, main.library.libraryOption(),
                    PageStylesEditor.page(() -> main.library.readers.values()
                            .forEach(io.github.luanfrombrazil.kvasir.reader.ReaderView::restyle))));
            pages.put(SettingsWindow.AI, () -> main.ai.page(java.nio.file.Path.of(System.getProperty("user.home"))));
            pages.put(SettingsWindow.APPEARANCE, this::appearancePage);
            settingsWindow = new SettingsWindow(main.getScene().getWindow(), main.getScene().getStylesheets(), pages,
                    this::settingsShown);
        }
        settingsWindow.show(category);
    }

    /** The page of a module is in Configurações only while the module is on the bar. */
    private boolean settingsShown(String category) {
        return switch (category) {
            case SettingsWindow.GRAPH -> main.moduleBar.isShown("graph");
            case SettingsWindow.CALENDAR -> main.moduleBar.isShown(MainView.CALENDAR);
            case SettingsWindow.FLASHCARDS -> main.moduleBar.isShown(MainView.DECK);
            case SettingsWindow.FOCUS -> main.moduleBar.isShown(MainView.FOCUS);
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
        return new VBox(0, SettingsPages.row("Autor padrão", authorField()), SettingsPages.row("Modo Vim", vim),
                SettingsPages.row("Sugestões de cards", suggestions));
    }

    /** The author new notes are signed with. */
    private TextField authorField() {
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
        return author;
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

    /** Geral: the vault, what a dropped file does, the inner cards, then which modules are on the bar. */
    private Node generalPage() {
        Label root = new Label(vault.root().toString());
        root.getStyleClass().add("settings-path");
        root.setTextOverrun(javafx.scene.control.OverrunStyle.LEADING_ELLIPSIS);
        root.setMinWidth(0);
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
        VBox page = new VBox(14, new VBox(0, SettingsPages.row("Pasta do acervo", root),
                SettingsPages.row("Ao adicionar arquivos", drop),
                SettingsPages.row("Cards internos no explorador", inner)));
        if (main.updates != null) {
            page.getChildren().addAll(SettingsPages.heading("Atualização"), updateRows(main.updates));
        }
        page.getChildren().addAll(SettingsPages.heading("Exibição"), modulesList());
        return page;
    }

    /** The version running and the latest on GitHub, with Atualizar when it is newer: for whoever missed the notice. */
    private static Node updateRows(UpdateNotice updates) {
        Label running = new Label(updates.running().toString());
        running.getStyleClass().add("settings-path");
        Label latest = new Label("Verificando…");
        latest.getStyleClass().add("settings-path");
        Button install = new Button("Atualizar");
        install.setVisible(false);
        install.setManaged(false);
        updates.latest(found -> found.ifPresentOrElse(release -> {
            latest.setText(release.version().toString());
            install.setVisible(true);
            install.setManaged(true);
            install.setOnAction(e -> {
                install.setDisable(true);
                updates.download(release);
            });
        }, () -> latest.setText(running.getText())), failed -> latest.setText("Sem conexão"));
        HBox newest = new HBox(10, latest, install);
        newest.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        return new VBox(0, SettingsPages.row("Versão instalada", running), SettingsPages.row("Versão mais recente", newest));
    }

    private io.github.luanfrombrazil.kvasir.versions.VaultVersions versions() {
        return new io.github.luanfrombrazil.kvasir.versions.VaultVersions(vault.root(),
                io.github.luanfrombrazil.kvasir.config.UserConfig::githubTokenOrEnvironment, NoteDocument::author);
    }

    /**
     * Git: who signs the versions, the account (the GitHub token, on this page so it is not on
     * screen when the settings open), the news of the authors at the start, the message of a
     * version, the git to run, and the repository of the vault and of each trilha.
     */
    private Node gitPage() {
        var g = io.github.luanfrombrazil.kvasir.versions.GitSettings.current();
        java.util.function.Consumer<java.util.function.UnaryOperator<io.github.luanfrombrazil.kvasir.versions.GitSettings>> keep =
                change -> {
                    io.github.luanfrombrazil.kvasir.versions.GitSettings.set(change.apply(
                            io.github.luanfrombrazil.kvasir.versions.GitSettings.current()));
                    main.saveSettings();
                };
        TextField name = kept(g.name(), "Do git da máquina", text -> keep.accept(s -> s.withIdentity(text, s.email())));
        TextField email = kept(g.email(), "Do git da máquina", text -> keep.accept(s -> s.withIdentity(s.name(), text)));
        TextField message = kept(g.message(), io.github.luanfrombrazil.kvasir.versions.GitSettings.DEFAULT_MESSAGE,
                text -> keep.accept(s -> s.withMessage(text)));
        message.setPrefColumnCount(24);
        TextField executable = kept(g.executable(), "Encontrar sozinho", text -> keep.accept(s -> s.withExecutable(text)));
        Button pick = new Button("Escolher…");
        pick.setOnAction(e -> {
            javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
            chooser.setTitle("Executável do git");
            java.io.File chosen = chooser.showOpenDialog(pick.getScene().getWindow());
            if (chosen != null) {
                executable.setText(chosen.getAbsolutePath());
                keep.accept(s -> s.withExecutable(chosen.getAbsolutePath()));
            }
        });
        Label found = new Label(io.github.luanfrombrazil.kvasir.versions.Git.available() ? "✓" : "não encontrado");
        found.getStyleClass().add("settings-path");
        executable.focusedProperty().addListener((o, was, now) -> {
            if (!now) {
                found.setText(io.github.luanfrombrazil.kvasir.versions.Git.available() ? "✓" : "não encontrado");
            }
        });
        HBox executableRow = new HBox(8, found, executable, pick);
        executableRow.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        HBox token = SettingsPages.githubToken(secret -> {
            try {
                return new GitHubSource().check(secret);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        VBox repositories = new VBox(0, repositoryRow("Acervo geral", vault.root()));
        for (Track track : vault.tracks()) {
            repositories.getChildren().add(repositoryRow(track.name(), vault.root().resolve(track.folder())));
        }
        return new VBox(14,
                SettingsPages.heading("Identidade"), new VBox(0, SettingsPages.row("Nome", name),
                        SettingsPages.row("E-mail", email)),
                SettingsPages.heading("Conta"), new VBox(0, token),
                SettingsPages.heading("Versões"), new VBox(0,
                        SettingsPages.row("Ver novidades dos autores ao abrir", flag(g.checkOnOpen(),
                                v -> keep.accept(s -> s.withCheckOnOpen(v)))),
                        SettingsPages.row("Mensagem padrão", message),
                        SettingsPages.row("Executável do git", executableRow)),
                SettingsPages.heading("Repositórios"), repositories);
    }

    /** A text field kept when Enter is pressed or it is left. */
    private static TextField kept(String value, String prompt, java.util.function.Consumer<String> changed) {
        TextField field = new TextField(value);
        field.setPromptText(prompt);
        field.setPrefColumnCount(18);
        String[] last = {value};
        Runnable keep = () -> {
            String now = field.getText() == null ? "" : field.getText().strip();
            if (!now.equals(last[0])) {
                last[0] = now;
                changed.accept(now);
            }
        };
        field.setOnAction(e -> keep.run());
        field.focusedProperty().addListener((o, was, focused) -> {
            if (!focused) {
                keep.run();
            }
        });
        return field;
    }

    /**
     * The repository of the vault or of a trilha: the link it sends to and downloads from, kept
     * with Salvar; empty takes it away. Without versions yet there is nothing to set.
     */
    private Node repositoryRow(String name, java.nio.file.Path folder) {
        var versions = versions();
        if (!java.nio.file.Files.exists(folder.resolve(".git"))) {
            Label none = new Label("Sem versões");
            none.getStyleClass().add("settings-path");
            return SettingsPages.row(name, none);
        }
        String link = versions.remote(folder);
        TextField field = new TextField(link == null ? "" : link);
        field.setPromptText("https://…");
        field.setPrefColumnCount(28);
        Label result = new Label();
        result.getStyleClass().add("settings-path");
        Button save = new Button("Salvar");
        save.setDisable(true);
        field.textProperty().addListener((o, was, now) -> save.setDisable(now.strip().equals(
                java.util.Objects.requireNonNullElse(versions.remote(folder), ""))));
        Runnable keep = () -> {
            try {
                versions.setRemote(folder, field.getText());
                result.setText("✓");
                save.setDisable(true);
            } catch (java.io.IOException e) {
                result.setText(e.getMessage());
            }
        };
        save.setOnAction(e -> keep.run());
        field.setOnAction(e -> keep.run());
        HBox box = new HBox(8, result, field, save);
        box.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        return SettingsPages.row(name, box);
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

    /** Visualização: how the graph of the trilha chosen is shown; each trilha keeps its own. */
    private Node viewPage(Track track) {
        Track.Display own = track.display();
        Track.Display fallback = main.defaultDisplay;
        String layoutName = own.layout() != null ? own.layout() : fallback.layout();
        ComboBox<Layout> layout = new ComboBox<>();
        layout.getItems().setAll(main.layouts);
        layout.setConverter(MainView.named(Layout::name));
        layout.setValue(main.layouts.stream().filter(l -> l.name().equals(layoutName)).findFirst()
                .orElse(main.layouts.getFirst()));
        layout.setOnAction(e -> keepDisplay(track, d -> d.withLayout(layout.getValue().name())));
        String backdropName = own.backdrop() != null ? own.backdrop() : fallback.backdrop();
        ComboBox<Backdrop> backdrop = new ComboBox<>();
        backdrop.getItems().setAll(Backdrops.ALL);
        backdrop.setConverter(MainView.named(Backdrop::name));
        backdrop.setValue(Backdrops.ALL.stream().filter(b -> b.name().equals(backdropName)).findFirst()
                .orElse(Backdrops.DEFAULT));
        backdrop.setOnAction(e -> keepDisplay(track, d -> d.withBackdrop(backdrop.getValue().name())));
        CheckBox connections = new CheckBox();
        connections.setSelected(own.connections() != null ? own.connections()
                : fallback.connections() == null || fallback.connections());
        connections.setOnAction(e -> keepDisplay(track, d -> d.withConnections(connections.isSelected())));
        CheckBox links = new CheckBox();
        links.setSelected(own.links() != null ? own.links() : fallback.links() == null || fallback.links());
        links.setOnAction(e -> keepDisplay(track, d -> d.withLinks(links.isSelected())));
        return new VBox(0, SettingsPages.row("Disposição", layout), SettingsPages.row("Fundo", backdrop),
                SettingsPages.row("Conexões", connections), SettingsPages.row("Links", links));
    }

    /** Keeps the trilha's display, and shows it at once when the trilha is open. */
    private void keepDisplay(Track track, java.util.function.UnaryOperator<Track.Display> change) {
        if (main.editor != null && main.editor.track() == track) {
            Layout before = main.graphView.currentLayout();
            main.views.keepDisplay(change);
            main.views.applyDisplay(track);
            if (main.graphView.currentLayout() != before) {
                main.graphView.reorganize(main.graphView.currentLayout());
            }
            return;
        }
        track.setDisplay(change.apply(track.display()));
        main.attempt(() -> vault.saveTrack(track));
    }

    /** Calendário: the view it opens in, the week, the hours, the new dates, what it shows, the trilhas. */
    private Node calendarPage() {
        var c = CalendarSettings.current();
        java.util.function.Consumer<java.util.function.UnaryOperator<CalendarSettings>> keep =
                change -> {
                    ZoneId before = CalendarSettings.appZone();
                    CalendarSettings.set(change.apply(
                            CalendarSettings.current()));
                    ZoneId after = CalendarSettings.appZone();
                    if (!before.equals(after)) {
                        main.day().zoneChanged(before, after);
                    }
                    main.saveSettings();
                    main.calendarView.refresh();
                };
        HBox mode = SettingsPages.segmented(List.of(CalendarView.Mode.values()), List.of("Mês", "Semana", "Dia"),
                main.calendarView.mode(), List.of(), chosen -> {
                    main.calendarView.setMode(chosen);
                    main.saveSettings();
                });
        HBox first = SettingsPages.segmented(List.of(java.time.DayOfWeek.SUNDAY, java.time.DayOfWeek.MONDAY),
                List.of("Domingo", "Segunda"), c.firstDay(), List.of(),
                chosen -> keep.accept(s -> s.withWeek(chosen, s.weekends())));
        HBox clock = SettingsPages.segmented(List.of(true, false), List.of("24 h", "AM/PM"), c.clock24(), List.of(),
                chosen -> keep.accept(s -> s.withClock(chosen, s.zone())));
        ComboBox<String> zone = new ComboBox<>();
        zone.getItems().add("");
        zone.getItems().addAll(java.time.ZoneId.getAvailableZoneIds().stream().sorted().toList());
        zone.setConverter(MainView.named(z -> z.isEmpty() ? "Do sistema (" + java.time.ZoneId.systemDefault() + ")" : z));
        zone.setValue(c.zone());
        zone.setVisibleRowCount(14);
        zone.setOnAction(e -> keep.accept(s -> s.withClock(s.clock24(), zone.getValue())));
        List<Integer> reminders = List.of(-1, 0, 5, 10, 15, 30, 60, 120, 24 * 60, 2 * 24 * 60, 7 * 24 * 60);
        ComboBox<Integer> reminder = new ComboBox<>();
        reminder.getItems().setAll(reminders);
        if (!reminders.contains(c.reminderMinutes())) {
            reminder.getItems().add(c.reminderMinutes());
        }
        reminder.setConverter(MainView.named(m -> m < 0 ? "Nenhum" : m == 0 ? "Na hora"
                : io.github.luanfrombrazil.kvasir.property.AlarmText.span(m) + " antes"));
        reminder.setValue(c.reminderMinutes());
        reminder.setOnAction(e -> keep.accept(s -> s.withReminder(reminder.getValue())));
        HBox overlap = SettingsPages.segmented(List.of(CalendarSettings.ALLOW,
                        CalendarSettings.HIGHLIGHT,
                        CalendarSettings.REFUSE),
                List.of("Permitir", "Destacar", "Recusar"), c.overlap(), List.of(),
                chosen -> keep.accept(s -> s.withOverlap(chosen)));
        VBox shown = new VBox(0);
        for (Track track : vault.tracks()) {
            CheckBox box = new CheckBox();
            box.setSelected(!main.hiddenCalendars.contains(track.id()));
            box.setOnAction(e -> main.calendar.trackShown(track.id(), box.isSelected()));
            shown.getChildren().add(SettingsPages.row(track.name(), box));
        }
        return new VBox(14, new VBox(0,
                SettingsPages.row("Visualização ao abrir", mode),
                SettingsPages.row("Primeiro dia da semana", first),
                SettingsPages.row("Fim de semana", flag(c.weekends(), v -> keep.accept(s -> s.withWeek(s.firstDay(), v)))),
                SettingsPages.row("Número da semana", flag(c.weekNumbers(), v -> keep.accept(s -> s.withShown(v, s.showDone())))),
                SettingsPages.row("Concluídos", flag(c.showDone(), v -> keep.accept(s -> s.withShown(s.weekNumbers(), v))))),
                SettingsPages.heading("Horas"), new VBox(0,
                SettingsPages.row("Início do dia de trabalho", spinner(0, 23, c.workStart(), 1,
                        v -> keep.accept(s -> s.withWorkHours(v, Math.max(v + 1, s.workEnd()))))),
                SettingsPages.row("Fim do dia de trabalho", spinner(1, 24, c.workEnd(), 1,
                        v -> keep.accept(s -> s.withWorkHours(Math.min(s.workStart(), v - 1), v)))),
                SettingsPages.row("Formato da hora", clock),
                SettingsPages.row("Fuso horário", zone),
                SettingsPages.row("Linha da hora atual", flag(c.nowLine(), v -> keep.accept(s -> s.withNowLine(v))))),
                SettingsPages.heading("Novas datas"), new VBox(0,
                SettingsPages.row("Duração (min)", spinner(5, 24 * 60, c.eventMinutes(), 15,
                        v -> keep.accept(s -> s.withEventMinutes(v)))),
                SettingsPages.row("Aviso", reminder),
                SettingsPages.row("Datas no mesmo horário", overlap)),
                SettingsPages.heading("Trilhas no calendário"), shown);
    }

    /** The modules of the bar, each on or off. */
    private Node modulesList() {
        VBox page = new VBox(0);
        for (var module : main.moduleBar.modules()) {
            if (MainView.SETTINGS.equals(module.id())) {
                continue;
            }
            CheckBox box = new CheckBox();
            box.setSelected(main.moduleBar.isShown(module.id()));
            box.setOnAction(e -> {
                main.moduleBar.setHidden(module.id(), !box.isSelected());
                settingsWindow.categoriesChanged();
            });
            page.getChildren().add(SettingsPages.row(module.name(), box));
        }
        return page;
    }

    /** Foco: the times of the pomodoro, what starts by itself, and the questions at the end. */
    private Node focusPage() {
        var focus = main.day().focus();
        var s = focus.settings();
        VBox page = new VBox(14);
        Runnable rebuild = () -> settingsWindow.refresh();
        page.getChildren().setAll(new VBox(0,
                SettingsPages.row("Duração da sessão (min)", spinner(5, io.github.luanfrombrazil.kvasir.focus.FocusSettings.MAX_TOTAL,
                        s.total(), 5, v -> focus.update(focus.settings().withTotal(v)))),
                SettingsPages.row("Foco (min)", spinner(1, 120, s.focus(), 5, v -> {
                    var n = focus.settings();
                    focus.update(n.withTimes(v, n.shortBreak(), n.longBreak(), n.longEvery()));
                })),
                SettingsPages.row("Pausa curta (min)", spinner(1, 60, s.shortBreak(), 1, v -> {
                    var n = focus.settings();
                    focus.update(n.withTimes(n.focus(), v, n.longBreak(), n.longEvery()));
                })),
                SettingsPages.row("Pausa longa (min)", spinner(1, 60, s.longBreak(), 5, v -> {
                    var n = focus.settings();
                    focus.update(n.withTimes(n.focus(), n.shortBreak(), v, n.longEvery()));
                })),
                SettingsPages.row("Pausa longa a cada (focos)", spinner(1, 12, s.longEvery(), 1, v -> {
                    var n = focus.settings();
                    focus.update(n.withTimes(n.focus(), n.shortBreak(), n.longBreak(), v));
                })),
                SettingsPages.row("Pular pausas curtas", flag(s.skipShort(), v -> {
                    var n = focus.settings();
                    focus.update(n.withFlags(v, n.autoBreaks(), n.autoFocus(), n.questionnaire(), n.sound()));
                })),
                SettingsPages.row("Começar pausas sozinho", flag(s.autoBreaks(), v -> {
                    var n = focus.settings();
                    focus.update(n.withFlags(n.skipShort(), v, n.autoFocus(), n.questionnaire(), n.sound()));
                })),
                SettingsPages.row("Começar focos sozinho", flag(s.autoFocus(), v -> {
                    var n = focus.settings();
                    focus.update(n.withFlags(n.skipShort(), n.autoBreaks(), v, n.questionnaire(), n.sound()));
                })),
                SettingsPages.row("Som ao trocar", flag(s.sound(), v -> {
                    var n = focus.settings();
                    focus.update(n.withFlags(n.skipShort(), n.autoBreaks(), n.autoFocus(), n.questionnaire(), v));
                })),
                SettingsPages.row("Questionário no fim", flag(s.questionnaire(), v -> {
                    var n = focus.settings();
                    focus.update(n.withFlags(n.skipShort(), n.autoBreaks(), n.autoFocus(), v, n.sound()));
                }))),
                SettingsPages.heading("Perguntas"), focus.questionsEditor(rebuild));
        return page;
    }

    /** Notificações: whether and how the notices come, and the sound of a notice, a break and a focus block. */
    private Node noticesPage() {
        var n = io.github.luanfrombrazil.kvasir.desk.NoticeSettings.current();
        java.util.function.Consumer<java.util.function.UnaryOperator<io.github.luanfrombrazil.kvasir.desk.NoticeSettings>> keep =
                change -> {
                    io.github.luanfrombrazil.kvasir.desk.NoticeSettings.set(change.apply(
                            io.github.luanfrombrazil.kvasir.desk.NoticeSettings.current()));
                    main.saveSettings();
                };
        javafx.scene.control.Slider volume = new javafx.scene.control.Slider(0, 100, n.volume());
        volume.setPrefWidth(180);
        volume.valueChangingProperty().addListener((o, was, changing) -> {
            if (!changing) {
                keep.accept(s -> s.withVolume((int) Math.round(volume.getValue())));
            }
        });
        volume.setOnMouseReleased(e -> keep.accept(s -> s.withVolume((int) Math.round(volume.getValue()))));
        VBox sounds = new VBox(0);
        for (var sound : io.github.luanfrombrazil.kvasir.desk.NoticeSettings.Sound.values()) {
            sounds.getChildren().add(SettingsPages.row(switch (sound) {
                case NOTICE -> "Aviso";
                case BREAK -> "Pausa";
                case FOCUS -> "Foco";
            }, soundChooser(sound, keep)));
        }
        return new VBox(14, new VBox(0,
                SettingsPages.row("Avisos de datas e lembretes", flag(n.enabled(),
                        v -> keep.accept(s -> s.withFlags(v, s.system(), s.holdInFocus(), s.noticeSound())))),
                SettingsPages.row("Notificação do sistema", flag(n.system(),
                        v -> keep.accept(s -> s.withFlags(s.enabled(), v, s.holdInFocus(), s.noticeSound())))),
                SettingsPages.row("Segurar durante o foco", flag(n.holdInFocus(),
                        v -> keep.accept(s -> s.withFlags(s.enabled(), s.system(), v, s.noticeSound())))),
                SettingsPages.row("Som no aviso", flag(n.noticeSound(),
                        v -> keep.accept(s -> s.withFlags(s.enabled(), s.system(), s.holdInFocus(), v)))),
                SettingsPages.row("Adiar (min)", spinner(1, 24 * 60, n.postpone(), 5,
                        v -> keep.accept(s -> s.withTimes(v, s.closeAfter())))),
                SettingsPages.row("Fechar sozinho depois de (s)", spinner(0, 600, n.closeAfter(), 5,
                        v -> keep.accept(s -> s.withTimes(s.postpone(), v))))),
                SettingsPages.heading("Sons"), new VBox(0, SettingsPages.row("Volume", volume)), sounds);
    }

    /** The file of a sound, to choose, hear and take away; none is the beep of the system. */
    private Node soundChooser(io.github.luanfrombrazil.kvasir.desk.NoticeSettings.Sound sound,
                              java.util.function.Consumer<java.util.function.UnaryOperator<io.github.luanfrombrazil.kvasir.desk.NoticeSettings>> keep) {
        String file = io.github.luanfrombrazil.kvasir.desk.NoticeSettings.current().file(sound);
        Label name = new Label(file.isEmpty() ? "Padrão" : java.nio.file.Path.of(file).getFileName().toString());
        name.getStyleClass().add("settings-path");
        name.setTextOverrun(javafx.scene.control.OverrunStyle.LEADING_ELLIPSIS);
        name.setMinWidth(0);
        name.setMaxWidth(220);
        Button choose = new Button("Escolher…");
        choose.setOnAction(e -> {
            javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
            chooser.setTitle("Som");
            chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Som",
                    "*.wav", "*.mp3", "*.aiff", "*.aif", "*.m4a"));
            java.io.File chosen = chooser.showOpenDialog(choose.getScene().getWindow());
            if (chosen != null) {
                keep.accept(s -> s.withFile(sound, chosen.getAbsolutePath()));
                settingsWindow.refresh();
            }
        });
        Button test = new Button("Ouvir");
        test.setOnAction(e -> io.github.luanfrombrazil.kvasir.desk.Sounds.play(sound, main.day().desk()));
        Button reset = new Button("Padrão");
        reset.setDisable(file.isEmpty());
        reset.setOnAction(e -> {
            keep.accept(s -> s.withFile(sound, ""));
            settingsWindow.refresh();
        });
        HBox box = new HBox(8, name, choose, test, reset);
        box.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        return box;
    }

    /** A number to type or step, kept as soon as it changes. */
    static javafx.scene.control.Spinner<Integer> spinner(int min, int max, int value, int step,
                                                         java.util.function.IntConsumer changed) {
        javafx.scene.control.Spinner<Integer> spinner = new javafx.scene.control.Spinner<>(min, max,
                Math.clamp(value, min, max), step);
        spinner.setEditable(true);
        spinner.setPrefWidth(100);
        spinner.valueProperty().addListener((o, was, now) -> {
            if (now != null) {
                changed.accept(now);
            }
        });
        return spinner;
    }

    /** A box kept as soon as it is ticked. */
    static CheckBox flag(boolean on, java.util.function.Consumer<Boolean> changed) {
        CheckBox box = new CheckBox();
        box.setSelected(on);
        box.setOnAction(e -> changed.accept(box.isSelected()));
        return box;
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
        CheckBox windowButtons = new CheckBox();
        windowButtons.setSelected(main.windowButtonsShown);
        windowButtons.setOnAction(e -> {
            main.windowButtonsShown = windowButtons.isSelected();
            main.showWindowButtons();
            main.saveSettings();
        });
        CheckBox shadows = new CheckBox();
        shadows.setSelected(io.github.luanfrombrazil.kvasir.ui.PopupShadows.shown());
        shadows.setOnAction(e -> main.attempt(() -> {
            io.github.luanfrombrazil.kvasir.ui.PopupShadows.setShown(shadows.isSelected());
            io.github.luanfrombrazil.kvasir.config.UserConfig.setShadows(shadows.isSelected());
        }));
        return SettingsPages.appearancePage(List.of(SettingsPages.row("Sombras", shadows),
                SettingsPages.row("Barra de módulos à direita", bar),
                SettingsPages.row("Painel lateral à direita", panel),
                SettingsPages.row("Botões da janela", windowButtons)), () -> main.attempt(() ->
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

    /** Flashcards: the scheduler, the limits of a day, the steps, the intervals, the order, the leeches and the keys. */
    private Node flashcardsPage() {
        var settings = main.flashcardSettings;
        java.util.function.Consumer<java.util.function.UnaryOperator<FlashcardSettings>> keep = change -> {
            main.flashcardSettings = change.apply(main.flashcardSettings);
            main.saveSettings();
            main.deckController().show();
        };
        boolean sm2 = FlashcardSettings.SM2.equals(settings.scheduler());
        javafx.scene.control.Spinner<Integer> retention = spinner(70, 99, (int) Math.round(settings.retention() * 100), 1,
                v -> keep.accept(f -> f.withRetention(v / 100.0)));
        retention.setPrefWidth(90);
        retention.setDisable(sm2);
        javafx.scene.control.Spinner<Integer> graduating = spinner(1, 365, settings.graduatingDays(), 1,
                v -> keep.accept(f -> f.withIntervals(v, Math.max(v, f.easyDays()), f.maxDays())));
        javafx.scene.control.Spinner<Integer> easy = spinner(1, 365, settings.easyDays(), 1,
                v -> keep.accept(f -> f.withIntervals(f.graduatingDays(), v, f.maxDays())));
        graduating.setDisable(!sm2);
        easy.setDisable(!sm2);
        HBox scheduler = SettingsPages.segmented(List.of(FlashcardSettings.FSRS, FlashcardSettings.SM2),
                List.of("FSRS", "SM-2"), settings.scheduler(), List.of(), chosen -> {
                    keep.accept(f -> f.withScheduler(chosen));
                    boolean nowSm2 = FlashcardSettings.SM2.equals(chosen);
                    retention.setDisable(nowSm2);
                    graduating.setDisable(!nowSm2);
                    easy.setDisable(!nowSm2);
                });
        scheduler.setMaxWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        Label percent = new Label("%");
        HBox retentionRow = new HBox(6, retention, percent);
        retentionRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        HBox order = SettingsPages.segmented(List.of(FlashcardSettings.AFTER, FlashcardSettings.BEFORE,
                        FlashcardSettings.MIXED), List.of("Depois das revisões", "Antes das revisões", "Misturados"),
                settings.newOrder(), List.of(), chosen -> keep.accept(f -> f.withOrder(chosen, f.shuffle())));
        HBox leechAction = SettingsPages.segmented(List.of(FlashcardSettings.MARK, FlashcardSettings.SUSPEND),
                List.of("Marcar", "Suspender"), settings.leechAction(), List.of(),
                chosen -> keep.accept(f -> f.withLeech(f.leechLapses(), chosen)));
        return new VBox(14, new VBox(0,
                SettingsPages.row("Agendador", scheduler),
                SettingsPages.row("Retenção desejada", retentionRow),
                SettingsPages.row("Novos por dia", spinner(0, 9999, settings.newPerDay(), 5,
                        v -> keep.accept(f -> f.withNewPerDay(v)))),
                SettingsPages.row("Revisões por dia", spinner(0, 9999, settings.reviewsPerDay(), 10,
                        v -> keep.accept(f -> f.withReviewsPerDay(v)))),
                SettingsPages.row("Virada do dia (hora)", spinner(0, 23, settings.dayStartHour(), 1,
                        v -> keep.accept(f -> f.withDayStartHour(v))))),
                SettingsPages.heading("Etapas e intervalos"), new VBox(0,
                SettingsPages.row("Etapas de aprendizado", stepsField(settings.learningSteps(),
                        steps -> keep.accept(f -> f.withSteps(steps, f.relearningSteps())))),
                SettingsPages.row("Etapas de reaprendizado", stepsField(settings.relearningSteps(),
                        steps -> keep.accept(f -> f.withSteps(f.learningSteps(), steps)))),
                SettingsPages.row("Intervalo de graduação (dias)", graduating),
                SettingsPages.row("Intervalo do Fácil (dias)", easy),
                SettingsPages.row("Intervalo máximo (dias)", spinner(1, FlashcardSettings.MAX_DAYS, settings.maxDays(), 30,
                        v -> keep.accept(f -> f.withIntervals(f.graduatingDays(), f.easyDays(), v))))),
                SettingsPages.heading("Ordem"), new VBox(0,
                SettingsPages.row("Novos", order),
                SettingsPages.row("Embaralhar", flag(settings.shuffle(), v -> keep.accept(f -> f.withOrder(f.newOrder(), v))))),
                SettingsPages.heading("Sanguessugas"), new VBox(0,
                SettingsPages.row("Erros até virar sanguessuga", spinner(0, 99, settings.leechLapses(), 1,
                        v -> keep.accept(f -> f.withLeech(v, f.leechAction())))),
                SettingsPages.row("Ao virar sanguessuga", leechAction)),
                SettingsPages.heading("Revisão"), new VBox(0,
                SettingsPages.row("Tempo até a próxima nos botões", flag(settings.showWaits(),
                        v -> keep.accept(f -> f.withReview(v, f.numberKeys(), f.spaceGood())))),
                SettingsPages.row("Responder com 1 a 4", flag(settings.numberKeys(),
                        v -> keep.accept(f -> f.withReview(f.showWaits(), v, f.spaceGood())))),
                SettingsPages.row("Espaço e Enter respondem Bom", flag(settings.spaceGood(),
                        v -> keep.accept(f -> f.withReview(f.showWaits(), f.numberKeys(), v))))));
    }

    /** Steps as "1m 10m 1h", kept when the field is left or Enter is pressed; a wrong one turns red. */
    private static javafx.scene.control.TextField stepsField(List<Integer> steps,
                                                             java.util.function.Consumer<List<Integer>> changed) {
        javafx.scene.control.TextField field = new javafx.scene.control.TextField(FlashcardSettings.writeSteps(steps));
        field.setPrefColumnCount(12);
        javafx.css.PseudoClass wrong = javafx.css.PseudoClass.getPseudoClass("conflict");
        Runnable keep = () -> {
            List<Integer> read = FlashcardSettings.readSteps(field.getText());
            field.pseudoClassStateChanged(wrong, read == null);
            if (read != null) {
                changed.accept(read);
            }
        };
        field.setOnAction(e -> keep.run());
        field.focusedProperty().addListener((o, was, now) -> {
            if (!now) {
                keep.run();
            }
        });
        return field;
    }
}
