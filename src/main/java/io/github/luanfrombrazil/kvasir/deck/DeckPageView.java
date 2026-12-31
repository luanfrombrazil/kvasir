package io.github.luanfrombrazil.kvasir.deck;

import io.github.luanfrombrazil.kvasir.calendar.CalendarSettings;
import io.github.luanfrombrazil.kvasir.flashcard.Cloze;
import io.github.luanfrombrazil.kvasir.flashcard.FlashcardType;
import io.github.luanfrombrazil.kvasir.flashcard.Phase;
import io.github.luanfrombrazil.kvasir.flashcard.Phases;
import io.github.luanfrombrazil.kvasir.flashcard.ReviewItem;
import io.github.luanfrombrazil.kvasir.flashcard.Study;
import io.github.luanfrombrazil.kvasir.ui.Icons;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The page of a deck (D1, 5.11): its flashcards, Estudar, and the Agenda and the Histórico of the
 * flashcard picked. The Agenda and the Histórico are of the flashcard as one thing, with no choice
 * of its questions. No Ligado a and no chart of the week.
 */
public final class DeckPageView extends BorderPane {

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final PseudoClass ON = PseudoClass.getPseudoClass("on");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    /** What the clicks ask of the app. */
    public interface Actions {

        default void back() {
        }

        default void study() {
        }

        /** Adicionar: the window to create flashcards (E1). */
        default void add() {
        }

        /** The side panel to edit a flashcard (E2). */
        default void edit(String flashcardId) {
        }

        /** The right click: on the chosen flashcards, or on the empty space when there are none. */
        default void menu(List<String> flashcardIds, double screenX, double screenY) {
        }

        /** The check or the X of a flashcard the AI proposed (M-21). */
        default void proposalAnswered(Proposed proposed, boolean accept) {
        }
    }

    /**
     * A flashcard the AI proposed for this deck, drawn as a teal line with a check and an X (M-21).
     *
     * @param index its place among those of its proposal
     */
    public record Proposed(String changeId, int index, String type, String front) {
    }

    private List<Proposed> proposed = List.of();

    /** The flashcards the AI proposed for the deck shown; they come after its own. */
    public void setProposed(List<Proposed> flashcards) {
        proposed = List.copyOf(flashcards);
        fill();
    }

    /** For tests: the proposed lines drawn. */
    public List<Proposed> proposed() {
        return proposed;
    }

    private final Label name = new Label();
    private final HBox counts = new HBox(10);
    private final Button study = new Button();
    private final VBox list = new VBox();
    private final VBox side = new VBox(12);
    private Actions actions = new Actions() {
    };
    private Deck deck;
    private Instant now = Instant.now();
    private ZoneId zone = CalendarSettings.appZone();
    private String selected;
    private final java.util.LinkedHashSet<String> chosen = new java.util.LinkedHashSet<>();
    private boolean history;
    private Node editor;

    public DeckPageView() {
        getStyleClass().addAll("shelf", "deck-page");
        Button back = new Button();
        back.setGraphic(Icons.icon("chevron-left", 18));
        back.getStyleClass().add("deck-back");
        back.setOnAction(e -> actions.back());
        name.getStyleClass().add("shelf-title");
        Button add = new Button("Adicionar", Icons.icon("plus", 14));
        add.getStyleClass().add("deck-new");
        add.setOnAction(e -> actions.add());
        study.getStyleClass().add("primary-button");
        study.setOnAction(e -> actions.study());
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox header = new HBox(12, back, name, counts, space, add, study);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(24, 32, 20, 24));
        counts.setAlignment(Pos.CENTER_LEFT);
        HBox.setMargin(counts, new Insets(4, 0, 0, 8));
        setTop(header);

        list.getStyleClass().add("deck-content");
        list.setPadding(new Insets(0, 32, 32, 32));
        ScrollPane scroll = new ScrollPane(list);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("shelf-scroll");
        scroll.setOnContextMenuRequested(e -> {
            chosen.clear();
            fill();
            actions.menu(List.of(), e.getScreenX(), e.getScreenY());
            e.consume();
        });
        setCenter(scroll);

