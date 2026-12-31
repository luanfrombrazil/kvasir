package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.reader.Pages.Mark;
import javafx.animation.PauseTransition;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** The drawer on the left of the reader: the contents, the marks and the bookmarks, one tab each. */
final class ReaderDrawer extends VBox {

    static final double WIDTH = 320;

    enum Tab {
        CONTENTS("Sumário"), MARKS("Marcações"), BOOKMARKS("Marcadores");

        final String label;

        Tab(String label) {
            this.label = label;
        }
    }

    interface Host extends MarksList.Host {
        void removeBookmark(Mark bookmark);

        /** Gives the bookmark a name of its own; "" goes back to the chapter. */
        default void renameBookmark(Mark bookmark, String name) {
        }

        /** The name typed for a bookmark, or null when nothing changes. */
        default String askName(String now) {
            return askNote(now);
        }
    }

    private static final PseudoClass ON = PseudoClass.getPseudoClass("on");

    private final Pages pages;
    private final Host host;
    private final Map<Tab, Button> tabs = new EnumMap<>(Tab.class);
    private final ContentsList contents;
    private final MarksList marksList;
    private final VBox bookmarkRows = new VBox(2);
    private final Map<Tab, Node> bodies = new EnumMap<>(Tab.class);
    private List<Mark> marks = List.of();
    private List<Mark> bookmarks = List.of();
    private Tab tab;

    /** @param onTab called when another tab is chosen in the drawer itself */
    ReaderDrawer(Pages pages, Host host, Consumer<Tab> onTab) {
        this.pages = pages;
        this.host = host;
        getStyleClass().add("reader-drawer");
        HBox bar = new HBox(22);
        bar.getStyleClass().add("reader-tabs");
        for (Tab each : Tab.values()) {
            Button button = new Button(each.label);
            button.getStyleClass().add("reader-tab");
            button.setOnAction(e -> onTab.accept(each));
            tabs.put(each, button);
            bar.getChildren().add(button);
        }
        contents = new ContentsList(pages, host::open);
        marksList = new MarksList(pages, host);
        ScrollPane places = scroll(bookmarkRows);
        places.setPadding(new Insets(12, 8, 12, 8));
        bodies.put(Tab.CONTENTS, contents);
        bodies.put(Tab.MARKS, marksList);
        bodies.put(Tab.BOOKMARKS, places);
        bodies.values().forEach(body -> VBox.setVgrow(body, Priority.ALWAYS));
        getChildren().add(bar);
    }

    Tab tab() {
        return tab;
    }

    void show(Tab value) {
        tab = value;
        tabs.forEach((each, button) -> button.pseudoClassStateChanged(ON, each == value));
        getChildren().setAll(getChildren().getFirst(), bodies.get(value));
        refresh(marks, bookmarks);
        if (value == Tab.CONTENTS) {
            contents.showCurrent();
        }
    }

    void refresh(List<Mark> newMarks, List<Mark> newBookmarks) {
        marks = List.copyOf(newMarks);
        bookmarks = List.copyOf(newBookmarks);
        if (tab == Tab.CONTENTS) {
            contents.fill(marks);
        } else if (tab == Tab.MARKS) {
            marksList.fill(marks);
        } else if (tab == Tab.BOOKMARKS) {
            fillBookmarks();
        }
    }

    /** The reading moved to another place. */
    void moved() {
        if (tab == Tab.CONTENTS) {
            contents.moved();
        }
    }

    private void fillBookmarks() {
        bookmarkRows.getChildren().clear();
        if (bookmarks.isEmpty()) {
            bookmarkRows.getChildren().add(meta("Nenhum marcador."));
        }
        List<Label> numbers = new ArrayList<>();
        for (Mark bookmark : bookmarks) {
            String chapter = pages.chapterOf(bookmark);
            Label name = new Label(bookmark.note() != null ? bookmark.note() : chapter.isBlank() ? "Sem capítulo" : chapter);
            name.setMinWidth(0);
            name.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(name, Priority.ALWAYS);
            Label number = number(bookmark);
            numbers.add(number);
            HBox row = new HBox(8, name, number);
            row.getStyleClass().addAll("reader-place", "reader-bookmark");
            row.setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY) {
                    host.open(bookmark);
                }
            });
            row.setOnContextMenuRequested(e -> {
                MenuItem go = new MenuItem("Ir para");
                go.getStyleClass().add("menu-main");
                go.setOnAction(a -> host.open(bookmark));
                MenuItem rename = new MenuItem("Renomear…");
                rename.setOnAction(a -> {
                    String typed = host.askName(name.getText());
                    if (typed != null) {
                        host.renameBookmark(bookmark, typed);
                    }
                });
                MenuItem remove = new MenuItem("Remover");
                remove.setOnAction(a -> host.removeBookmark(bookmark));
                new ContextMenu(go, rename, new javafx.scene.control.SeparatorMenuItem(), remove).show(row, e.getScreenX(), e.getScreenY());
                e.consume();
            });
            bookmarkRows.getChildren().add(row);
        }
        fillNumbers(pages, numbers);
    }

    static Label meta(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("reader-meta");
        label.setMinWidth(Region.USE_PREF_SIZE);
        return label;
    }

    /** The label for the page of a mark, still to be filled by {@link #fillNumbers}. */
    static Label number(Mark mark) {
        Label label = meta("");
        label.setUserData(mark);
        return label;
    }

    /**
     * Writes the pages. Finding one may set its whole chapter: one chapter at a time, to not hold the
     * window, and no further once the labels are gone from it.
     */
    static void fillNumbers(Pages pages, List<Label> numbers) {
        int at = 0;
        while (at < numbers.size() && chapter(numbers.get(at)) == chapter(numbers.getFirst())) {
            numbers.get(at).setText(pages.pageOf((Mark) numbers.get(at).getUserData()));
            at++;
        }
        if (at < numbers.size()) {
            List<Label> rest = numbers.subList(at, numbers.size());
            PauseTransition pause = new PauseTransition(Duration.millis(16));
            pause.setOnFinished(e -> {
                if (rest.getFirst().getScene() != null) {
                    fillNumbers(pages, rest);
                }
            });
            pause.play();
        }
    }

    private static int chapter(Label number) {
        return ((Mark) number.getUserData()).chapter();
    }

    /**
     * A list of plain rows in a scroll pane: lines of any height, which a virtual list would redraw
     * again and again at its end, flickering.
     */
    static ScrollPane scroll(VBox rows) {
        ScrollPane scroll = new ScrollPane(rows);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("reader-list");
        return scroll;
    }
}
