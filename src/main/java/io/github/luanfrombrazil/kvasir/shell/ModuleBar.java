package io.github.luanfrombrazil.kvasir.shell;

import io.github.luanfrombrazil.kvasir.ui.Icons;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The bar of modules on the side of the window, as in VS Code and Obsidian (D-84): one icon per
 * module, the open one marked by a blue line on its edge. A right click opens a menu with a box
 * per module to show or hide it, where the bar sits and where the side panel goes.
 */
public final class ModuleBar extends VBox {

    /** The width of the bar, also what is left of the side when the explorer is collapsed. */
    public static final double WIDTH = 44;
    private static final double ICON = 18;
    private static final Color IDLE = Palette.TEXT_3;
    private static final Color ACTIVE = Palette.TEXT;
    private static final PseudoClass OPEN = PseudoClass.getPseudoClass("open");

    /** What the app does with the bar: it never decides by itself what a module shows. */
    public interface Host {
        /** A click on a module that is shown in the bar. */
        void open(BarModule module);

        /** The boxes of the right click menu changed; the set holds the ids of hidden modules. */
        void hiddenChanged(Set<String> hidden);

        /** "Posição da barra": true puts the bar on the right edge of the window. */
        default void barOnRight(boolean right) {
        }

        /** "Mover painel lateral": true puts the side panel on the right of the center. */
        default void panelOnRight(boolean right) {
        }

        /** The side panel's button on top of the bar, there while the panel is closed (D-113). */
        default void expandPanel() {
        }
    }

    private final Button panelButton = new Button();
    private boolean panelClosed;

    /** Shows the side panel's button on top of the bar: only while the panel is closed. */
    public void showPanelButton(boolean closed) {
        panelClosed = closed;
        rebuild();
    }

    /** For tests: whether the side panel's button is on the bar. */
    public boolean panelButtonShown() {
        return top.getChildren().contains(panelButton);
    }

    /** For tests: a click on the side panel's button. */
    public void clickPanelButton() {
        panelButton.fire();
    }

    private final List<BarModule> modules;
    private final Set<String> hidden = new LinkedHashSet<>();
    private final Map<String, Button> buttons = new LinkedHashMap<>();
    private final VBox top = new VBox();
    private final VBox bottom = new VBox();
    private final Host host;
    private final Map<String, Ring> rings = new HashMap<>();
    /** The whole rings that pulse, fading and coming back, and their animations. */
    private final Map<String, Color> pulses = new HashMap<>();
    private final Map<String, javafx.animation.FadeTransition> pulsing = new HashMap<>();
    private String active;
    private boolean onRight;
    private boolean panelRight;

    public ModuleBar(List<BarModule> modules, Set<String> hidden, Host host) {
        this.modules = List.copyOf(modules);
        this.hidden.addAll(hidden);
        this.host = host;
        getStyleClass().add("module-bar");
        setMinWidth(WIDTH);
        setPrefWidth(WIDTH);
        setMaxWidth(WIDTH);
        Pane space = new Pane();
        VBox.setVgrow(space, Priority.ALWAYS);
        // The empty part between the groups also takes the right click.
        space.setMinHeight(0);
        getChildren().setAll(top, space, bottom);
        setOnContextMenuRequested(e -> {
            menu().show(this, e.getScreenX(), e.getScreenY());
            e.consume();
        });
        // A change may come from any thread, such as when the settings are read.
        Shortcuts.addListener(() -> {
            if (javafx.application.Platform.isFxApplicationThread()) {
                rebuild();
            } else {
                javafx.application.Platform.runLater(this::rebuild);
            }
        });
        rebuild();
    }

    /** Marks the module that is open in the center, or in the side panel; null for none. */
    public void setActive(String id) {
        active = id;
        buttons.forEach((key, button) -> paint(key, button));
    }

    private record Ring(double progress, Color color) {
    }

    /** A ring around the icon of a module, filled from 0 to 1; a negative number takes it away. */
    public void setRing(String id, double progress, Color color) {
        Ring before = progress < 0 ? rings.remove(id) : rings.put(id, new Ring(progress, color));
        if (buttons.containsKey(id) && (before != null || progress >= 0)) {
            paint(id, buttons.get(id));
        }
    }

    /** The cycle of a pulsing ring: from its color to almost clear and back. */
    static final javafx.util.Duration PULSE = javafx.util.Duration.seconds(3);

