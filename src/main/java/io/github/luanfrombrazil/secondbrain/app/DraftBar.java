package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.mcp.Draft;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.function.Consumer;

/**
 * The bar of the draft over the graph (M-8, M-9): what the AI proposed, with Aceitar tudo and
 * Recusar tudo, and each change with its own Aceitar, Recusar and Editar. A deletion is shown
 * struck through until it is accepted. Hidden while the draft is empty.
 */
final class DraftBar extends VBox {

    interface Host {
        void acceptAll();

        void refuseAll();

        void accept(String changeId);

        void refuse(String changeId);

        void edit(Draft.Change change);
    }

    private final Host host;
    private final Label summary = new Label();
    private final VBox list = new VBox(2);
    private final Button toggle = new Button("Ver");
    private boolean open;

    DraftBar(Host host) {
        this.host = host;
        getStyleClass().add("draft-bar");
        setMaxWidth(640);
        setMaxHeight(USE_PREF_SIZE);
        summary.getStyleClass().add("draft-summary");
        Button acceptAll = new Button("Aceitar tudo");
        acceptAll.getStyleClass().add("draft-accept");
        acceptAll.setOnAction(e -> host.acceptAll());
        Button refuseAll = new Button("Recusar tudo");
        refuseAll.setOnAction(e -> host.refuseAll());
        toggle.setOnAction(e -> {
            open = !open;
            showList();
        });
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox top = new HBox(8, summary, space, toggle, refuseAll, acceptAll);
        top.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(top, list);
        show(List.of());
    }

    /** Shows the changes waiting; with none, the bar goes away. */
    void show(List<Draft.Change> changes) {
        setVisible(!changes.isEmpty());
        setManaged(!changes.isEmpty());
        summary.setText(changes.size() == 1 ? "A IA propôs 1 mudança" : "A IA propôs " + changes.size() + " mudanças");
        list.getChildren().clear();
        for (Draft.Change change : changes) {
            list.getChildren().add(row(change));
        }
        showList();
    }

    private void showList() {
        list.setVisible(open);
        list.setManaged(open);
        toggle.setText(open ? "Ocultar" : "Ver");
    }

    private HBox row(Draft.Change change) {
        Label text = new Label(change.describe());
        text.getStyleClass().add("draft-change");
        text.setMaxWidth(Double.MAX_VALUE);
        text.setMinWidth(0);
        if (change.deletion()) {
            text.getStyleClass().add("draft-deletion");
        }
        HBox.setHgrow(text, Priority.ALWAYS);
        HBox row = new HBox(6, text);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("draft-row");
        if (!io.github.luanfrombrazil.secondbrain.mcp.DraftApplier.editable(change).isEmpty()) {
            row.getChildren().add(button("Editar", () -> host.edit(change)));
        }
        row.getChildren().addAll(button("Recusar", () -> host.refuse(change.id())), button("Aceitar", () -> host.accept(change.id())));
        return row;
    }

    private static Button button(String text, Runnable action) {
        Button button = new Button(text);
        button.getStyleClass().add("draft-button");
        button.setOnAction(e -> action.run());
        return button;
    }

    /** For tests: the lines shown, one per change. */
    List<String> lines() {
        return list.getChildren().stream().map(node -> ((Label) ((HBox) node).getChildren().getFirst()).getText()).toList();
    }

    /** For tests: whether the line of this place is struck through. */
    boolean struck(int index) {
        return ((HBox) list.getChildren().get(index)).getChildren().getFirst().getStyleClass().contains("draft-deletion");
    }
}
