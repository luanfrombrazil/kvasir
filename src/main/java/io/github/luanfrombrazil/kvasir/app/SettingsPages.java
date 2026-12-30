package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardTree;
import io.github.luanfrombrazil.kvasir.note.TectonicCompiler;
import io.github.luanfrombrazil.kvasir.shell.Shortcuts;
import io.github.luanfrombrazil.kvasir.track.Selection;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Icons;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The pages of Configurações that Phase 7 completes (modelagem 5.10): rows with the name on the
 * left and the control on the right, as in the screens, for the author and format of the notes,
 * the LaTeX compiler, the states and selections, the theme and the shortcuts.
 */
final class SettingsPages {

    private static final PseudoClass CONFLICT = PseudoClass.getPseudoClass("conflict");
    private static final PseudoClass RECORDING = PseudoClass.getPseudoClass("recording");
    private static final PseudoClass ALERT = PseudoClass.getPseudoClass("alert");

    private SettingsPages() {
    }

    /** One row of a page: the name on the left, the control on the right, a line below. */
    static HBox row(String name, Node control) {
        Label label = new Label(name);
        label.getStyleClass().add("settings-row-label");
        label.setMinWidth(Region.USE_PREF_SIZE);
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox row = control == null ? new HBox(label, space) : new HBox(12, label, space, control);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("settings-row");
        return row;
    }

    /**
     * The token of GitHub, for the private repositories of the Projetos (D-109): masked, kept only
     * in the user's configuration, outside the vault. Testar asks GitHub whose it is; Remover takes
     * it away.
     *
     * @param check gives the login of the token's owner, or fails; called away from the window
     */
    static HBox githubToken(java.util.function.Function<String, String> check) {
        javafx.scene.control.PasswordField field = new javafx.scene.control.PasswordField();
        String kept = io.github.luanfrombrazil.kvasir.config.UserConfig.githubToken();
        field.setText(kept == null ? "" : kept);
        field.setPromptText("ghp_…");
        field.setPrefColumnCount(18);
        field.getStyleClass().add("github-token");
        Label result = new Label();
        result.getStyleClass().add("settings-path");
        Button test = new Button("Testar conexão");
        Button remove = new Button("Remover");
        remove.setDisable(kept == null);
        Runnable keep = () -> {
            String typed = field.getText() == null ? "" : field.getText().strip();
            String now = io.github.luanfrombrazil.kvasir.config.UserConfig.githubToken();
            if (!typed.equals(now == null ? "" : now)) {
                try {
                    io.github.luanfrombrazil.kvasir.config.UserConfig.setGithubToken(typed);
                    result.setText("");
                } catch (java.io.IOException e) {
                    result.setText("Não foi possível guardar");
                }
            }
            remove.setDisable(typed.isEmpty());
        };
        field.setOnAction(e -> keep.run());
        field.focusedProperty().addListener((o, was, focused) -> {
            if (!focused) {
                keep.run();
            }
        });
        test.setOnAction(e -> {
            keep.run();
            String token = field.getText() == null ? "" : field.getText().strip();
            if (token.isEmpty()) {
                return;
            }
            test.setDisable(true);
            result.setText("…");
            Thread.ofVirtual().start(() -> {
                String answer;
                try {
                    answer = "✓ " + check.apply(token);
                } catch (RuntimeException failed) {
                    answer = String.valueOf(failed.getMessage()).contains("HTTP 4") ? "Recusado" : "Sem conexão";
                }
                String shown = answer;
                javafx.application.Platform.runLater(() -> {
                    result.setText(shown);
                    test.setDisable(false);
                });
            });
        });
        remove.setOnAction(e -> {
            field.clear();
            keep.run();
            result.setText("");
        });
        HBox controls = new HBox(8, result, field, test, remove);
        controls.setAlignment(Pos.CENTER_RIGHT);
        return row("Token de acesso", controls);
    }

    /** A row of buttons of which one is on, as ".md | .tex" in the screens. */
    static <T> HBox segmented(List<T> values, List<String> names, T chosen, List<T> disabled, Consumer<T> onChoose) {
        HBox box = new HBox(2);
        box.getStyleClass().add("reader-segmented");
        ToggleGroup group = new ToggleGroup();
        for (int i = 0; i < values.size(); i++) {
            T value = values.get(i);
            ToggleButton button = new ToggleButton(names.get(i));
            button.setToggleGroup(group);
            button.setSelected(value.equals(chosen));
            button.setDisable(disabled.contains(value));
            button.setOnAction(e -> {
                if (!button.isSelected()) {
                    // A click on the one that is on keeps it on.
                    button.setSelected(true);
                    return;
                }
                onChoose.accept(value);
            });
            box.getChildren().add(button);
        }
        return box;
    }