    /**
     * A whole ring around the icon of a module that slowly fades and comes back, as long as
     * something of the module is running (the MCP server); null takes it away.
     */
    public void setPulse(String id, Color color) {
        Color before = color == null ? pulses.remove(id) : pulses.put(id, color);
        if (buttons.containsKey(id) && !java.util.Objects.equals(before, color)) {
            paint(id, buttons.get(id));
        }
    }

    /** For tests: whether the module's ring pulses now. */
    public boolean pulses(String id) {
        javafx.animation.FadeTransition fade = pulsing.get(id);
        return fade != null && fade.getStatus() == javafx.animation.Animation.Status.RUNNING;
    }

    private Node pulse(String id, Color color) {
        Circle circle = new Circle(13, null);
        circle.setStroke(color);
        circle.setStrokeWidth(2);
        javafx.animation.FadeTransition fade = new javafx.animation.FadeTransition(PULSE.divide(2), circle);
        fade.setFromValue(1);
        fade.setToValue(0.15);
        fade.setAutoReverse(true);
        fade.setCycleCount(javafx.animation.Animation.INDEFINITE);
        fade.setInterpolator(javafx.animation.Interpolator.EASE_BOTH);
        pulsing.put(id, fade);
        fade.play();
        return circle;
    }

    private static Node[] ring(Ring ring) {
        Circle track = new Circle(13, null);
        track.setStroke(Palette.BORDER);
        track.setStrokeWidth(2);
        Arc done = new Arc(0, 0, 13, 13, 90, -360 * Math.min(1, ring.progress()));
        done.setType(ArcType.OPEN);
        done.setFill(null);
        done.setStroke(ring.color());
        done.setStrokeWidth(2);
        // The arc alone would be centered by what it covers so far, not by its circle.
        Pane arc = new Pane(done);
        done.setCenterX(14);
        done.setCenterY(14);
        arc.setMaxSize(28, 28);
        return new Node[]{track, arc};
    }

    public String active() {
        return active;
    }

    public Set<String> hidden() {
        return Set.copyOf(hidden);
    }

    public boolean isShown(String id) {
        return !hidden.contains(id);
    }

    /** Shows or hides a module, as its box in the menu does. */
    public void setHidden(String id, boolean hide) {
        boolean changed = hide ? hidden.add(id) : hidden.remove(id);
        if (changed) {
            rebuild();
            host.hiddenChanged(hidden());
        }
    }

    public void setSides(boolean barRight, boolean panelOnRight) {
        onRight = barRight;
        panelRight = panelOnRight;
        pseudoClassStateChanged(PseudoClass.getPseudoClass("right"), barRight);
    }

    /** Ctrl Shift and a letter opens the module of that shortcut, if it is shown. */
    public boolean handleKey(KeyEvent event) {
        for (BarModule module : modules) {
            if (keys(module) != null && keys(module).match(event) && !hidden.contains(module.id())) {
                host.open(module);
                event.consume();
                return true;
            }
        }
        return false;
    }

    /** For tests: the ids of the icons on the bar, in order. */
    public List<String> shownIds() {
        return modules.stream().filter(m -> !hidden.contains(m.id())).map(BarModule::id).toList();
    }

    private void rebuild() {
        pulsing.values().forEach(javafx.animation.FadeTransition::stop);
        pulsing.clear();
        top.getChildren().clear();
        bottom.getChildren().clear();
        buttons.clear();
        if (panelClosed) {
            panelButton.getStyleClass().setAll("button", "module-button", "panel-button");
            panelButton.setFocusTraversable(false);
            panelButton.setTooltip(new Tooltip("Expandir o painel lateral"));
            panelButton.setAccessibleText("Painel lateral");
            StackPane graphic = new StackPane(Icons.icon("panel", ICON, IDLE));
            graphic.setMinSize(WIDTH, 40);
            graphic.setPrefSize(WIDTH, 40);
            graphic.setMaxSize(WIDTH, 40);
            panelButton.setGraphic(graphic);
            panelButton.setOnAction(e -> host.expandPanel());
            top.getChildren().add(panelButton);
        }
        for (BarModule module : modules) {
            if (hidden.contains(module.id())) {
                continue;
            }
            Button button = new Button();
            button.getStyleClass().add("module-button");
            button.setFocusTraversable(false);
            String tip = keys(module) == null ? module.name()
                    : module.name() + "  " + shortcutText(module);
            button.setTooltip(new Tooltip(tip));
            button.setAccessibleText(module.name());
            button.setOnAction(e -> host.open(module));
            paint(module.id(), button);
            buttons.put(module.id(), button);
            (module.bottom() ? bottom : top).getChildren().add(button);
        }
    }

