package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.config.UserConfig;
import io.github.luanfrombrazil.kvasir.log.Log;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import io.github.luanfrombrazil.kvasir.ui.Themes;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * The Customizado theme: a style sheet of the user's own, kept where it is (its path in
 * user.yaml), read again at each start and by Recarregar. Its {@code .root} gives the colors
 * of kvasir.css new values, which also reach what Java draws; any other rule styles the app.
 */
final class CustomTheme {

    private CustomTheme() {
    }

    /** At the start, before the theme is used: takes the user's style sheet, if there is one. */
    static void load() {
        Path file = UserConfig.customCss();
        if (file == null) {
            return;
        }
        try {
            Themes.useCustom(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException | IllegalArgumentException e) {
            Log.error("Custom theme not read: " + file, e);
        }
    }

    /**
     * The file in use and its buttons: Escolher takes another, Recarregar reads it again after an
     * edit, Criar modelo writes one with every color of the theme in use, to start from.
     * Each puts the Customizado in use.
     */
    static Node picker(Runnable changed) {
        Label name = new Label();
        Label error = new Label();
        error.getStyleClass().add("settings-error");
        error.setWrapText(true);
        error.setMaxWidth(420);
        Runnable show = () -> {
            Path file = UserConfig.customCss();
            name.setText(file == null ? "Nenhum arquivo" : file.getFileName().toString());
            name.setTooltip(file == null ? null : new Tooltip(file.toString()));
        };
        show.run();
        Button choose = new Button("Escolher…");
        Button reload = new Button("Recarregar");
        Button template = new Button("Criar modelo…");
        reload.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
                () -> UserConfig.customCss() == null, name.textProperty()));
        choose.setOnAction(e -> {
            FileChooser chooser = chooser();
            Path file = UserConfig.customCss();
            if (file != null && Files.isDirectory(file.getParent())) {
                chooser.setInitialDirectory(file.getParent().toFile());
            }
            java.io.File picked = chooser.showOpenDialog(choose.getScene().getWindow());
            if (picked != null) {
                take(picked.toPath(), error, changed);
                show.run();
            }
        });
        reload.setOnAction(e -> {
            Path file = UserConfig.customCss();
            if (file != null) {
                take(file, error, changed);
            }
        });
        template.setOnAction(e -> {
            FileChooser chooser = chooser();
            chooser.setInitialFileName("kvasir-tema.css");
            java.io.File picked = chooser.showSaveDialog(template.getScene().getWindow());
            if (picked == null) {
                return;
            }
            try {
                Files.writeString(picked.toPath(), template(), StandardCharsets.UTF_8);
            } catch (IOException ex) {
                error.setText(ex.getMessage());
                return;
            }
            take(picked.toPath(), error, changed);
            show.run();
        });
        HBox buttons = new HBox(8, name, choose, reload, template);
        buttons.setAlignment(Pos.CENTER_LEFT);
        VBox box = new VBox(6, buttons, error);
        error.managedProperty().bind(error.textProperty().isNotEmpty());
        error.visibleProperty().bind(error.managedProperty());
        return box;
    }

    /** Reads the file, keeps it and puts the Customizado in use; an error stays under the buttons. */
    private static void take(Path file, Label error, Runnable changed) {
        try {
            Themes.useCustom(Files.readString(file, StandardCharsets.UTF_8));
            UserConfig.setCustomCss(file);
        } catch (IOException | IllegalArgumentException e) {
            error.setText(e.getMessage() == null ? e.toString() : e.getMessage());
            return;
        }
        error.setText("");
        Themes.use(Themes.Theme.CUSTOM, Themes.contrast());
        changed.run();
    }

    private static FileChooser chooser() {
        FileChooser chooser = new FileChooser();
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSS", "*.css"));
        return chooser;
    }

    /** A style sheet with every color of the theme in use, as a start for the user's own. */
    static String template() {
        Themes.Theme base = Themes.theme();
        Map<String, javafx.scene.paint.Color> colors = Themes.colors(base, Themes.contrast());
        StringBuilder css = new StringBuilder();
        css.append("/* Tema Customizado do Kvasir, a partir do ").append(base.label).append(".\n")
                .append(" * As cores de .root valem no app todo, também no grafo; qualquer outra regra\n")
                .append(" * de JavaFX CSS também vale, como .button { -fx-background-radius: 0; }.\n")
                .append(" * Depois de salvar, Configurações › Aparência › Recarregar. */\n\n.root {\n");
        for (var entry : colors.entrySet()) {
            var color = entry.getValue();
            css.append("    ").append(entry.getKey()).append(": ")
                    .append(color.getOpacity() < 1 ? Palette.rgba(color) : Palette.hex(color)).append(";\n");
        }
        return css.append("}\n").toString();
    }
}
