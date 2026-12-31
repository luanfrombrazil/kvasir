package io.github.luanfrombrazil.kvasir.deck;

import io.github.luanfrombrazil.kvasir.flashcard.Answer;
import io.github.luanfrombrazil.kvasir.flashcard.TypedAnswer;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import java.util.List;
import java.util.Map;

/**
 * The review of a deck (R1 to R3, 5.11): the question and Mostrar resposta (Espaço); then the
 * answer under it and De novo, Difícil, Bom and Fácil with the interval of each (1 to 4); at the
 * end, the deck up to date. Below the question, Sepultar até amanhã (-), Editar and Encerrar
 * sessão (Esc).
 */
public final class StudyView extends StackPane {

    public static final double WIDTH = 680;

    /** A piece of a text; marked when it is what is asked. */
    public record Piece(String text, boolean marked) {
    }

    /** An area of the picture, in fractions of its size, and how it is covered. */
    public record Area(double x, double y, double width, double height, String cover) {

        public Area(double x, double y, double width, double height) {
            this(x, y, width, height, null);
        }
    }

    /** The picture of an occlusion: the areas and which one is asked. */
    public record Picture(String url, List<Area> areas, int asked) {
    }

    /**
     * What one question shows.
     *
     * @param title          the deck
     * @param detail         the type, and the question among those of the flashcard
     * @param progress       "5 de 23 hoje"
     * @param expected       the answer to type, or null when nothing is typed
     * @param choices        the alternatives, or empty
     * @param correct        which alternative is right
     * @param questionImages the pictures of the front, as URLs
     * @param answerImages   the pictures of the back, as URLs
     */
    public record Prompt(String title, String detail, String progress, List<Piece> question, List<Piece> answer,
                         Picture picture, String expected, Map<Answer, String> waits, List<String> choices,
                         int correct, List<String> questionImages, List<String> answerImages) {

        public Prompt(String title, String detail, String progress, List<Piece> question, List<Piece> answer,
                      Picture picture, String expected, Map<Answer, String> waits) {
            this(title, detail, progress, question, answer, picture, expected, waits, List.of(), -1, List.of(),
                    List.of());
        }
    }

    /**
     * The end of the session (R3).
     *
     * @param deck     the deck now up to date
     * @param reviewed how many answers were given
     * @param minutes  how long it took
     * @param right    the share of answers that were not De novo, 0 to 100
     * @param next     "Próxima revisão amanhã · 8 cartas", or null
     * @param nextDeck the next deck with something due, or null
     * @param nextDue  how many are due in it
     */
    public record End(String deck, int reviewed, long minutes, int right, String next, String nextDeck, int nextDue) {
    }

    /** What the session asks the app to do. */
    public interface Actions {
        void answer(Answer answer);

        void bury();

        void edit();

        void end();

        /** R3: Voltar ao baralho. */
        default void backToDeck() {
        }

        /** R3: Estudar the next deck with something due. */
        default void studyNext() {
        }
    }

    private final Label title = new Label();
    private final Label detail = new Label();
    private final Label progress = new Label();
    private final VBox box = new VBox(16);
    private final HBox bottom = new HBox(10);
    private final TextField typed = new TextField();
    private final VBox column;
    private Actions actions;
    private Prompt prompt;
    private boolean revealed;
    private int chosen = -1;

    public StudyView() {
        getStyleClass().add("study");
        setFocusTraversable(true);
        title.getStyleClass().add("study-title");
        detail.getStyleClass().add("study-detail");
        progress.getStyleClass().add("study-detail");
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox header = new HBox(10, title, detail, space, progress);
        header.setAlignment(Pos.BASELINE_LEFT);
        box.getStyleClass().add("study-box");
        box.setPadding(new Insets(24, 28, 24, 28));
        typed.getStyleClass().add("study-typed");
        typed.setOnAction(e -> reveal());
        Hyperlink bury = link("Sepultar até amanhã", "-", () -> actions.bury());
        Hyperlink edit = link("Editar", null, () -> actions.edit());
        Hyperlink end = link("Encerrar sessão", "Esc", () -> actions.end());
        HBox links = new HBox(14, bury, edit, end);
        links.setAlignment(Pos.CENTER);
        bottom.setAlignment(Pos.CENTER);
        column = new VBox(12, header, box, bottom, links);
        column.setMaxWidth(WIDTH);
        column.setPrefWidth(WIDTH);
        column.setMaxHeight(Region.USE_PREF_SIZE);
        VBox.setMargin(bottom, new Insets(4, 0, 0, 0));
        setAlignment(Pos.TOP_CENTER);
        setPadding(new Insets(96, 24, 24, 24));
        getChildren().add(column);
        addEventFilter(KeyEvent.KEY_PRESSED, this::key);
    }

