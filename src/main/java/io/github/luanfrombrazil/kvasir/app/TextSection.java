package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.property.PropertyKind;
import io.github.luanfrombrazil.kvasir.property.TextProperty;
import io.github.luanfrombrazil.kvasir.track.Track;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;

/** A seção Texto do editor do card: os textos com nome, feitos antes, e o campo do texto do card. */
final class TextSection implements PropertySection {

    private final CardEditorPane pane;

    TextSection(CardEditorPane pane) {
        this.pane = pane;
    }

    /**
     * The texts of the card, each a name and a value, then an empty line to write a new one: the
     * card gains the text when its value is written, and loses it when the value is erased.
     */
    @Override
    public String key() {
        return "text";
    }

    @Override
    public PropertyKind<?> kind() {
        return PropertyKind.TEXT;
    }

    @Override
    public Node draw() {
        Track track = pane.editor.track();
        // The text is one plain field at the end of the editor: the card has it once something is
        // written, and loses it when the field is emptied. Texts with a name, made before, show above it.
        List<TextProperty> texts = pane.card.properties().stream()
                .filter(TextProperty.class::isInstance).map(TextProperty.class::cast).toList();
        TextProperty plain = texts.stream().filter(t -> pane.TEXT.equals(t.name())).findFirst().orElse(null);
        VBox section = pane.section("Texto", "");
        for (TextProperty text : texts) {
            if (text == plain) {
                continue;
            }
            Label name = new Label(text.name());
            name.getStyleClass().add("row-detail");
            TextField value = new TextField(text.value());
            value.getStyleClass().add("inline-field");
            pane.commitOnEnterOrLeave(value, entered -> {
                if (entered.isBlank()) {
                    pane.apply(() -> pane.editor.removeProperty(pane.card, text));
                } else if (!entered.equals(text.value())) {
                    pane.apply(() -> pane.editor.replaceProperty(pane.card, text, new io.github.luanfrombrazil.kvasir.property.TextProperty(text.name(), entered)));
                }
            });
            VBox column = new VBox(1, name, value);
            HBox.setHgrow(column, Priority.ALWAYS);
            HBox row = new HBox(10, column, pane.removeButton(() -> pane.apply(() -> pane.editor.removeProperty(pane.card, text))));
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("editor-row");
            section.getChildren().add(row);
        }
        TextArea field = new TextArea(plain == null ? "" : plain.value());
        field.setWrapText(true);
        field.setPrefRowCount(4);
        field.getStyleClass().add("card-text-field");
        pane.commitOnLeave(field, () -> {
            String written = field.getText() == null ? "" : field.getText().strip();
            if (plain == null && !written.isEmpty()) {
                pane.apply(() -> pane.editor.addProperty(pane.card, new io.github.luanfrombrazil.kvasir.property.TextProperty(pane.TEXT, written)));
            } else if (plain != null && written.isEmpty()) {
                pane.apply(() -> pane.editor.removeProperty(pane.card, plain));
            } else if (plain != null && !written.equals(plain.value())) {
                pane.apply(() -> pane.editor.replaceProperty(pane.card, plain, new io.github.luanfrombrazil.kvasir.property.TextProperty(plain.name(), written)));
            }
        });
        section.getChildren().add(field);
        return section;
    }
}
