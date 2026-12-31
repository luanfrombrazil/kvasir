package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.mcp.Draft;
import io.github.luanfrombrazil.kvasir.track.Track;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import javafx.stage.PopupWindow;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The menu of the robot, at the foot of the module bar beside the tomato: the switch of the MCP
 * server, Conectar, the tracks with their Disponível para agentes and what the AI proposed.
 */
final class AiMenu extends VBox {

    /** What the menu reads and changes; the app gives it the AI and the tracks. */
    interface Host {
        boolean running();

        String state();

        void turn(boolean on);

        String connected();

        /** Turns the server on, writes it into Claude Code and Claude Desktop, and says how it went. */
        String connect();

        List<Track> tracks();

        void setAiVisible(Track track, boolean visible);

        List<Draft.Change> proposals();
    }

    private final Host host;
    private final Popup popup = new Popup();
    /** What the last Conectar said, shown in place of the clients until the menu closes. */
    private String said;

    AiMenu(Host host) {
        this.host = host;
        getStyleClass().addAll("root", "ai-menu");
        popup.setAutoHide(true);
        popup.getContent().setAll(this);
    }

    /** Opens the menu beside its button, growing up from it, as the tomato's does. */
    void open(Node button, boolean barOnRight) {
        if (popup.isShowing()) {
            popup.hide();
            return;
        }
        said = null;
        build();
        getStylesheets().setAll(button.getScene().getStylesheets());
        Bounds box = button.localToScreen(button.getBoundsInLocal());
        popup.setAnchorLocation(barOnRight ? PopupWindow.AnchorLocation.CONTENT_BOTTOM_RIGHT
                : PopupWindow.AnchorLocation.CONTENT_BOTTOM_LEFT);
        popup.show(button, barOnRight ? box.getMinX() - 8 : box.getMaxX() + 8, box.getCenterY() + 9);
        requestFocus();
    }

    /** Draws the menu again from what the host has now. */
    void build() {
        CheckBox on = toggle(host.running());
        on.setAccessibleText("Servidor MCP");
        Label state = label(host.state(), "ai-menu-note");
        on.setOnAction(e -> {
            host.turn(on.isSelected());
            build();
        });
        HBox server = row(label("Servidor MCP", "ai-menu-title"), on);

        Button connect = new Button("Conectar");
        connect.setOnAction(e -> {
            said = host.connect();
            build();
        });
        Label clients = label(said != null ? said : host.connected(), "ai-menu-note");
        clients.setWrapText(true);
        HBox connectRow = row(clients, connect);

        VBox tracks = new VBox(6);
        for (Track track : host.tracks()) {
            CheckBox visible = toggle(track.aiVisible());
            visible.setAccessibleText("Disponível para agentes: " + track.name());
            visible.setOnAction(e -> host.setAiVisible(track, visible.isSelected()));
            tracks.getChildren().add(row(new Label(track.name()), visible));
        }

        List<Draft.Change> proposals = host.proposals();
        Map<String, String> names = host.tracks().stream()
                .collect(Collectors.toMap(Track::id, Track::name, (a, b) -> a));
        VBox waiting = new VBox(4);
        for (Draft.Change change : proposals) {
            String track = names.get(change.trackId());
            Label line = label(track == null ? change.describe() : track + "  ·  " + change.describe(), "ai-menu-proposal");
            line.setWrapText(true);
            waiting.getChildren().add(line);
        }

        getChildren().setAll(server, state, connectRow, separator(),
                label("Disponível para agentes", "ai-menu-title"), tracks, separator(),
                row(label("Propostas", "ai-menu-title"), label(String.valueOf(proposals.size()), "ai-menu-count")), waiting);
    }

    private static Node separator() {
        Pane line = new Pane();
        line.getStyleClass().add("ai-menu-separator");
        return line;
    }

    private static CheckBox toggle(boolean on) {
        CheckBox box = new CheckBox();
        box.getStyleClass().add("switch");
        box.setSelected(on);
        return box;
    }

    private static HBox row(Node name, Node control) {
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox row = new HBox(8, name, space, control);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static Label label(String text, String style) {
        Label label = new Label(text);
        label.getStyleClass().add(style);
        return label;
    }

    /** For tests: the menu's own words, in order. */
    List<String> texts() {
        return texts(this);
    }

    private static List<String> texts(Node node) {
        java.util.ArrayList<String> found = new java.util.ArrayList<>();
        if (node instanceof Label label) {
            found.add(label.getText());
        } else if (node instanceof Button button) {
            found.add(button.getText());
        }
        if (node instanceof javafx.scene.Parent parent) {
            parent.getChildrenUnmodifiable().stream().map(AiMenu::texts).forEach(found::addAll);
        }
        return found;
    }

    /** For tests: the switches, the server's first and then one for each track. */
    List<CheckBox> switches() {
        return lookupAll(".switch").stream().filter(CheckBox.class::isInstance).map(CheckBox.class::cast).toList();
    }
}
