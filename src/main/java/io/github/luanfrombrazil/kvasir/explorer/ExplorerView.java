package io.github.luanfrombrazil.kvasir.explorer;

import io.github.luanfrombrazil.kvasir.calendar.CalendarSettings;
import io.github.luanfrombrazil.kvasir.ui.Icons;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The Explorador in the center (D-113): the files of the vault in detail, one row per track,
 * folder, card, inner graph and file, with its kind, when it changed and, for a file, its size.
 * Folders open and close; what a row is and what its menu offers come from the host.
 */
public final class ExplorerView extends ScrollPane {

    /** One row: a track, a folder, a card or a file, with the rows inside it. */
    public record Item(String id, String name, String icon, Color iconColor, String kind, Instant modified,
                       Long size, List<Item> children) {

        public boolean folder() {
            return !children.isEmpty();
        }
    }

    /** What the app does with a row. */
    public interface Host {
        void open(Item item);

        void menu(Item item, Node at, double screenX, double screenY);

        void spaceMenu(Node at, double screenX, double screenY);
    }

    static final double KIND = 150;
    static final double MODIFIED = 130;
    static final double SIZE = 80;
    private static final double INDENT = 18;
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.of("pt", "BR"));

    private final VBox rows = new VBox();
    private final Set<String> closed = new HashSet<>();
    private final Host host;
    private List<Item> items = List.of();
    private String selected;

    public ExplorerView(Host host) {
        this.host = host;
        getStyleClass().add("explorer-view");
        setFitToWidth(true);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        Label heading = new Label("Explorador", Icons.icon("folder", 16));
        heading.setGraphicTextGap(8);
        heading.getStyleClass().add("home-heading");
        VBox table = new VBox(heading, header(), rows);
        VBox.setMargin(heading, new Insets(0, 0, 12, 0));
        table.setMaxWidth(1040);
        table.getStyleClass().add("explorer-table");
        StackPane page = new StackPane(table);
        StackPane.setAlignment(table, Pos.TOP_CENTER);
        page.setPadding(new Insets(56, 32, 48, 32));
        page.getStyleClass().add("explorer-page");
        page.setOnContextMenuRequested(e -> {
            host.spaceMenu(page, e.getScreenX(), e.getScreenY());
            e.consume();
        });
        setContent(page);
    }

    public void show(List<Item> shown) {
        items = List.copyOf(shown);
        draw();
    }

    /** For tests: the rows drawn, by name, in order. */
    public List<String> rowNames() {
        return rows.getChildren().stream().map(n -> ((Label) n.lookup(".explorer-name")).getText()).toList();
    }

    /** Opens or closes a folder, as a click on its arrow does. */
    public void toggle(String id) {
        if (!closed.remove(id)) {
            closed.add(id);
        }
        draw();
    }

    private Node header() {
        Region arrow = new Region();
        fix(arrow, 16);
        HBox row = new HBox(6, arrow, column("Nome", -1), column("Tipo", KIND), column("Modificado", MODIFIED),
                column("Tamanho", SIZE));
        row.getStyleClass().add("explorer-header");
        row.setPadding(new Insets(0, 12, 6, 12));
        return row;
    }

    private static Label column(String name, double width) {
        Label label = new Label(name);
        label.getStyleClass().add("explorer-column");
        if (width < 0) {
            label.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(label, Priority.ALWAYS);
        } else {
            fix(label, width);
        }
        return label;
    }

    private static void fix(Region region, double width) {
        region.setMinWidth(width);
        region.setPrefWidth(width);
        region.setMaxWidth(width);
    }

    private void draw() {
        rows.getChildren().clear();
        for (Item item : items) {
            add(item, 0);
        }
    }

    private void add(Item item, int depth) {
        rows.getChildren().add(row(item, depth));
        if (item.folder() && !closed.contains(item.id())) {
            for (Item child : item.children()) {
                add(child, depth + 1);
            }
        }
    }

    private Node row(Item item, int depth) {
        StackPane arrow = new StackPane();
        fix(arrow, 16);
        if (item.folder()) {
            arrow.getChildren().add(Icons.icon(closed.contains(item.id()) ? "chevron-right" : "chevron-down", 12));
            arrow.getStyleClass().add("explorer-arrow");
            arrow.setOnMouseClicked(e -> {
                toggle(item.id());
                e.consume();
            });
        }
        Label name = new Label(item.name(), item.iconColor() == null ? Icons.icon(item.icon(), 16)
                : Icons.icon(item.icon(), 16, item.iconColor()));
        name.setGraphicTextGap(8);
        name.getStyleClass().add("explorer-name");
        name.setMinWidth(0);
        name.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(name, Priority.ALWAYS);
        Label kind = meta(item.kind(), KIND);
        Label modified = meta(item.modified() == null ? "" : WHEN.format(item.modified().atZone(CalendarSettings.appZone())), MODIFIED);
        modified.getStyleClass().add("explorer-mono");
        Label size = meta(item.size() == null ? "" : size(item.size()), SIZE);
        size.getStyleClass().add("explorer-mono");
        HBox row = new HBox(6, arrow, name, kind, modified, size);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(0, 12, 0, 12 + depth * INDENT));
        row.getStyleClass().add("explorer-row");
        if (item.id().equals(selected)) {
            row.getStyleClass().add("selected");
        }
        row.setOnMouseClicked(e -> {
            if (e.getButton() != MouseButton.PRIMARY) {
                return;
            }
            selected = item.id();
            rows.getChildren().forEach(n -> n.getStyleClass().remove("selected"));
            row.getStyleClass().add("selected");
            if (e.getClickCount() == 2) {
                if (item.folder() && item.kind().equals("Pasta")) {
                    toggle(item.id());
                } else {
                    host.open(item);
                }
            }
        });
        row.setOnContextMenuRequested(e -> {
            host.menu(item, row, e.getScreenX(), e.getScreenY());
            e.consume();
        });
        return row;
    }

    private static Label meta(String text, double width) {
        Label label = new Label(text);
        label.getStyleClass().add("explorer-meta");
        fix(label, width);
        return label;
    }

    /** "12 KB", "3,4 MB": the size as Windows writes it. */
    static String size(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024) {
            return Math.round(kb) + " KB";
        }
        return String.format(Locale.of("pt", "BR"), "%.1f MB", kb / 1024);
    }
}