    /** Whether 1 to 4 answer, and whether Espaço and Enter answer Bom (Configurações › Flashcards). */
    private boolean numberKeys = true;
    private boolean spaceGood = true;

    public void setKeys(boolean numbers, boolean space) {
        numberKeys = numbers;
        spaceGood = space;
    }

    public void setActions(Actions actions) {
        this.actions = actions;
    }

    /** Shows a question, with its answer hidden. */
    public void show(Prompt prompt) {
        this.prompt = prompt;
        this.revealed = false;
        this.chosen = -1;
        getChildren().setAll(column);
        title.setText(prompt.title());
        detail.setText(prompt.detail());
        progress.setText(prompt.progress());
        typed.clear();
        typed.setEditable(true);
        render();
        if (prompt.expected() != null) {
            typed.requestFocus();
        } else {
            requestFocus();
        }
    }

    public boolean revealed() {
        return revealed;
    }

    /** Mostrar resposta. */
    public void reveal() {
        if (prompt == null || revealed) {
            return;
        }
        revealed = true;
        typed.setEditable(false);
        render();
        requestFocus();
    }

    private void render() {
        box.getChildren().clear();
        if (!prompt.question().isEmpty()) {
            box.getChildren().add(flow(prompt.question(), "study-text"));
        }
        if (prompt.picture() != null) {
            box.getChildren().add(picture(prompt.picture(), revealed));
        }
        prompt.questionImages().forEach(url -> box.getChildren().add(image(url)));
        if (!prompt.choices().isEmpty()) {
            box.getChildren().add(choices());
        }
        if (prompt.expected() != null) {
            box.getChildren().add(typed);
        }
        boolean more = prompt.expected() != null || !prompt.answer().isEmpty() || !prompt.answerImages().isEmpty();
        if (revealed) {
            if (more) {
                Region line = new Region();
                line.getStyleClass().add("study-line");
                box.getChildren().add(line);
            }
            if (prompt.expected() != null) {
                box.getChildren().add(comparison(typed.getText(), prompt.expected()));
            }
            if (!prompt.answer().isEmpty()) {
                box.getChildren().add(flow(prompt.answer(), "study-text"));
            }
            prompt.answerImages().forEach(url -> box.getChildren().add(image(url)));
            bottom.getChildren().setAll(java.util.Arrays.stream(Answer.values()).map(this::answerButton).toList());
        } else {
            Button show = new Button("Mostrar resposta");
            show.getStyleClass().add("study-show");
            Label key = new Label("Espaço");
            key.getStyleClass().add("study-key");
            show.setGraphic(key);
            show.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
            show.setGraphicTextGap(10);
            show.setOnAction(e -> reveal());
            show.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(show, Priority.ALWAYS);
            bottom.getChildren().setAll(show);
        }
    }

    private Node answerButton(Answer answer) {
        Label wait = new Label(prompt.waits().getOrDefault(answer, ""));
        wait.getStyleClass().add("study-wait");
        Label name = new Label(answer.label());
        name.getStyleClass().addAll("study-answer-name", "study-" + answer.name().toLowerCase(java.util.Locale.ROOT));
        Label key = new Label(numberKeys ? String.valueOf(answer.grade()) : "");
        key.getStyleClass().add("study-wait");
        VBox inside = new VBox(1, wait, name, key);
        inside.setAlignment(Pos.CENTER);
        Button button = new Button(null, inside);
        button.getStyleClass().add("study-answer");
        button.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(button, Priority.ALWAYS);
        button.setOnAction(e -> actions.answer(answer));
        return button;
    }

