package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.config.UserConfig;
import io.github.luanfrombrazil.kvasir.log.Log;
import io.github.luanfrombrazil.kvasir.reader.PageStyles;
import io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Style;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.util.StringConverter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The page styles of the reader in Configurações › Biblioteca: for the style chosen on top, the
 * font of the text and of the titles, the drop cap and the ornament. Each change goes to the open
 * books at once and is kept in user.yaml.
 */
final class PageStylesEditor {

    /** The first item of a font list: the style's own font. */
    private static final String OWN = "";

    private PageStylesEditor() {
    }

    static Node page(Runnable changed) {
        ComboBox<Style> style = new ComboBox<>();
        style.getItems().setAll(Style.values());
        style.setConverter(new StringConverter<>() {
            @Override
            public String toString(Style value) {
                return value == null ? "" : value.label();
            }

            @Override
            public Style fromString(String text) {
                return null;
            }
        });
        style.setValue(Style.SIMPLE);

        ComboBox<String> body = fonts();
        ComboBox<String> titles = fonts();
        ComboBox<Integer> dropCap = new ComboBox<>();
        for (int lines = 0; lines <= PageStyles.Look.MOST_LINES; lines++) {
            if (lines != 1) {
                dropCap.getItems().add(lines);
            }
        }
        dropCap.setConverter(new StringConverter<>() {
            @Override
            public String toString(Integer value) {
                return value == null ? "" : value == 0 ? "Nenhuma" : value + " linhas";
            }

            @Override
            public Integer fromString(String text) {
                return null;
            }
        });
        CheckBox colored = new CheckBox();
        CheckBox ornament = new CheckBox();
        Button reset = new Button("Restaurar o estilo");

        boolean[] filling = {false};
        Runnable fill = () -> {
            filling[0] = true;
            Style chosen = style.getValue();
            PageStyles.Look look = PageStyles.of(chosen);
            ownName(body, chosen.ownBody());
            ownName(titles, chosen.ownHeadings());
            body.setValue(look.body() == null ? OWN : look.body());
            titles.setValue(look.titles() == null ? OWN : look.titles());
            dropCap.setValue(look.dropCap());
            colored.setSelected(look.colored());
            colored.setDisable(look.dropCap() == 0);
            ornament.setSelected(look.ornament());
            reset.setDisable(look.equals(PageStyles.standard(chosen)));
            filling[0] = false;
        };
        Runnable save = () -> {
            if (filling[0]) {
                return;
            }
            Style chosen = style.getValue();
            PageStyles.set(chosen, new PageStyles.Look(body.getValue(), titles.getValue(),
                    dropCap.getValue() == null ? 0 : dropCap.getValue(), colored.isSelected(), ornament.isSelected()));
            keep();
            fill.run();
            changed.run();
        };
        style.setOnAction(e -> fill.run());
        body.setOnAction(e -> save.run());
        titles.setOnAction(e -> save.run());
        dropCap.setOnAction(e -> save.run());
        colored.setOnAction(e -> save.run());
        ornament.setOnAction(e -> save.run());
        reset.setOnAction(e -> {
            PageStyles.set(style.getValue(), null);
            keep();
            fill.run();
            changed.run();
        });
        fill.run();
        return new VBox(0, SettingsPages.heading("Estilos de página"),
                SettingsPages.row("Estilo", style),
                SettingsPages.row("Fonte do texto", body),
                SettingsPages.row("Fonte dos títulos", titles),
                SettingsPages.row("Capitular", dropCap),
                SettingsPages.row("Capitular colorida", colored),
                SettingsPages.row("Ornamento nos capítulos", ornament),
                SettingsPages.row("", reset));
    }

    private static void keep() {
        try {
            UserConfig.setPageStyles(PageStyles.data());
        } catch (IOException e) {
            Log.error("Page styles not kept", e);
        }
    }

    /** The installed families, after the style's own. */
    private static ComboBox<String> fonts() {
        ComboBox<String> box = new ComboBox<>();
        List<String> items = new ArrayList<>();
        items.add(OWN);
        items.addAll(Font.getFamilies());
        box.getItems().setAll(items);
        box.setVisibleRowCount(14);
        box.setCellFactory(list -> new FontCell(box));
        box.setButtonCell(new FontCell(box));
        return box;
    }

    /** Remembers the name of the style's own font, which the first item shows. */
    private static void ownName(ComboBox<String> box, String family) {
        box.getProperties().put(OWN, family);
        box.setButtonCell(new FontCell(box));
    }

    /** Each font written in itself; the first is "Padrão" with the style's own font. */
    private static final class FontCell extends ListCell<String> {
        private final ComboBox<String> box;

        FontCell(ComboBox<String> box) {
            this.box = box;
        }

        @Override
        protected void updateItem(String family, boolean empty) {
            super.updateItem(family, empty);
            if (empty || family == null) {
                setText(null);
                setStyle("");
                return;
            }
            Object own = box.getProperties().get(OWN);
            String shown = family.equals(OWN) ? String.valueOf(own) : family;
            setText(family.equals(OWN) ? "Padrão (" + shown + ")" : family);
            setStyle("-fx-font-family: \"" + shown.replace("\"", "") + "\";");
        }
    }
}
