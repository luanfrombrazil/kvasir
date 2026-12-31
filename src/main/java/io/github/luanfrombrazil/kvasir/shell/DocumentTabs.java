package io.github.luanfrombrazil.kvasir.shell;

import io.github.luanfrombrazil.kvasir.ui.Icons;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

import java.util.ArrayList;
import java.util.List;

/**
 * The tabs of open documents at the top of the center, as files in VS Code (D-84). Only
 * documents get a tab (a note, a book, slides, or the start page of a new tab); modules never do.
 */
public final class DocumentTabs extends HBox {

    private static final PseudoClass OPEN = PseudoClass.getPseudoClass("open");

    /**
     * @param key   unique among the open tabs
     * @param title shown on the tab, shortened when long
     * @param icon  a name of {@link Icons}, or null for none
     */
    public record Tab(String key, String title, String icon) {
    }

    public interface Host {
        void select(String key);

        void close(String key);

        /** The + after the last tab: a new tab with the start page. */
        void add();

        /** Right click on a tab: its menu. */
        default void menu(String key, javafx.scene.Node owner, double screenX, double screenY) {
        }
    }

    private final List<Tab> tabs = new ArrayList<>();
    private final Host host;
    private String active;

    public DocumentTabs(Host host) {
        super(2);
        this.host = host;
        getStyleClass().add("document-tabs");
        setAlignment(Pos.BOTTOM_LEFT);
        setMinWidth(0);
        HBox.setHgrow(this, Priority.SOMETIMES);
        rebuild();
    }

    public void setTabs(List<Tab> open, String activeKey) {
        tabs.clear();
        tabs.addAll(open);
        active = activeKey;
        rebuild();
    }

    public List<Tab> tabs() {
        return List.copyOf(tabs);
    }

    public String active() {
        return active;
    }

    private void rebuild() {
        getChildren().clear();
        for (Tab tab : tabs) {
            Label title = new Label(tab.title());
            title.getStyleClass().add("document-tab-title");
            title.setMinWidth(0);
            title.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(title, Priority.ALWAYS);
            if (tab.icon() != null) {
                title.setGraphic(Icons.icon(tab.icon(), 14));
                title.setGraphicTextGap(8);
            }
            Button close = new Button();
            close.setGraphic(Icons.icon("close", 14));
            close.getStyleClass().addAll("icon-button", "document-tab-close");
            close.setFocusTraversable(false);
            close.setTooltip(new Tooltip("Fechar"));
            close.setOnAction(e -> host.close(tab.key()));
            HBox box = new HBox(6, title, close);
            box.setAlignment(Pos.CENTER_LEFT);
            box.getStyleClass().add("document-tab");
            box.pseudoClassStateChanged(OPEN, tab.key().equals(active));
            box.setOnMouseClicked(e -> {
                // The middle button closes a tab, as in browsers and editors.
                if (e.getButton() == MouseButton.MIDDLE) {
                    host.close(tab.key());
                } else if (e.getButton() == MouseButton.PRIMARY) {
                    host.select(tab.key());
                }
            });
            box.setOnContextMenuRequested(e -> {
                host.menu(tab.key(), box, e.getScreenX(), e.getScreenY());
                e.consume();
            });
            Tooltip.install(box, new Tooltip(tab.title()));
            getChildren().add(box);
        }
        Button add = new Button();
        add.setGraphic(Icons.icon("plus", 16));
        add.getStyleClass().addAll("icon-button", "document-tab-add");
        add.setFocusTraversable(false);
        add.setTooltip(new Tooltip("Nova aba"));
        add.setOnAction(e -> host.add());
        HBox.setMargin(add, new javafx.geometry.Insets(0, 0, 4, 4));
        getChildren().add(add);
    }
}