    private void paint(String id, Button button) {
        boolean open = id.equals(active);
        BarModule module = modules.stream().filter(m -> m.id().equals(id)).findFirst().orElseThrow();
        Region mark = new Region();
        mark.getStyleClass().add("module-mark");
        mark.setVisible(open);
        Ring ring = rings.get(id);
        Color pulse = pulses.get(id);
        javafx.animation.FadeTransition old = pulsing.remove(id);
        if (old != null) {
            old.stop();
        }
        StackPane graphic = new StackPane(Icons.icon(module.icon(), ICON, open || ring != null || pulse != null ? ACTIVE : IDLE), mark);
        if (ring != null) {
            graphic.getChildren().addAll(0, List.of(ring(ring)));
        }
        if (pulse != null) {
            graphic.getChildren().add(0, pulse(id, pulse));
        }
        StackPane.setAlignment(mark, onRight ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
        graphic.setMinSize(WIDTH, 40);
        graphic.setPrefSize(WIDTH, 40);
        graphic.setMaxSize(WIDTH, 40);
        button.setGraphic(graphic);
        button.pseudoClassStateChanged(OPEN, open);
    }

    private ContextMenu menu() {
        ContextMenu menu = new ContextMenu();
        menu.getStyleClass().add("module-menu");
        for (BarModule module : modules) {
            if (module.kind() == BarModule.Kind.ACTION || module.bottom()) {
                continue;
            }
            menu.getItems().add(checkItem(module));
        }
        menu.getItems().add(new SeparatorMenuItem());
        Menu side = new Menu("Posição da barra");
        MenuItem left = new MenuItem("Esquerda");
        left.setOnAction(e -> host.barOnRight(false));
        MenuItem right = new MenuItem("Direita");
        right.setOnAction(e -> host.barOnRight(true));
        side.getItems().setAll(left, right);
        MenuItem panel = new MenuItem(panelRight ? "Mover painel lateral para a esquerda"
                : "Mover painel lateral para a direita");
        panel.setOnAction(e -> host.panelOnRight(!panelRight));
        menu.getItems().addAll(side, panel);
        return menu;
    }

    /** A row with the check, the name and the shortcut in the monospaced font, as in the screens. */
    private MenuItem checkItem(BarModule module) {
        boolean shown = !hidden.contains(module.id());
        StackPane check = new StackPane();
        check.setMinWidth(16);
        check.setPrefWidth(16);
        if (shown) {
            check.getChildren().add(Icons.icon("check", 14, ACTIVE));
        }
        Label name = new Label(module.name());
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox row = new HBox(10, check, name, space);
        if (keys(module) != null) {
            Label keys = new Label(shortcutText(module));
            keys.getStyleClass().add("menu-shortcut");
            row.getChildren().add(keys);
        }
        row.setAlignment(Pos.CENTER_LEFT);
        row.setMinWidth(270);
        CustomMenuItem item = new CustomMenuItem(row);
        item.setOnAction(e -> setHidden(module.id(), shown));
        return item;
    }

    /** "Ctrl Shift E": the keys with spaces, as written everywhere in the screens. */
    private static String shortcutText(BarModule module) {
        return Shortcuts.text(keys(module));
    }

    /** The module's keys now: the ones chosen in Configurações, or the ones it came with. */
    private static javafx.scene.input.KeyCombination keys(BarModule module) {
        boolean listed = Shortcuts.actions().stream().anyMatch(a -> a.id().equals(Shortcuts.MODULE + module.id()));
        return listed ? Shortcuts.of(Shortcuts.MODULE + module.id()) : module.shortcut();
    }

    /** For tests and for the host: the modules in the order of the bar. */
    public List<BarModule> modules() {
        return new ArrayList<>(modules);
    }

    /** Applies a function to the button of a module, if it is on the bar (for focus rings and tests). */
    public void withButton(String id, Consumer<Node> action) {
        Button button = buttons.get(id);
        if (button != null) {
            action.accept(button);
        }
    }
}
