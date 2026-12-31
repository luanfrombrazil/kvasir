package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.reader.Pages.Mark;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.UnaryOperator;

/** The marks and notes of a document, by chapter. */
final class MarksList extends VBox {

    /** What the list asks of the reader. */
    interface Host {
        void open(Mark mark);

        /** Changes each of the marks; null takes it away. */
        void change(List<Mark> marks, UnaryOperator<Mark> change);

        /** The new text of a note, "" for none, or null when nothing changes. */
        String askNote(String now);
    }

    private static final PseudoClass ON = PseudoClass.getPseudoClass("on");
    private static final String ALL = "all";
    private static final String NOTED = "noted";

    private final Pages pages;
    private final Host host;
    private final VBox rows = new VBox(2);
    private final Label count = new Label();
    private final List<Button> filters = new ArrayList<>();
    private List<Mark> marks = List.of();
    /** {@link #ALL}, {@link #NOTED} or a color. */
    private String filter = ALL;

    MarksList(Pages pages, Host host) {
        super(10);
        this.pages = pages;
        this.host = host;
        ScrollPane scroll = ReaderDrawer.scroll(rows);
        HBox bar = new HBox(4, chip("Todas", ALL), chip("Só com nota", NOTED));
        bar.setAlignment(Pos.CENTER_LEFT);
        for (String[] color : ReaderView.MARK_COLORS) {
            Button dot = new Button(null, new Circle(6, Color.web(color[1])));
            dot.getStyleClass().add("reader-mark-color");
            dot.setTooltip(new Tooltip(color[0]));
            dot.setAccessibleText(color[0]);
            bar.getChildren().add(filter(dot, color[1]));
        }
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        count.getStyleClass().add("reader-meta");
        count.setMinWidth(Region.USE_PREF_SIZE);
        bar.getChildren().addAll(space, count);
        getChildren().setAll(bar, scroll);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        setPadding(new Insets(14, 12, 12, 12));
    }

    private Button chip(String text, String value) {
        Button chip = new Button(text);
        chip.getStyleClass().add("shelf-chip");
        chip.setMinWidth(Region.USE_PREF_SIZE);
        return filter(chip, value);
    }

    private Button filter(Button button, String value) {
        button.setUserData(value);
        button.setOnAction(e -> {
            filter = value.equals(filter) ? ALL : value;
            fill(marks);
        });
        filters.add(button);
        return button;
    }

    void fill(List<Mark> value) {
        marks = List.copyOf(value);
        filters.forEach(f -> f.pseudoClassStateChanged(ON, f.getUserData().equals(filter)));
        List<List<Mark>> shown = groups(marks).stream().filter(g -> matches(g.getFirst())).sorted(Comparator
                .comparing((List<Mark> g) -> g.getFirst().chapter()).thenComparing(g -> g.getFirst().block())
                .thenComparing(g -> g.getFirst().start())).toList();
        count.setText(String.valueOf(shown.size()));
        rows.getChildren().clear();
        if (shown.isEmpty()) {
            rows.getChildren().add(ReaderDrawer.meta("Nenhuma marcação."));
        }
        String chapter = null;
        List<Label> numbers = new ArrayList<>();
        for (List<Mark> group : shown) {
            String title = pages.chapterOf(group.getFirst());
            if (!title.equals(chapter) && !title.isBlank()) {
                Label name = new Label(title);
                name.getStyleClass().add("reader-mark-chapter");
                rows.getChildren().add(name);
            }
            chapter = title;
            Label number = ReaderDrawer.number(group.getFirst());
            numbers.add(number);
            rows.getChildren().add(row(group, number));
        }
        ReaderDrawer.fillNumbers(pages, numbers);
    }

    private boolean matches(Mark mark) {
        return switch (filter) {
            case ALL -> true;
            case NOTED -> mark.note() != null;
            default -> filter.equalsIgnoreCase(mark.color());
        };
    }

    /** A selection over many paragraphs is kept as one mark for each, all with the whole text: here it is one. */
    static List<List<Mark>> groups(List<Mark> marks) {
        List<List<Mark>> groups = new ArrayList<>();
        int written = 0;
        for (Mark mark : marks) {
            int length = mark.end() - mark.start();
            Mark first = groups.isEmpty() ? null : groups.getLast().getFirst();
            if (first != null && first.text().equals(mark.text()) && first.color().equals(mark.color())
                    && java.util.Objects.equals(first.note(), mark.note()) && written + length <= mark.text().length()) {
                groups.getLast().add(mark);
                written += length;
            } else {
                groups.add(new ArrayList<>(List.of(mark)));
                written = length;
            }
        }
        return groups;
    }

    private HBox row(List<Mark> group, Label number) {
        Mark mark = group.getFirst();
        Region bar = new Region();
        bar.getStyleClass().add("reader-mark-bar");
        bar.setStyle("-fx-background-color: " + mark.color() + ";");
        Label passage = text(mark.text().replaceAll("\\s+", " "), "reader-mark-text");
        HBox top = new HBox(8, passage, number);
        HBox.setHgrow(passage, Priority.ALWAYS);
        VBox words = new VBox(6, top);
        if (mark.note() != null) {
            words.getChildren().add(text(mark.note(), "reader-mark-note"));
        }
        words.setMinWidth(0);
        HBox.setHgrow(words, Priority.ALWAYS);
        HBox row = new HBox(8, bar, words);
        row.getStyleClass().addAll("reader-place", "reader-mark");
        row.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                host.open(mark);
            }
        });
        row.setOnContextMenuRequested(e -> {
            menu(group).show(row, e.getScreenX(), e.getScreenY());
            e.consume();
        });
        return row;
    }

    /** At most three lines, by the height the style sheet gives it. */
    private static Label text(String words, String style) {
        Label label = new Label(words);
        label.getStyleClass().add(style);
        label.setWrapText(true);
        label.setMinWidth(0);
        label.setMaxWidth(Double.MAX_VALUE);
        label.setAlignment(Pos.TOP_LEFT);
        return label;
    }

    /** The text of a mark: one over several paragraphs is a part in each, and each part keeps the whole text. */
    static String passage(List<Mark> group) {
        return group.getFirst().text();
    }

    private ContextMenu menu(List<Mark> group) {
        Menu colors = new Menu("Mudar cor");
        for (String[] color : ReaderView.MARK_COLORS) {
            MenuItem item = new MenuItem(color[0], new Circle(5, Color.web(color[1])));
            item.setOnAction(e -> host.change(group, m ->
                    new Mark(m.chapter(), m.block(), m.start(), m.end(), color[1], m.note(), m.text(), m.id())));
            colors.getItems().add(item);
        }
        MenuItem note = new MenuItem("Editar nota…");
        note.setOnAction(e -> {
            String text = host.askNote(group.getFirst().note() == null ? "" : group.getFirst().note());
            if (text != null) {
                host.change(group, m -> new Mark(m.chapter(), m.block(), m.start(), m.end(), m.color(),
                        text.isEmpty() ? null : text, m.text(), m.id()));
            }
        });
        MenuItem go = new MenuItem("Ir para");
        go.getStyleClass().add("menu-main");
        go.setOnAction(e -> host.open(group.getFirst()));
        MenuItem copy = new MenuItem("Copiar texto");
        copy.setOnAction(e -> {
            javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
            content.putString(passage(group));
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);
        });
        MenuItem remove = new MenuItem("Remover");
        remove.setOnAction(e -> host.change(group, m -> null));
        return new ContextMenu(go, new javafx.scene.control.SeparatorMenuItem(), colors, note, copy,
                new javafx.scene.control.SeparatorMenuItem(), remove);
    }
}