    // LaTeX

    /** Tectonic, which comes with the app, or the TeX of the machine; the one not found is grey. */
    static VBox latexPage(Runnable saved) {
        java.util.Optional<TectonicCompiler> tectonic = TectonicCompiler.findTectonic();
        java.util.Optional<TectonicCompiler> system = TectonicCompiler.findSystem();
        List<TectonicCompiler.Engine> missing = new ArrayList<>();
        if (tectonic.isEmpty()) {
            missing.add(TectonicCompiler.Engine.TECTONIC);
        }
        if (system.isEmpty()) {
            missing.add(TectonicCompiler.Engine.SYSTEM);
        }
        HBox engines = segmented(List.of(TectonicCompiler.Engine.TECTONIC, TectonicCompiler.Engine.SYSTEM),
                List.of("Tectonic (embutido)", "TeX do sistema"), TectonicCompiler.engine(), missing, engine -> {
                    TectonicCompiler.setEngine(engine);
                    saved.run();
                });
        Label tectonicPath = path(tectonic.map(TectonicCompiler::executable).orElse(null));
        Label systemPath = path(system.map(TectonicCompiler::executable).orElse(null));
        return new VBox(0, row("Compilador", engines), row("Tectonic", tectonicPath), row("TeX do sistema", systemPath));
    }

    private static Label path(Path path) {
        Label label = new Label(path == null ? "não encontrado" : path.toString());
        label.getStyleClass().add("settings-path");
        label.setTextOverrun(javafx.scene.control.OverrunStyle.LEADING_ELLIPSIS);
        label.setMinWidth(0);
        label.pseudoClassStateChanged(ALERT, path == null);
        return label;
    }

    // Estados e seleções

    /**
     * The states of the track, each with its color, name and category, to change in place; then
     * every selection with its options, to rename, add and take away.
     */
    static VBox statesPage(Track track, TrackOptions options, ErrorHandler attempt, Runnable refresh) {
        VBox page = new VBox(0);
        page.getChildren().add(heading("Estados"));
        for (StateOption state : List.copyOf(track.states())) {
            ColorPicker color = new ColorPicker(Color.web(state.color()));
            color.getStyleClass().addAll("button", "state-color");
            color.setOnAction(e -> attempt.run(() -> options.changeState(state.id(), null, Palette.hex(color.getValue()), null)));
            TextField name = new TextField(state.name());
            name.setPrefColumnCount(14);
            name.setOnAction(e -> attempt.run(() -> options.changeState(state.id(), name.getText(), null, null)));
            name.focusedProperty().addListener((o, was, now) -> {
                if (!now && !name.getText().equals(state.name())) {
                    attempt.run(() -> options.changeState(state.id(), name.getText(), null, null));
                }
            });
            Button up = iconButton("chevron-up", () -> attempt.run(() -> {
                options.moveState(state.id(), -1);
                refresh.run();
            }));
            Button down = iconButton("chevron-down", () -> attempt.run(() -> {
                options.moveState(state.id(), 1);
                refresh.run();
            }));
            Button remove = iconButton("trash", () -> attempt.run(() -> {
                options.removeState(state.id());
                refresh.run();
            }));
            // The four base states never go: no trash, with its place kept so the rows line up.
            remove.setVisible(!state.base());
            remove.getStyleClass().add("state-remove");
            HBox row = new HBox(8, color, name, new Pane(), up, down, remove);
            HBox.setHgrow(row.getChildren().get(2), Priority.ALWAYS);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("settings-row");
            page.getChildren().add(row);
        }
        Button addState = new Button("Novo estado", Icons.icon("plus", 14));
        addState.setOnAction(e -> attempt.run(() -> {
            options.addState("Novo estado", "#9da0a8");
            refresh.run();
        }));
        page.getChildren().add(new HBox(addState));

        for (Selection selection : List.copyOf(track.selections())) {
            TextField name = new TextField(selection.name());
            name.getStyleClass().add("settings-selection-name");
            name.setOnAction(e -> attempt.run(() -> options.renameSelection(selection.id(), name.getText())));
            name.focusedProperty().addListener((o, was, now) -> {
                if (!now && !name.getText().isBlank() && !name.getText().equals(selection.name())) {
                    attempt.run(() -> options.renameSelection(selection.id(), name.getText()));
                }
            });
            Button removeSelection = iconButton("trash", () -> attempt.run(() -> {
                options.removeSelection(selection.id());
                refresh.run();
            }));
            HBox head = new HBox(8, name, new Pane(), removeSelection);
            HBox.setHgrow(head.getChildren().get(1), Priority.ALWAYS);
            head.setAlignment(Pos.CENTER_LEFT);
            head.getStyleClass().add("settings-group-head");
            FlowPane chips = new FlowPane(6, 6);
            for (Selection.Option option : selection.options()) {
                TextField text = new TextField(option.name());
                text.setPrefColumnCount(Math.max(4, option.name().length()));
                text.setOnAction(e -> attempt.run(() -> options.renameOption(selection.id(), option.id(), text.getText())));
                text.focusedProperty().addListener((o, was, now) -> {
                    if (!now && !text.getText().isBlank() && !text.getText().equals(option.name())) {
                        attempt.run(() -> options.renameOption(selection.id(), option.id(), text.getText()));
                    }
                });
                Button x = iconButton("close", () -> attempt.run(() -> {
                    options.removeOption(selection.id(), option.id());
                    refresh.run();
                }));
                HBox chip = new HBox(2, text, x);
                chip.setAlignment(Pos.CENTER_LEFT);
                chip.getStyleClass().add("settings-option");
                chips.getChildren().add(chip);
            }
            TextField add = new TextField();
            add.setPromptText("+ opção");
            add.setPrefColumnCount(8);
            add.setOnAction(e -> {
                if (!add.getText().isBlank()) {
                    attempt.run(() -> {
                        options.addOption(selection.id(), add.getText());
                        refresh.run();
                    });
                }
            });
            chips.getChildren().add(add);
            VBox block = new VBox(8, head, chips);
            block.getStyleClass().add("settings-row");
            page.getChildren().add(block);
        }
        return page;
    }

