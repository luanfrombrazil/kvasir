package io.github.luanfrombrazil.kvasir.ui;

import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The Novo menu, as IntelliJ's New: a search field on top that filters as one types, the plain
 * item first, a line, then the other items in alphabetical order, each with its icon. The marked
 * row moves with ↑ and ↓ and Enter takes it; the mouse marks and takes rows too.
 */
public final class NewMenu {

    /** One row: what it creates (null for the plain item), its name and its icon. */
    public record Item(String id, String name, String icon) {
    }

    private static final PseudoClass MARKED = PseudoClass.getPseudoClass("marked");

    private final VBox content = new VBox();
    private final TextField search = new TextField();
    private final VBox rows = new VBox();
    private final List<Item> firsts;
    private final List<Item> others;
    private final Consumer<String> chosen;
    private final List<Item> shown = new ArrayList<>();
    private final List<HBox> shownRows = new ArrayList<>();
    private int marked;
    private Runnable close = () -> {
    };

    /**
     * @param first  the plain item, always on top
     * @param others the rest, set in alphabetical order
     * @param chosen gets the id of the row taken
     */
    public NewMenu(Item first, List<Item> others, Consumer<String> chosen) {
        this(first == null ? List.of() : List.of(first), others, chosen);
    }

    /**
     * @param firsts the items always on top, in this order: the plain card and the shapes
     * @param others the types of the track, set in alphabetical order after a line
     * @param chosen gets the id of the row taken
     */
    public NewMenu(List<Item> firsts, List<Item> others, Consumer<String> chosen) {
        this.firsts = List.copyOf(firsts);
        this.others = others.stream()
                .sorted(Comparator.comparing((Item item) -> plain(item.name())).thenComparing(Item::name)).toList();
        this.chosen = chosen;
        content.getStyleClass().addAll("root", "new-menu");
        search.setPromptText("Buscar tipo");
        search.getStyleClass().add("new-menu-search");
        search.textProperty().addListener((o, a, b) -> filter(b));
        search.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DOWN) {
                mark(marked + 1);
                e.consume();
            } else if (e.getCode() == KeyCode.UP) {
                mark(marked - 1);
                e.consume();
            } else if (e.getCode() == KeyCode.ENTER) {
                take();
                e.consume();
            } else if (e.getCode() == KeyCode.ESCAPE) {
                close.run();
                e.consume();
            }
        });
        content.getChildren().setAll(search, rows);
        filter("");
    }

    /** Opens the menu at that point of the screen, with the search field ready. */
    public static NewMenu show(Node owner, double screenX, double screenY, Item first, List<Item> others,
                               Consumer<String> chosen) {
        return show(owner, screenX, screenY, first == null ? List.of() : List.of(first), others, chosen);
    }

    public static NewMenu show(Node owner, double screenX, double screenY, List<Item> firsts, List<Item> others,
                               Consumer<String> chosen) {
        NewMenu menu = new NewMenu(firsts, others, chosen);
        Popup popup = new Popup();
        popup.setAutoHide(true);
        popup.setHideOnEscape(true);
        popup.getContent().add(menu.content);
        menu.close = popup::hide;
        if (owner.getScene() != null) {
            popup.getScene().getStylesheets().setAll(owner.getScene().getStylesheets());
        }
        popup.show(owner, screenX, screenY);
        menu.search.requestFocus();
        return menu;
    }

    public Node node() {
        return content;
    }

    /** For tests: the names of the rows shown, in order. */
    public List<String> shownNames() {
        return shown.stream().map(Item::name).toList();
    }

    /** For tests: the name of the marked row, or null. */
    public String markedName() {
        return marked >= 0 && marked < shown.size() ? shown.get(marked).name() : null;
    }

    /** For tests and the keys: types into the search field. */
    public void type(String text) {
        search.setText(text);
    }

    /** ↑ and ↓, for tests. */
    public void move(int step) {
        mark(marked + step);
    }

    /** Enter: takes the marked row. */
    public void take() {
        if (marked >= 0 && marked < shown.size()) {
            Item item = shown.get(marked);
            close.run();
            chosen.accept(item.id());
        }
    }

    private void filter(String text) {
        String wanted = plain(text == null ? "" : text.strip());
        shown.clear();
        shownRows.clear();
        rows.getChildren().clear();
        List<Item> heads = firsts.stream().filter(item -> plain(item.name()).contains(wanted)).toList();
        boolean firstShown = !heads.isEmpty();
        heads.forEach(this::add);
        List<Item> matching = others.stream().filter(item -> plain(item.name()).contains(wanted)).toList();
        if (firstShown && !matching.isEmpty()) {
            Separator line = new Separator();
            line.getStyleClass().add("new-menu-line");
            rows.getChildren().add(line);
        }
        matching.forEach(this::add);
        mark(0);
    }

    private void add(Item item) {
        Region icon = (Region) Icons.icon(item.icon() == null || item.icon().isBlank() ? "card" : item.icon(), 16);
        Label name = new Label(item.name());
        name.setMinWidth(Region.USE_PREF_SIZE);
        HBox row = new HBox(10, icon, name);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("new-menu-row");
        row.setMaxWidth(Double.MAX_VALUE);
        int index = shown.size();
        row.setOnMouseEntered(e -> mark(index));
        row.setOnMouseClicked(e -> {
            mark(index);
            take();
        });
        shown.add(item);
        shownRows.add(row);
        rows.getChildren().add(row);
    }

    private void mark(int index) {
        if (shown.isEmpty()) {
            marked = -1;
            return;
        }
        marked = Math.max(0, Math.min(shown.size() - 1, index));
        for (int i = 0; i < shownRows.size(); i++) {
            shownRows.get(i).pseudoClassStateChanged(MARKED, i == marked);
        }
    }

    /** Without accents and in lower case, so "aula" finds "Aula" and "laboratorio" finds "Laboratório". */
    public static String plain(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}
