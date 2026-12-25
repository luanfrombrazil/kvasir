package io.github.luanfrombrazil.kvasir.ui;

import io.github.luanfrombrazil.kvasir.text.Fold;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;

import java.util.Map;
import java.util.function.Consumer;

/**
 * The grid of {@link Icons#CHOOSABLE}, with a search on top that finds them by name in Portuguese:
 * a click, or Enter on the first one left, takes the icon.
 */
public final class IconPicker {

    private static final PseudoClass CURRENT = PseudoClass.getPseudoClass("current");

    private final VBox content = new VBox(8);
    private final TextField search = new TextField();
    private final FlowPane grid = new FlowPane(4, 4);
    private final String current;
    private final Consumer<String> chosen;
    private Runnable close = () -> {
    };

    public IconPicker(String current, Consumer<String> chosen) {
        this.current = current;
        this.chosen = chosen;
        content.getStyleClass().addAll("root", "new-menu", "icon-picker");
        search.setPromptText("Buscar ícone");
        search.getStyleClass().add("new-menu-search");
        search.textProperty().addListener((o, a, b) -> fill(b));
        search.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && !grid.getChildren().isEmpty()) {
                ((Button) grid.getChildren().getFirst()).fire();
            } else if (e.getCode() == KeyCode.ESCAPE) {
                close.run();
            }
        });
        grid.setPrefWrapLength(8 * 32 + 7 * 4);
        content.getChildren().setAll(search, grid);
        fill("");
    }

    /** Opens the picker under that node. */
    public static IconPicker show(Node under, String current, Consumer<String> chosen) {
        IconPicker picker = new IconPicker(current, chosen);
        Popup popup = new Popup();
        popup.setAutoHide(true);
        popup.setHideOnEscape(true);
        popup.getContent().add(picker.content);
        picker.close = popup::hide;
        if (under.getScene() != null) {
            popup.getScene().getStylesheets().setAll(under.getScene().getStylesheets());
        }
        Bounds box = under.localToScreen(under.getBoundsInLocal());
        popup.show(under, box.getMinX(), box.getMaxY() + 4);
        picker.search.requestFocus();
        return picker;
    }

    public Node node() {
        return content;
    }

    /** For tests: how many icons the search leaves. */
    public int shownCount() {
        return grid.getChildren().size();
    }

    public void type(String text) {
        search.setText(text);
    }

    private void fill(String text) {
        String wanted = Fold.plain(text == null ? "" : text.strip());
        grid.getChildren().clear();
        for (Map.Entry<String, String> icon : Icons.CHOOSABLE.entrySet()) {
            if (!wanted.isEmpty() && !Fold.plain(icon.getValue()).contains(wanted)
                    && !icon.getKey().contains(wanted)) {
                continue;
            }
            Button button = new Button();
            button.setGraphic(Icons.icon(icon.getKey(), 18));
            button.getStyleClass().add("icon-choice");
            button.pseudoClassStateChanged(CURRENT, icon.getKey().equals(current));
            String words = icon.getValue();
            button.setTooltip(new Tooltip(words.substring(0, 1).toUpperCase() + words.substring(1)));
            button.setAccessibleText(icon.getKey());
            button.setOnAction(e -> {
                close.run();
                chosen.accept(icon.getKey());
            });
            grid.getChildren().add(button);
        }
    }
}