    private static TextFlow flow(List<Piece> pieces, String style) {
        TextFlow flow = new TextFlow();
        for (Piece piece : pieces) {
            Text text = new Text(piece.text());
            text.getStyleClass().addAll(style, piece.marked() ? "study-marked" : "study-plain");
            flow.getChildren().add(text);
        }
        return flow;
    }

    private static TextFlow comparison(String typed, String expected) {
        TextFlow flow = new TextFlow();
        if (TypedAnswer.right(typed, expected)) {
            Text right = new Text(expected.strip());
            right.getStyleClass().addAll("study-text", "study-same");
            flow.getChildren().add(right);
            return flow;
        }
        if (typed != null && !typed.isBlank()) {
            for (TypedAnswer.Piece piece : TypedAnswer.compare(typed, expected)) {
                Text text = new Text(piece.text());
                text.getStyleClass().addAll("study-text", switch (piece.kind()) {
                    case SAME -> "study-same";
                    case MISSING -> "study-missing";
                    case EXTRA -> "study-extra";
                });
                flow.getChildren().add(text);
            }
            flow.getChildren().add(new Text("\n"));
        }
        Text text = new Text(expected.strip());
        text.getStyleClass().addAll("study-text", "study-plain");
        flow.getChildren().add(text);
        return flow;
    }

    private static Node picture(Picture picture, boolean revealed) {
        Image image = new Image(picture.url(), WIDTH - 56, 360, true, true);
        ImageView view = new ImageView(image);
        Pane areas = new Pane();
        double w = image.getWidth();
        double h = image.getHeight();
        for (int i = 0; i < picture.areas().size(); i++) {
            Area area = picture.areas().get(i);
            boolean asked = i == picture.asked();
            if (asked && revealed) {
                Region frame = new Region();
                frame.getStyleClass().add("study-area-shown");
                place(frame, area, w, h);
                areas.getChildren().add(frame);
                continue;
            }
            Region cover = new Region();
            cover.getStyleClass().add(asked ? "study-area-asked" : "study-area");
            if (area.cover() != null) {
                cover.getStyleClass().add("study-area-" + area.cover());
            }
            place(cover, area, w, h);
            areas.getChildren().add(cover);
        }
        StackPane stack = new StackPane(view, areas);
        stack.setMaxSize(w, h);
        stack.setAlignment(Pos.TOP_LEFT);
        return stack;
    }

    private static void place(Region region, Area area, double w, double h) {
        region.relocate(area.x() * w, area.y() * h);
        region.resize(area.width() * w, area.height() * h);
        region.setPrefSize(area.width() * w, area.height() * h);
        region.setManaged(false);
    }

    private Hyperlink link(String text, String key, Runnable action) {
        Hyperlink link = new Hyperlink(key == null ? text : text + "  ( " + key + " )");
        link.getStyleClass().add("study-link");
        link.setFocusTraversable(false);
        link.setOnAction(e -> {
            if (actions != null) {
                action.run();
            }
        });
        return link;
    }

    private void key(KeyEvent e) {
        if (actions == null || prompt == null) {
            return;
        }
        boolean typing = typed.isFocused() && typed.isEditable();
        if (e.getCode() == KeyCode.ESCAPE) {
            actions.end();
            e.consume();
        } else if (typing) {
            return;
        } else if (!revealed && !prompt.choices().isEmpty() && choiceKey(e.getCode()) >= 0
                && choiceKey(e.getCode()) < prompt.choices().size()) {
            choose(choiceKey(e.getCode()));
            e.consume();
        } else if (!revealed && (e.getCode() == KeyCode.SPACE || e.getCode() == KeyCode.ENTER)) {
            reveal();
            e.consume();
        } else if (e.getCode() == KeyCode.MINUS || e.getCode() == KeyCode.SUBTRACT) {
            actions.bury();
            e.consume();
        } else if (revealed) {
            Answer answer = switch (e.getCode()) {
                case DIGIT1, NUMPAD1 -> numberKeys ? Answer.AGAIN : null;
                case DIGIT2, NUMPAD2 -> numberKeys ? Answer.HARD : null;
                case DIGIT3, NUMPAD3 -> numberKeys ? Answer.GOOD : null;
                case SPACE, ENTER -> spaceGood ? Answer.GOOD : null;
                case DIGIT4, NUMPAD4 -> numberKeys ? Answer.EASY : null;
                default -> null;
            };
            if (answer != null) {
                actions.answer(answer);
                e.consume();
            }
        }
    }

