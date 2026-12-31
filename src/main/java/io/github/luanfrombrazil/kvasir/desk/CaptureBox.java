package io.github.luanfrombrazil.kvasir.desk;

import io.github.luanfrombrazil.kvasir.ui.Icons;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.util.List;
import java.util.function.Consumer;

/** The small box over any program: the text to keep, Enter to save it, Esc to leave it. */
public final class CaptureBox {

    private static final double WIDTH = 560;
    private static final double SHADOW = 24;
    private static final double TOP = 220;
    private static final double TEXT_WIDTH = 460;
    private static final double MAX_HEIGHT = 220;

    private final Stage stage = new Stage(StageStyle.TRANSPARENT);
    private final TextArea text = new TextArea();

    public CaptureBox(List<String> stylesheets, Consumer<String> save) {
        text.setWrapText(true);
        text.getStyleClass().add("capture-text");
        text.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                stage.hide();
                e.consume();
            } else if (e.getCode() == KeyCode.ENTER) {
                e.consume();
                if (e.isShiftDown()) {
                    text.replaceSelection("\n");
                    return;
                }
                stage.hide();
                if (!text.getText().isBlank()) {
                    save.accept(text.getText());
                }
            }
        });
        text.textProperty().addListener((o, was, now) -> fit());
        HBox.setHgrow(text, Priority.ALWAYS);
        Label enter = new Label("↵");
        enter.getStyleClass().add("capture-enter");
        HBox box = new HBox(10, Icons.icon("vault", 24), text, enter);
        box.setAlignment(Pos.TOP_LEFT);
        box.getStyleClass().add("capture-box");
        VBox root = new VBox(box);
        root.setPadding(new Insets(SHADOW));
        root.getStyleClass().add("capture-window");
        Scene scene = new Scene(root, WIDTH + 2 * SHADOW, 120, Color.TRANSPARENT);
        scene.getStylesheets().setAll(stylesheets);
        stage.setTitle("Kvasir");
        stage.setScene(scene);
        stage.setAlwaysOnTop(true);
    }

    /** As tall as its text, up to a few lines. */
    private void fit() {
        Text measure = new Text(text.getText().isEmpty() ? " " : text.getText() + (text.getText().endsWith("\n") ? " " : ""));
        measure.setFont(text.getFont());
        measure.setWrappingWidth(TEXT_WIDTH - 8);
        double height = Math.min(MAX_HEIGHT, Math.ceil(measure.getLayoutBounds().getHeight()) + 6);
        text.setMinHeight(height);
        text.setPrefHeight(height);
        text.setMaxHeight(height);
        stage.sizeToScene();
    }

    public void open(String content) {
        text.setText(content == null ? "" : content.strip());
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        stage.setX(screen.getMinX() + (screen.getWidth() - WIDTH) / 2 - SHADOW);
        stage.setY(screen.getMinY() + TOP - SHADOW);
        stage.show();
        fit();
        stage.toFront();
        stage.requestFocus();
        text.requestFocus();
        text.end();
    }

    /** For tests. */
    public Stage stage() {
        return stage;
    }
}
