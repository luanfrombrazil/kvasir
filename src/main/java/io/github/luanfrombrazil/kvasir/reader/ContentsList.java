package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.reader.Pages.Mark;
import io.github.luanfrombrazil.kvasir.reader.Pages.Place;
import io.github.luanfrombrazil.kvasir.ui.Icons;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The table of contents as a tree: the chapter being read is open and marked, and each entry shows
 * the colors of the marks in it.
 */
final class ContentsList extends StackPane {

    private static final PseudoClass ON = PseudoClass.getPseudoClass("on");

    private final Pages pages;
    private final Consumer<Mark> open;
    private final List<Place> places;
    private final VBox rows = new VBox(2);
    private final ScrollPane scroll = ReaderDrawer.scroll(rows);
    private final Set<Integer> opened = new HashSet<>();
    private List<Mark> marks = List.of();
    private int current = -1;
    /** The entry clicked: many may start on one page, and that one stays marked while it is shown. */
    private int chosen = -1;

    ContentsList(Pages pages, Consumer<Mark> open) {
        this.pages = pages;
        this.open = open;
        places = pages.contents();
        scroll.setPadding(new Insets(12, 8, 12, 8));
        getChildren().setAll(scroll);
    }

    void moved() {
        if (find() != current) {
            fill(marks);
        }
    }

    private int find() {
        if (chosen >= 0 && pages.shows(places.get(chosen).at())) {
            return chosen;
        }
        Mark here = pages.here();
        int found = -1;
        for (int i = 0; i < places.size(); i++) {
            if (!isBefore(here, places.get(i).at())) {
                found = i;
            }
        }
        return found;
    }

    private static boolean isBefore(Mark a, Mark b) {
        return a.chapter() != b.chapter() ? a.chapter() < b.chapter() : a.block() < b.block();
    }

    void fill(List<Mark> value) {
        marks = value;
        int now = find();
        if (now != current) {
            current = now;
            for (int parent = parent(now); parent >= 0; parent = parent(parent)) {
                opened.add(parent);
            }
            if (isParent(now)) {
                opened.add(now);
            }
        }
        rows.getChildren().clear();
        if (places.isEmpty()) {
            rows.getChildren().add(ReaderDrawer.meta("Sem sumário."));
        }
        int hiddenUnder = Integer.MAX_VALUE;
        for (int i = 0; i < places.size(); i++) {
            int depth = places.get(i).depth();
            if (depth > hiddenUnder) {
                continue;
            }
            hiddenUnder = isParent(i) && !opened.contains(i) ? depth : Integer.MAX_VALUE;
            rows.getChildren().add(row(i));
        }
    }

    private boolean isParent(int index) {
        return index >= 0 && index + 1 < places.size() && places.get(index + 1).depth() > places.get(index).depth();
    }

    private int parent(int index) {
        for (int i = index - 1; i >= 0; i--) {
            if (places.get(i).depth() < places.get(index).depth()) {
                return i;
            }
        }
        return -1;
    }

    private HBox row(int index) {
        Place place = places.get(index);
        boolean parent = isParent(index);
        StackPane arrow = new StackPane();
        arrow.setMinWidth(16);
        arrow.setPrefWidth(16);
        HBox.setMargin(arrow, new Insets(0, 0, 0, 10.0 * place.depth()));
        if (parent) {
            arrow.getChildren().add(Icons.icon(opened.contains(index) ? "chevron-down" : "chevron-right", 12));
            arrow.getStyleClass().add("reader-contents-arrow");
            arrow.setPickOnBounds(true);
            arrow.setOnMouseClicked(e -> {
                if (!opened.remove(index)) {
                    opened.add(index);
                }
                fill(marks);
                e.consume();
            });
        }
        Label name = new Label(place.title());
        name.getStyleClass().add(place.depth() == 0 ? "reader-contents-title" : "reader-contents-section");
        name.setMinWidth(0);
        name.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(name, Priority.ALWAYS);
        HBox colors = new HBox(4);
        colors.setAlignment(Pos.CENTER);
        int next = index + 1;
        while (parent && !opened.contains(index) && next < places.size() && places.get(next).depth() > place.depth()) {
            next++;
        }
        Mark end = next < places.size() ? places.get(next).at() : null;
        marks.stream().filter(m -> !isBefore(m, place.at()) && (end == null || isBefore(m, end))).map(Mark::color).distinct()
                .forEach(color -> colors.getChildren().add(new Circle(3, Color.web(color))));
        HBox row = new HBox(6, arrow, name, colors, ReaderDrawer.meta(place.detail()));
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().addAll("reader-place", "reader-contents-row");
        row.pseudoClassStateChanged(ON, index == current);
        row.setOnMouseClicked(e -> {
            chosen = index;
            open.accept(place.at());
        });
        return row;
    }

    /** Brings the entry being read to the middle of the list. */
    void showCurrent() {
        Platform.runLater(() -> {
            scroll.applyCss();
            scroll.layout();
            rows.getChildren().stream().filter(r -> r.getPseudoClassStates().contains(ON)).findFirst().ifPresent(row -> {
                double view = scroll.getViewportBounds().getHeight();
                double all = rows.getHeight();
                if (all > view) {
                    double top = row.getBoundsInParent().getCenterY() - view / 2;
                    scroll.setVvalue(Math.max(0, Math.min(1, top / (all - view))));
                }
            });
        });
    }
}