    // Aparência

    /** The theme, picked from its picture, and high contrast for any of them. */
    static VBox appearancePage(List<Node> more, Runnable changed) {
        javafx.scene.layout.GridPane themes = new javafx.scene.layout.GridPane(14, 14);
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            themes.getChildren().clear();
            Label light = new Label("Claros");
            Label dark = new Label("Escuros");
            light.getStyleClass().add("theme-column");
            dark.getStyleClass().add("theme-column");
            themes.add(light, 0, 0);
            themes.add(dark, 1, 0);
            int row = 1;
            for (var pair : io.github.luanfrombrazil.kvasir.ui.Themes.pairs()) {
                for (int column = 0; column < 2; column++) {
                    if (pair[column] != null) {
                        themes.add(themeSwatch(pair[column], changed, fill), column, row);
                    }
                }
                row++;
            }
            themes.add(themeSwatch(io.github.luanfrombrazil.kvasir.ui.Themes.Theme.CUSTOM, changed, fill), 0, row);
        };
        fill[0].run();
        CheckBox contrast = new CheckBox();
        contrast.setSelected(io.github.luanfrombrazil.kvasir.ui.Themes.contrast());
        contrast.setOnAction(e -> {
            io.github.luanfrombrazil.kvasir.ui.Themes.use(io.github.luanfrombrazil.kvasir.ui.Themes.theme(), contrast.isSelected());
            changed.run();
            fill[0].run();
        });
        // The name on top, over all the themes, and not in the middle of their height.
        VBox.setMargin(themes, new javafx.geometry.Insets(10, 0, 14, 0));
        VBox page = new VBox(0, row("Tema", null), themes, row("Alto contraste", contrast),
                row("CSS do tema Customizado", CustomTheme.picker(() -> {
                    changed.run();
                    fill[0].run();
                })));
        page.getChildren().addAll(fadeRows());
        page.getChildren().addAll(more);
        return page;
    }

    private static VBox themeSwatch(io.github.luanfrombrazil.kvasir.ui.Themes.Theme theme, Runnable changed,
                                    Runnable[] fill) {
        var colors = io.github.luanfrombrazil.kvasir.ui.Themes.colors(theme,
                io.github.luanfrombrazil.kvasir.ui.Themes.contrast());
        VBox box = swatch(theme.label, Palette.hex(colors.get("-sb-deep")), Palette.hex(colors.get("-sb-panel")),
                theme == io.github.luanfrombrazil.kvasir.ui.Themes.theme());
        box.setOnMouseClicked(e -> {
            io.github.luanfrombrazil.kvasir.ui.Themes.use(theme, io.github.luanfrombrazil.kvasir.ui.Themes.contrast());
            changed.run();
            fill[0].run();
        });
        return box;
    }

    /**
     * The slow change of colors between a book and the app of another brightness: on or off, and
     * how long it takes, from 0.2 to 5 seconds.
     */
    private static List<Node> fadeRows() {
        CheckBox on = new CheckBox();
        on.setSelected(io.github.luanfrombrazil.kvasir.ui.Themes.fading());
        javafx.scene.control.Slider seconds = new javafx.scene.control.Slider(
                io.github.luanfrombrazil.kvasir.ui.Themes.FADE_LEAST, io.github.luanfrombrazil.kvasir.ui.Themes.FADE_MOST,
                io.github.luanfrombrazil.kvasir.ui.Themes.fadeSeconds());
        seconds.setBlockIncrement(0.1);
        seconds.setPrefWidth(220);
        Label shown = new Label();
        shown.setMinWidth(46);
        Runnable show = () -> shown.setText(String.format(Locale.of("pt", "BR"), "%.1f s",
                Math.round(seconds.getValue() * 10) / 10.0));
        show.run();
        seconds.disableProperty().bind(on.selectedProperty().not());
        Runnable keep = () -> {
            double value = Math.round(seconds.getValue() * 10) / 10.0;
            io.github.luanfrombrazil.kvasir.ui.Themes.setFade(on.isSelected(), value);
            try {
                io.github.luanfrombrazil.kvasir.config.UserConfig.setReaderFade(on.isSelected(), value);
            } catch (java.io.IOException e) {
                io.github.luanfrombrazil.kvasir.log.Log.error("Reader fade not kept", e);
            }
        };
        on.setOnAction(e -> keep.run());
        seconds.valueProperty().addListener((seen, before, now) -> show.run());
        seconds.valueChangingProperty().addListener((seen, before, changing) -> {
            if (!changing) {
                keep.run();
            }
        });
        seconds.setOnMouseReleased(e -> keep.run());
        seconds.setOnKeyReleased(e -> keep.run());
        HBox length = new HBox(10, seconds, shown);
        length.setAlignment(Pos.CENTER_LEFT);
        // Without the transition, a light book in a dark window may ask first.
        CheckBox warn = new CheckBox();
        warn.setSelected(io.github.luanfrombrazil.kvasir.ui.Themes.flashWarning());
        warn.disableProperty().bind(on.selectedProperty());
        warn.setOnAction(e -> {
            io.github.luanfrombrazil.kvasir.ui.Themes.setFlashWarning(warn.isSelected());
            try {
                io.github.luanfrombrazil.kvasir.config.UserConfig.setFlashWarning(warn.isSelected());
            } catch (java.io.IOException ex) {
                io.github.luanfrombrazil.kvasir.log.Log.error("Flashbang warning not kept", ex);
            }
        });
        return List.of(row("Transição entre o livro e o app", on), row("Duração da transição", length),
                row("Aviso de flashbang", warn));
    }

    private static VBox swatch(String name, String side, String body, boolean chosen) {
        Pane left = new Pane();
        left.setPrefWidth(26);
        left.setStyle("-fx-background-color: " + side + "; -fx-background-radius: 6 0 0 6;");
        Pane right = new Pane();
        HBox.setHgrow(right, Priority.ALWAYS);
        right.setStyle("-fx-background-color: " + body + "; -fx-background-radius: 0 6 6 0;");
        HBox picture = new HBox(left, right);
        picture.setPrefSize(120, 70);
        picture.getStyleClass().add("theme-swatch");
        picture.pseudoClassStateChanged(PseudoClass.getPseudoClass("selected"), chosen);
        Label label = new Label(name);
        VBox box = new VBox(6, picture, label);
        box.setCursor(javafx.scene.Cursor.HAND);
        return box;
    }

    // Atalhos

    /**
     * Every shortcut, by group, with a search on top. A click on the keys records the next ones
     * pressed; Esc gives up, Backspace leaves the action without keys. Keys that another action
     * also has are marked, and so is the other.
     */
    static VBox shortcutsPage(Runnable saved) {
        TextField search = new TextField();
        search.setPromptText("Buscar atalho");
        search.getStyleClass().add("settings-search");
        VBox list = new VBox(0);
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            list.getChildren().clear();
            String query = search.getText().strip().toLowerCase(Locale.ROOT);
            java.util.Set<String> conflicts = Shortcuts.conflicts();
            String group = null;
            for (Shortcuts.Action action : Shortcuts.actions()) {
                String keys = Shortcuts.text(action.id());
                if (!query.isEmpty() && !action.name().toLowerCase(Locale.ROOT).contains(query)
                        && !keys.toLowerCase(Locale.ROOT).contains(query)) {
                    continue;
                }
                if (!action.group().equals(group)) {
                    group = action.group();
                    list.getChildren().add(heading(group));
                }
                HBox caps = keyCaps(action.id(), conflicts.contains(action.id()));
                Button reset = iconButton("undo", () -> {
                    Shortcuts.reset(action.id());
                    saved.run();
                    fill[0].run();
                });
                reset.setVisible(Shortcuts.changedByUser(action.id()));
                HBox control = new HBox(8, reset, caps);
                control.setAlignment(Pos.CENTER_RIGHT);
                caps.setOnMouseClicked(e -> record(caps, action.id(), () -> {
                    saved.run();
                    fill[0].run();
                }));
                HBox row = row(action.name(), control);
                if (conflicts.contains(action.id())) {
                    List<String> others = Shortcuts.using(Shortcuts.of(action.id()), action.id()).stream()
                            .map(id -> Shortcuts.actions().stream().filter(a -> a.id().equals(id)).findFirst()
                                    .map(Shortcuts.Action::name).orElse(id)).toList();
                    Label clash = new Label("também em " + String.join(", ", others));
                    clash.getStyleClass().add("settings-conflict");
                    row.getChildren().add(1, clash);
                }
                list.getChildren().add(row);
            }
        };
        search.textProperty().addListener((o, was, now) -> fill[0].run());
        fill[0].run();
        Button resetAll = new Button("Restaurar padrões");
        resetAll.setOnAction(e -> {
            Shortcuts.resetAll();
            saved.run();
            fill[0].run();
        });
        return new VBox(10, search, list, new HBox(resetAll));
    }

    /** The keys as caps, "Ctrl" "Shift" "E"; an action without keys shows a dash. */
    static HBox keyCaps(String id, boolean conflict) {
        HBox caps = new HBox(4);
        caps.getStyleClass().add("key-caps");
        caps.setAlignment(Pos.CENTER_RIGHT);
        String text = Shortcuts.text(id);
        if (text.isEmpty()) {
            caps.getChildren().add(cap("—"));
        } else {
            for (String part : text.split(" ")) {
                caps.getChildren().add(cap(part));
            }
        }
        caps.pseudoClassStateChanged(CONFLICT, conflict);
        return caps;
    }

    private static Label cap(String text) {
        Label cap = new Label(text);
        cap.getStyleClass().add("key-cap");
        return cap;
    }

    /** Waits for the next keys on the caps: they become the action's. */
    private static void record(HBox caps, String id, Runnable done) {
        caps.getChildren().setAll(cap("…"));
        caps.pseudoClassStateChanged(RECORDING, true);
        caps.setFocusTraversable(true);
        caps.requestFocus();
        javafx.event.EventHandler<KeyEvent>[] handler = new javafx.event.EventHandler[1];
        handler[0] = e -> {
            e.consume();
            if (e.getCode() == KeyCode.ESCAPE && !e.isShortcutDown() && !e.isShiftDown() && !e.isAltDown()) {
                finish(caps, handler[0], done);
                return;
            }
            if (e.getCode() == KeyCode.BACK_SPACE && !e.isShortcutDown() && !e.isShiftDown() && !e.isAltDown()) {
                Shortcuts.set(id, null);
                finish(caps, handler[0], done);
                return;
            }
            KeyCombination keys = Shortcuts.fromEvent(e);
            if (keys != null) {
                Shortcuts.set(id, keys);
                finish(caps, handler[0], done);
            }
        };
        caps.addEventFilter(KeyEvent.KEY_PRESSED, handler[0]);
        caps.focusedProperty().addListener((o, was, now) -> {
            if (!now && caps.getPseudoClassStates().contains(RECORDING)) {
                finish(caps, handler[0], done);
            }
        });
    }

    private static void finish(HBox caps, javafx.event.EventHandler<KeyEvent> handler, Runnable done) {
        caps.removeEventFilter(KeyEvent.KEY_PRESSED, handler);
        caps.pseudoClassStateChanged(RECORDING, false);
        done.run();
    }

    // Shared

    static Label heading(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("settings-heading");
        return label;
    }

    private static Button iconButton(String icon, Runnable action) {
        Button button = new Button(null, Icons.icon(icon, 14));
        button.getStyleClass().add("icon-button");
        button.setOnAction(e -> action.run());
        return button;
    }

    /** Runs a change that may fail on the disk, showing the problem where the app shows them. */
    interface ErrorHandler {
        void run(Change change);
    }

    interface Change {
        void run() throws java.io.IOException;
    }
}