    private static int choiceKey(KeyCode code) {
        return switch (code) {
            case DIGIT1, NUMPAD1 -> 0;
            case DIGIT2, NUMPAD2 -> 1;
            case DIGIT3, NUMPAD3 -> 2;
            case DIGIT4, NUMPAD4 -> 3;
            case DIGIT5, NUMPAD5 -> 4;
            case DIGIT6, NUMPAD6 -> 5;
            default -> -1;
        };
    }

    /** Alternativas: a click (or its number) picks one and shows the answer. */
    public void choose(int index) {
        if (prompt == null || revealed) {
            return;
        }
        chosen = index;
        reveal();
    }

    private Node choices() {
        VBox list = new VBox(8);
        for (int i = 0; i < prompt.choices().size(); i++) {
            int index = i;
            Button choice = new Button((i + 1) + "   " + prompt.choices().get(i));
            choice.getStyleClass().add("study-choice");
            choice.setMaxWidth(Double.MAX_VALUE);
            choice.setAlignment(Pos.CENTER_LEFT);
            choice.setFocusTraversable(false);
            if (revealed) {
                if (i == prompt.correct()) {
                    choice.getStyleClass().add("study-choice-right");
                } else if (i == chosen) {
                    choice.getStyleClass().add("study-choice-wrong");
                }
            }
            choice.setOnAction(e -> choose(index));
            list.getChildren().add(choice);
        }
        return list;
    }

    private static Node image(String url) {
        ImageView view = new ImageView(new Image(url, WIDTH - 56, 280, true, true));
        return view;
    }

    /** R3: the deck up to date, what the session did, and where to go next. */
    public void showEnd(End end) {
        prompt = null;
        javafx.scene.shape.Circle ring = new javafx.scene.shape.Circle(28);
        ring.getStyleClass().add("study-end-ring");
        Node check = io.github.luanfrombrazil.kvasir.ui.Icons.icon("check", 26, Palette.DONE);
        StackPane badge = new StackPane(ring, check);
        Label title = new Label(end.deck() + " em dia");
        title.getStyleClass().add("study-end-title");
        HBox stats = new HBox(36, stat(String.valueOf(end.reviewed()), "revisadas"),
                stat(end.minutes() + " min", "tempo"), stat(end.right() + "%", "acertos"));
        stats.setAlignment(Pos.CENTER);
        VBox content = new VBox(18, badge, title, stats);
        content.setAlignment(Pos.TOP_CENTER);
        if (end.next() != null) {
            Label next = new Label(end.next());
            next.getStyleClass().add("study-detail");
            content.getChildren().add(next);
        }
        Button back = new Button("Voltar ao baralho");
        back.getStyleClass().add("deck-new");
        back.setOnAction(e -> actions.backToDeck());
        HBox buttons = new HBox(10, back);
        buttons.setAlignment(Pos.CENTER);
        if (end.nextDeck() != null) {
            Button more = new Button("Estudar " + end.nextDeck() + " · " + end.nextDue());
            more.getStyleClass().add("primary-button");
            more.setOnAction(e -> actions.studyNext());
            buttons.getChildren().add(more);
        }
        content.getChildren().add(buttons);
        VBox.setMargin(buttons, new Insets(8, 0, 0, 0));
        content.setMaxWidth(WIDTH);
        content.setMaxHeight(Region.USE_PREF_SIZE);
        content.getStyleClass().add("study-end");
        getChildren().setAll(content);
    }

    private static Node stat(String value, String label) {
        Label number = new Label(value);
        number.getStyleClass().add("study-end-number");
        Label name = new Label(label);
        name.getStyleClass().add("study-detail");
        VBox box = new VBox(2, number, name);
        box.setAlignment(Pos.CENTER);
        return box;
    }
}