        side.getStyleClass().add("deck-side");
        side.setPadding(new Insets(20));
        side.setPrefWidth(340);
        side.setMinWidth(340);
    }

    public void setActions(Actions actions) {
        this.actions = actions == null ? new Actions() {
        } : actions;
    }

    /** Shows the deck, with the counts of today already made. */
    public void show(Deck deck, Study.Today today, Instant now, ZoneId zone) {
        if (this.deck != deck) {
            // Another deck: nothing of the one before stays, neither its fields, its picks nor its proposals.
            chosen.clear();
            selected = null;
            editor = null;
            history = false;
            proposed = List.of();
        }
        this.deck = deck;
        this.now = now;
        this.zone = zone;
        if (selected != null && deck.flashcard(selected) == null) {
            selected = null;
        }
        chosen.removeIf(id -> deck.flashcard(id) == null);
        name.setText(deck.name());
        counts.getChildren().setAll(count(today.fresh(), "deck-new-count"), count(today.learning(), "deck-learning-count"),
                count(today.review(), "deck-review-count"));
        study.setText("Estudar  " + today.total());
        study.setDisable(today.total() == 0);
        fill();
    }

    public Deck deck() {
        return deck;
    }

    public String selected() {
        return selected;
    }

    /** The flashcards picked, by click, Ctrl+click or Selecionar tudo, in the order of the deck. */
    public List<String> chosen() {
        if (deck == null) {
            return List.of();
        }
        return deck.flashcards().stream().map(Flashcard::id).filter(chosen::contains).toList();
    }

    /** Selecionar tudo: every flashcard of the deck. */
    public void selectAll() {
        chosen.clear();
        if (deck != null) {
            deck.flashcards().forEach(f -> chosen.add(f.id()));
        }
        fill();
    }

    /** Picks a flashcard: its Agenda (or Histórico) on the side. */
    public void select(String flashcardId) {
        selected = flashcardId;
        chosen.clear();
        if (flashcardId != null) {
            chosen.add(flashcardId);
        }
        editor = null;
        fill();
    }

    /** The editor of a flashcard (E2) takes the side; null gives the Agenda back. */
    public void showEditor(Node editor) {
        this.editor = editor;
        fill();
    }

    public void setHistory(boolean history) {
        this.history = history;
        fill();
    }

    private void fill() {
        list.getChildren().clear();
        if (deck == null) {
            return;
        }
        for (Flashcard flashcard : deck.flashcards()) {
            list.getChildren().add(row(flashcard));
        }
        for (Proposed flashcard : proposed) {
            list.getChildren().add(row(flashcard));
        }
        if (editor != null) {
            side.getChildren().setAll(editor);
            VBox.setVgrow(editor, Priority.ALWAYS);
            setRight(side);
        } else if (selected != null) {
            fillSide(deck.flashcard(selected));
            setRight(side);
        } else {
            side.getChildren().clear();
            setRight(null);
        }
    }

    private Node row(Proposed flashcard) {
        Label type = new Label(flashcard.type());
        type.getStyleClass().add("deck-type-chip");
        type.setMinWidth(Region.USE_PREF_SIZE);
        Label front = new Label(flashcard.front().strip().replaceAll("\\s+", " "));
        front.getStyleClass().add("deck-name");
        front.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(front, Priority.ALWAYS);
        Button accept = new Button("✓");
        accept.getStyleClass().add("proposal-accept");
        accept.setOnAction(e -> actions.proposalAnswered(flashcard, true));
        Button refuse = new Button("✕");
        refuse.getStyleClass().add("proposal-refuse");
        refuse.setOnAction(e -> actions.proposalAnswered(flashcard, false));
        HBox line = new HBox(12, type, front, accept, refuse);
        line.setAlignment(Pos.CENTER_LEFT);
        line.setPadding(new Insets(10, 12, 10, 16));
        line.getStyleClass().addAll("deck-row", "deck-row-proposed");
        return line;
    }

    private Node row(Flashcard flashcard) {
        Label type = new Label(flashcard.type().label());
        type.getStyleClass().add("deck-type-chip");
        type.setMinWidth(Region.USE_PREF_SIZE);
        Label front = new Label(preview(flashcard));
        front.getStyleClass().add("deck-name");
        front.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(front, Priority.ALWAYS);
        Label when = new Label(next(flashcard));
        when.getStyleClass().add("deck-when");
        when.setMinWidth(Region.USE_PREF_SIZE);
        HBox line = new HBox(12, type, front, when);
        line.setAlignment(Pos.CENTER_LEFT);
        line.setPadding(new Insets(10, 12, 10, 16));
        line.getStyleClass().add("deck-row");
        line.pseudoClassStateChanged(SELECTED, chosen.contains(flashcard.id()));
        if (flashcard.suspended()) {
            line.getStyleClass().add("deck-suspended");
        }
        if (flashcard.leech()) {
            line.getStyleClass().add("deck-leech");
        }
        line.setOnContextMenuRequested(e -> {
            if (!chosen.contains(flashcard.id())) {
                select(flashcard.id());
            }
            actions.menu(chosen(), e.getScreenX(), e.getScreenY());
            e.consume();
        });
        line.setOnMouseClicked(e -> {
            if (e.getButton() != MouseButton.PRIMARY) {
                return;
            }
            if (e.getClickCount() == 2) {
                actions.edit(flashcard.id());
            } else if (e.isShortcutDown()) {
                if (!chosen.remove(flashcard.id())) {
                    chosen.add(flashcard.id());
                }
                fill();
            } else {
                select(flashcard.id());
            }
            e.consume();
        });
        line.setUserData(flashcard.id());
        return line;
    }

    /** The first line of what it asks, as it reads. */
    static String preview(Flashcard flashcard) {
        String text = flashcard.type() == FlashcardType.CLOZE ? Cloze.unmarked(flashcard.front()) : flashcard.front();
        text = text.strip();
        int end = text.indexOf('\n');
        return end < 0 ? text : text.substring(0, end);
    }

    /** When it is asked next: the earliest of its questions. */
    private String next(Flashcard flashcard) {
        if (flashcard.suspended()) {
            return flashcard.leech() ? "Sanguessuga · suspenso" : "Suspenso";
        }
        if (flashcard.leech()) {
            String rest = nextOf(flashcard);
            return rest.isEmpty() ? "Sanguessuga" : "Sanguessuga · " + rest;
        }
        return nextOf(flashcard);
    }

    private String nextOf(Flashcard flashcard) {
        ReviewItem first = flashcard.first(now);
        if (first == null) {
            return "";
        }
        if (first.phase() == Phase.NEW || first.due() == null) {
            return "Novo";
        }
        LocalDate day = first.due().atZone(zone).toLocalDate();
        LocalDate today = now.atZone(zone).toLocalDate();
        if (!first.due().isAfter(now) || day.equals(today)) {
            return "hoje";
        }
        if (day.equals(today.plusDays(1))) {
            return "amanhã";
        }
        return "em " + java.time.temporal.ChronoUnit.DAYS.between(today, day) + " dias";
    }

    private void fillSide(Flashcard flashcard) {
        side.getChildren().clear();
        Button agenda = tab("Agenda", !history, () -> setHistory(false));
        Button past = tab("Histórico", history, () -> setHistory(true));
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        Button edit = new Button();
        edit.setGraphic(Icons.icon("pencil", 16));
        edit.getStyleClass().add("deck-back");
        edit.setOnAction(e -> actions.edit(flashcard.id()));
        HBox tabs = new HBox(4, agenda, past, space, edit);
        tabs.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label(preview(flashcard));
        title.getStyleClass().add("deck-side-title");
        title.setWrapText(true);
        side.getChildren().addAll(tabs, title);
        if (history) {
            List<Flashcard.Review> reviews = new ArrayList<>(flashcard.history());
            reviews.sort(Comparator.comparing(Flashcard.Review::at).reversed());
            for (Flashcard.Review review : reviews) {
                Label when = new Label(DAY.format(review.at().atZone(zone)));
                when.getStyleClass().add("deck-when");
                Label answer = new Label(review.answer().label());
                answer.getStyleClass().addAll("deck-answer", "deck-answer-" + review.answer().name().toLowerCase());
                Pane gap = new Pane();
                HBox.setHgrow(gap, Priority.ALWAYS);
                HBox line = new HBox(10, when, gap, answer);
                line.getStyleClass().add("deck-side-line");
                side.getChildren().add(line);
            }
        } else {
            ReviewItem first = flashcard.first(now);
            if (first != null) {
                LocalDate today = now.atZone(zone).toLocalDate();
                Label phase = new Label(Phases.describe(first, now, today));
                phase.getStyleClass().add("deck-when");
                Region dot = new Region();
                dot.getStyleClass().add("deck-phase-dot");
                dot.setStyle("-fx-background-color: " + phaseColor(first.phase()) + ";");
                HBox line = new HBox(8, dot, phase);
                line.setAlignment(Pos.CENTER_LEFT);
                side.getChildren().add(line);
                if (first.due() != null && first.phase() != Phase.NEW) {
                    Label due = new Label(DAY.format(first.due().atZone(zone)));
                    due.getStyleClass().add("deck-side-big");
                    side.getChildren().add(due);
                }
                int reviews = flashcard.reviewItems().stream().mapToInt(ReviewItem::reviews).sum();
                int lapses = flashcard.reviewItems().stream().mapToInt(ReviewItem::lapses).sum();
                side.getChildren().add(fact("Revisões", String.valueOf(reviews)));
                side.getChildren().add(fact("Lapsos", String.valueOf(lapses)));
            }
        }
    }

    private Node fact(String label, String value) {
        Label name = new Label(label);
        name.getStyleClass().add("deck-when");
        Label number = new Label(value);
        number.getStyleClass().add("deck-count");
        Pane gap = new Pane();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox line = new HBox(name, gap, number);
        line.getStyleClass().add("deck-side-line");
        return line;
    }

    private Button tab(String text, boolean on, Runnable action) {
        Button tab = new Button(text);
        tab.getStyleClass().add("shelf-chip");
        tab.pseudoClassStateChanged(ON, on);
        tab.setOnAction(e -> action.run());
        return tab;
    }

    private static Node count(int n, String style) {
        Label label = new Label(String.valueOf(n));
        label.getStyleClass().addAll("deck-count", n == 0 ? "deck-zero-count" : style);
        return label;
    }

    /** Novo blue, Aprendendo amber, Revisão green, Reaprendendo red: the colors of the states. */
    private static String phaseColor(Phase phase) {
        return Palette.hex(switch (phase) {
            case NEW -> Palette.ACCENT;
            case LEARNING -> Palette.AVAILABLE;
            case REVIEW -> Palette.DONE;
            case RELEARNING -> Palette.BLOCKED;
        });
    }
}
