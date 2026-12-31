package io.github.luanfrombrazil.kvasir.reminder;

import io.github.luanfrombrazil.kvasir.ui.Icons;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.animation.PauseTransition;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;

/** The notices in the corner of the window, each with its buttons, until the user answers or closes them. */
public final class NoticeBoard extends VBox {

    private static final int MOST = 4;

    /** The notices past the most shown, the newest of them first. */
    private final Deque<Node> waiting = new ArrayDeque<>();

    /** @param run receives the button, to open a menu from it */
    public record Action(String name, boolean keeps, Consumer<Button> run) {

        public Action(String name, Runnable run) {
            this(name, false, button -> run.run());
        }
    }

    /**
     * @param key   a notice with the same key takes the place of the one before
     * @param place after "Kvasir · "
     * @param color a dot before the title, or null
     */
    public record Notice(String key, String place, String title, String detail, Color color, List<Action> actions) {
    }

    public NoticeBoard() {
        super(10);
        getStyleClass().add("notice-board");
        setPickOnBounds(false);
    }

    public void show(Notice notice) {
        show(notice, 0);
    }

    /** @param closeAfter the seconds until it goes away by itself; 0 keeps it until it is closed */
    public void show(Notice notice, int closeAfter) {
        remove(notice.key());
        Label place = new Label("Kvasir · " + notice.place());
        place.getStyleClass().add("notice-place");
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        Button close = new Button();
        close.setGraphic(Icons.icon("close", 14));
        close.getStyleClass().add("icon-button");
        close.setAccessibleText("Fechar aviso");
        close.setOnAction(e -> remove(notice.key()));
        Rectangle mark = new Rectangle(16, 16, Palette.ACCENT);
        mark.setArcWidth(6);
        mark.setArcHeight(6);
        HBox head = new HBox(8, mark, place, space, close);
        head.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label(notice.title(), notice.color() == null ? null : new Circle(4, notice.color()));
        title.getStyleClass().add("notice-title");
        Label detail = new Label(notice.detail());
        detail.getStyleClass().add("notice-detail");
        detail.setWrapText(true);
        HBox buttons = new HBox(8);
        for (Action action : notice.actions()) {
            Button button = new Button(action.name());
            button.setMaxWidth(Double.MAX_VALUE);
            button.setPrefWidth(164);
            HBox.setHgrow(button, Priority.ALWAYS);
            button.setOnAction(e -> {
                if (!action.keeps()) {
                    remove(notice.key());
                }
                action.run().accept(button);
            });
            buttons.getChildren().add(button);
        }
        VBox box = new VBox(8, head, title, detail, buttons);
        box.getStyleClass().add("notice");
        box.setUserData(notice.key());
        getChildren().add(box);
        if (getChildren().size() > MOST) {
            // The oldest steps aside, to come back when one shown is closed: none is lost unseen.
            waiting.push(getChildren().removeFirst());
        }
        if (closeAfter > 0) {
            PauseTransition wait = new PauseTransition(Duration.seconds(closeAfter));
            wait.setOnFinished(e -> close(box));
            wait.play();
        }
    }

    public void remove(String key) {
        waiting.removeIf(box -> key.equals(box.getUserData()));
        getChildren().removeIf(box -> key.equals(box.getUserData()));
        refill();
    }

    /** Takes this notice away, and not one shown since under the same key. */
    private void close(Node box) {
        waiting.remove(box);
        getChildren().remove(box);
        refill();
    }

    private void refill() {
        while (getChildren().size() < MOST && !waiting.isEmpty()) {
            getChildren().addFirst(waiting.pop());
        }
    }
}
