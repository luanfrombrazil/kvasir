package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.mcp.McpTexts;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

/**
 * Configurações › Servidor MCP, below the server's settings (M-37): the general instructions, the
 * description of each tool and the recipes, each kept as soon as its field is left. Restaurar gives
 * back the app's own text; a recipe may be made new or deleted.
 */
final class McpTextsPage {

    private final McpTexts texts;

    McpTextsPage(McpTexts texts) {
        this.texts = texts;
    }

    Node build() {
        return new VBox(0, SettingsPages.heading("Instruções"), instructions(),
                SettingsPages.heading("Ferramentas"), tools(),
                SettingsPages.heading("Receitas"), recipes());
    }

    private static TextArea area(int rows) {
        TextArea area = new TextArea();
        area.setWrapText(true);
        area.setPrefRowCount(rows);
        area.getStyleClass().add("mcp-text");
        return area;
    }

    /** Runs when the field is left, as the other fields of Configurações keep what is typed. */
    private static void onLeave(javafx.scene.control.TextInputControl field, Runnable keep) {
        field.focusedProperty().addListener((o, was, focused) -> {
            if (!focused) {
                keep.run();
            }
        });
    }

    private static HBox buttons(Node... buttons) {
        HBox row = new HBox(8, buttons);
        row.setAlignment(Pos.CENTER_RIGHT);
        row.getStyleClass().add("mcp-text-buttons");
        return row;
    }

    private Node instructions() {
        TextArea area = area(14);
        area.setText(texts.instructions());
        Button restore = new Button("Restaurar");
        restore.setDisable(!texts.instructionsChanged());
        onLeave(area, () -> {
            texts.setInstructions(area.getText());
            restore.setDisable(!texts.instructionsChanged());
        });
        restore.setOnAction(e -> {
            texts.setInstructions(null);
            area.setText(texts.instructions());
            restore.setDisable(true);
        });
        return new VBox(8, area, buttons(restore));
    }

    private Node tools() {
        ComboBox<String> tool = new ComboBox<>();
        tool.getItems().setAll(McpTexts.toolNames());
        tool.getSelectionModel().selectFirst();
        TextArea area = area(4);
        Button restore = new Button("Restaurar");
        Runnable show = () -> {
            String name = tool.getValue();
            area.setText(texts.tool(name));
            restore.setDisable(!texts.toolChanged(name));
        };
        tool.setOnAction(e -> show.run());
        onLeave(area, () -> {
            texts.setTool(tool.getValue(), area.getText());
            restore.setDisable(!texts.toolChanged(tool.getValue()));
        });
        restore.setOnAction(e -> {
            texts.setTool(tool.getValue(), null);
            show.run();
        });
        show.run();
        return new VBox(8, SettingsPages.row("Ferramenta", tool), area, buttons(restore));
    }

    private Node recipes() {
        ComboBox<String> recipe = new ComboBox<>();
        TextField title = new TextField();
        title.setPrefColumnCount(28);
        TextField description = new TextField();
        description.setPrefColumnCount(28);
        TextArea text = area(10);
        Button create = new Button("Nova receita");
        Button delete = new Button("Apagar");
        Button restore = new Button("Restaurar");
        Runnable[] show = new Runnable[1];
        Runnable fill = () -> {
            List<McpTexts.Recipe> all = texts.recipes();
            String chosen = recipe.getValue();
            recipe.getItems().setAll(all.stream().map(McpTexts.Recipe::name).toList());
            if (chosen == null || !recipe.getItems().contains(chosen)) {
                chosen = recipe.getItems().isEmpty() ? null : recipe.getItems().getFirst();
            }
            recipe.setValue(chosen);
            show[0].run();
        };
        show[0] = () -> {
            McpTexts.Recipe current = current(recipe.getValue());
            boolean none = current == null;
            title.setText(none ? "" : current.title());
            description.setText(none ? "" : current.description());
            text.setText(none ? "" : current.text());
            title.setDisable(none);
            description.setDisable(none);
            text.setDisable(none);
            delete.setDisable(none);
            McpTexts.Recipe original = none ? null : McpTexts.defaultRecipe(current.name());
            restore.setDisable(!texts.recipesChanged());
            restore.setText(original != null && !original.equals(current) ? "Restaurar esta" : "Restaurar todas");
        };
        recipe.setOnAction(e -> show[0].run());
        Runnable keep = () -> {
            McpTexts.Recipe current = current(recipe.getValue());
            if (current != null) {
                replace(current.name(), new McpTexts.Recipe(current.name(), title.getText(), description.getText(), text.getText()));
                show[0].run();
            }
        };
        onLeave(title, keep);
        onLeave(description, keep);
        onLeave(text, keep);
        create.setOnAction(e -> {
            List<McpTexts.Recipe> all = new ArrayList<>(texts.recipes());
            String name = free(all);
            all.add(new McpTexts.Recipe(name, "Nova receita", "", ""));
            texts.setRecipes(all);
            recipe.setValue(name);
            fill.run();
            title.requestFocus();
        });
        delete.setOnAction(e -> {
            List<McpTexts.Recipe> all = new ArrayList<>(texts.recipes());
            all.removeIf(r -> r.name().equals(recipe.getValue()));
            texts.setRecipes(all);
            recipe.setValue(null);
            fill.run();
        });
        restore.setOnAction(e -> {
            McpTexts.Recipe current = current(recipe.getValue());
            McpTexts.Recipe original = current == null ? null : McpTexts.defaultRecipe(current.name());
            if (original != null && !original.equals(current)) {
                replace(current.name(), original);
            } else {
                texts.setRecipes(null);
            }
            fill.run();
        });
        fill.run();
        return new VBox(8, SettingsPages.row("Receita", new HBox(8, recipe, create)),
                SettingsPages.row("Título", title), SettingsPages.row("Descrição", description), text,
                buttons(delete, restore));
    }

    private McpTexts.Recipe current(String name) {
        return name == null ? null : texts.recipes().stream().filter(r -> r.name().equals(name)).findFirst().orElse(null);
    }

    private void replace(String name, McpTexts.Recipe with) {
        List<McpTexts.Recipe> all = new ArrayList<>(texts.recipes());
        all.replaceAll(r -> r.name().equals(name) ? with : r);
        texts.setRecipes(all);
    }

    /** A name for a new recipe that no other has. */
    private static String free(List<McpTexts.Recipe> all) {
        for (int n = 1; ; n++) {
            String name = "receita-" + n;
            if (all.stream().noneMatch(r -> r.name().equals(name))) {
                return name;
            }
        }
    }
}
