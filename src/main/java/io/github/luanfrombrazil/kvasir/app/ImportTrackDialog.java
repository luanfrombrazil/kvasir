package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.ui.AppDialog;
import io.github.luanfrombrazil.kvasir.ui.Icons;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;

/**
 * Importar trilha (Figma, Versões — Diálogo importar trilha): two choices as bordered blocks,
 * Arquivo .zip and Repositório git; the chosen one is outlined in the accent and opens its field,
 * the .zip picked with a file chooser or the link of the repository. Cancelar and Importar.
 */
final class ImportTrackDialog {

    /** What to import: a .zip, or the link of a repository; exactly one is set. */
    record Choice(Path zip, String url) {
    }

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

    private final Window owner;
    private final AppDialog dialog;
    private final ObjectProperty<Path> zip = new SimpleObjectProperty<>();
    private final TextField link = new TextField();
    private final BooleanProperty fromZip = new SimpleBooleanProperty(true);

    ImportTrackDialog(Window owner) {
        this.owner = owner;
        dialog = new AppDialog(owner, "Importar trilha");
        VBox options = new VBox(10,
                option("Arquivo .zip", "file", zipField(), true),
                option("Repositório git", "git-branch", linkField(), false));
        dialog.content(options);
        dialog.cancel();
        Button bring = dialog.button("import", "Importar", AppDialog.Kind.PRIMARY);
        bring.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
                () -> fromZip.get() ? zip.get() == null : link.getText().isBlank(),
                fromZip, zip, link.textProperty()));
    }

    /** Waits for the answer; empty when the person gave up. */
    Optional<Choice> showAndWait() {
        if (dialog.showAndWait().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(fromZip.get() ? new Choice(zip.get(), null) : new Choice(null, link.getText().strip()));
    }

    /** A block: its radio, icon and name on top, and its field below while it is the chosen one. */
    private Node option(String name, String icon, Node field, boolean zipOption) {
        Region radio = new Region();
        radio.getStyleClass().add("radio");
        Label text = new Label(name, Icons.icon(icon, 16));
        text.setGraphicTextGap(8);
        HBox graphic = new HBox(10, radio, text);
        graphic.setAlignment(Pos.CENTER_LEFT);
        ToggleButton head = new ToggleButton(null, graphic);
        head.getStyleClass().setAll("import-track-head");
        head.setMaxWidth(Double.MAX_VALUE);
        head.setAlignment(Pos.CENTER_LEFT);
        VBox block = new VBox(10, head, field);
        block.getStyleClass().add("app-dialog-option");
        Runnable choose = () -> fromZip.set(zipOption);
        head.setOnAction(e -> choose.run());
        block.setOnMouseClicked(e -> choose.run());
        Runnable show = () -> {
            boolean chosen = fromZip.get() == zipOption;
            head.setSelected(chosen);
            block.pseudoClassStateChanged(SELECTED, chosen);
            field.setVisible(chosen);
            field.setManaged(chosen);
            dialog.stage().sizeToScene();
        };
        fromZip.addListener((o, was, now) -> show.run());
        show.run();
        return block;
    }

    /** The .zip chosen: its name, and below its folder and size; a click opens the file chooser. */
    private Node zipField() {
        Label name = new Label("Escolher arquivo .zip");
        name.getStyleClass().add("import-track-file-name");
        Label where = new Label();
        where.getStyleClass().add("import-track-file-where");
        where.setVisible(false);
        where.setManaged(false);
        VBox texts = new VBox(2, name, where);
        HBox.setHgrow(texts, Priority.ALWAYS);
        HBox inside = new HBox(10, Icons.icon("file", 16), texts);
        inside.setAlignment(Pos.CENTER_LEFT);
        Button field = new Button(null, inside);
        field.getStyleClass().setAll("import-track-field");
        field.setMaxWidth(Double.MAX_VALUE);
        field.setAlignment(Pos.CENTER_LEFT);
        field.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Trilha", "*.zip"));
            java.io.File file = chooser.showOpenDialog(dialog.stage().isShowing() ? dialog.stage() : owner);
            if (file != null) {
                zip.set(file.toPath());
                name.setText(file.getName());
                where.setText(shortPath(file.toPath()) + " · " + size(file.toPath()));
                where.setVisible(true);
                where.setManaged(true);
            }
        });
        return field;
    }

    /** The link of the repository, with the link icon at its left. */
    private Node linkField() {
        link.setPromptText("https://");
        link.getStyleClass().add("import-track-link");
        HBox.setHgrow(link, Priority.ALWAYS);
        HBox field = new HBox(8, Icons.icon("link", 16), link);
        field.setAlignment(Pos.CENTER_LEFT);
        field.getStyleClass().add("import-track-field");
        return field;
    }

    /** The path with the home folder as ~. */
    static String shortPath(Path file) {
        String path = file.toAbsolutePath().toString();
        String home = System.getProperty("user.home");
        return home != null && !home.isEmpty() && path.startsWith(home + java.io.File.separator)
                ? "~" + path.substring(home.length()).replace('\\', '/') : path;
    }

    /** The size as people read it: 12 MB, 830 KB, 1,4 GB. */
    static String size(Path file) {
        long bytes;
        try {
            bytes = Files.size(file);
        } catch (IOException e) {
            return "";
        }
        return size(bytes);
    }

    static String size(long bytes) {
        String[] units = {"B", "KB", "MB", "GB", "TB"};
        double value = bytes;
        int unit = 0;
        while (value >= 1024 && unit < units.length - 1) {
            value /= 1024;
            unit++;
        }
        String number = unit == 0 || value >= 10 ? String.valueOf(Math.round(value))
                : String.format(Locale.forLanguageTag("pt-BR"), "%.1f", value);
        return number + " " + units[unit];
    }
}
