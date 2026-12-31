package io.github.luanfrombrazil.kvasir.deck;

import io.github.luanfrombrazil.kvasir.flashcard.Cloze;
import io.github.luanfrombrazil.kvasir.flashcard.FlashcardType;
import io.github.luanfrombrazil.kvasir.ui.Icons;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;

import java.util.ArrayList;
import java.util.List;

/**
 * The fields of a flashcard (2.3.3, 5.11), one variant per type, shared by the window that creates
 * (E1) and the side panel that edits (E2). Tab and Shift+Tab go from field to field, in the order
 * of the screen; changing the type keeps the text of the front and the back. No explanatory text.
 */
public final class FlashcardEditor extends VBox {

    private static final PseudoClass ON = PseudoClass.getPseudoClass("on");
    private static final KeyCombination PASTE = KeyCombination.keyCombination("Shortcut+V");

    /** Where the pictures go: beside the deck, in its track ({@link DeckPictures}). */
    public interface Pictures {

        /** Keeps a pasted picture and gives its name, or null. */
        String store(Image image);

        /** Asks for a PNG or JPG and keeps it; its name, or null. */
        String choose();

        /** The picture of a name, or null. */
        Image load(String picture);
    }

    private final Pictures pictures;
    private final Runnable changed;
    private final List<Control> order = new ArrayList<>();
    private Flashcard flashcard;
    private Flashcard.Cover cover = Flashcard.Cover.OUTLINE;
    private int pickedRegion = -1;

    /**
     * @param changed called after every change, for the deck to be saved (E2) or the preview drawn
     */
    public FlashcardEditor(Pictures pictures, Runnable changed) {
        this.pictures = pictures;
        this.changed = changed == null ? () -> {
        } : changed;
        getStyleClass().add("flashcard-editor");
        setSpacing(12);
        addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.TAB && !e.isControlDown() && !e.isAltDown() && !e.isMetaDown()) {
                if (move(e.isShiftDown() ? -1 : 1)) {
                    e.consume();
                }
            }
        });
    }

    /** Edits this flashcard: every change goes into it at once. */
    public void edit(Flashcard flashcard) {
        this.flashcard = flashcard;
        pickedRegion = -1;
        fill();
    }

    public Flashcard flashcard() {
        return flashcard;
    }

    /** For tests and for the window: the fields Tab goes through, in order. */
    public List<Control> order() {
        return List.copyOf(order);
    }

    /** Puts the caret in the first field. */
    public void focusFirst() {
        if (!order.isEmpty()) {
            order.getFirst().requestFocus();
        }
    }

    private boolean move(int step) {
        Node focused = getScene() == null ? null : getScene().getFocusOwner();
        int at = -1;
        for (int i = 0; i < order.size(); i++) {
            Node field = order.get(i);
            for (Node n = focused; n != null; n = n.getParent()) {
                if (n == field) {
                    at = i;
                    break;
                }
            }
        }
        if (at < 0 || order.isEmpty()) {
            return false;
        }
        int next = Math.floorMod(at + step, order.size());
        order.get(next).requestFocus();
        if (order.get(next) instanceof TextInputControl text) {
            text.selectAll();
        }
        return true;
    }

    private void fill() {
        order.clear();
        getChildren().clear();
        if (flashcard == null) {
            return;
        }
        getChildren().add(types());
        switch (flashcard.type()) {
            case BASIC -> {
                getChildren().addAll(field("Frente", true), field("Verso", false), inverter());
            }
            case CLOZE -> getChildren().addAll(field("Texto", true), field("Verso", false));
            case TYPE_ANSWER -> getChildren().addAll(field("Frente", true), field("Resposta", false));
            case CHOICE -> getChildren().addAll(field("Pergunta", true), choices());
            case OCCLUSION -> getChildren().addAll(field("Pergunta", true), occlusion(), field("Resposta", false));
        }
        getChildren().add(preview());
    }

    private Node types() {
        FlowPane chips = new FlowPane(6, 6);
        for (FlashcardType type : FlashcardType.values()) {
            Button chip = new Button(type.label());
            chip.getStyleClass().add("shelf-chip");
            chip.pseudoClassStateChanged(ON, type == flashcard.type());
            chip.setFocusTraversable(false);
            chip.setOnAction(e -> {
                if (type != flashcard.type()) {
                    flashcard.setType(type);
                    changed.run();
                    fill();
                    focusFirst();
                }
            });
            chips.getChildren().add(chip);
        }
        return chips;
    }

    /** A text of the flashcard: the front, or the back; with its pictures. */
    private Node field(String label, boolean front) {
        Label name = new Label(label);
        name.getStyleClass().add("flashcard-field-label");
        TextArea text = new TextArea(front ? flashcard.front() : flashcard.back());
        text.getStyleClass().add("flashcard-field");
        text.setWrapText(true);
        text.setPrefRowCount(front && flashcard.type() == FlashcardType.CLOZE ? 4 : 2);
        text.setUserData(front ? "front" : "back");
        text.textProperty().addListener((o, was, now) -> {
            if (front) {
                flashcard.setFront(now);
            } else {
                flashcard.setBack(now);
            }
            changed.run();
            refreshPreview();
        });
        if (front && flashcard.type() == FlashcardType.CLOZE) {
            // Typing { over a selection wraps it (2.3.3).
            text.addEventFilter(KeyEvent.KEY_TYPED, e -> {
                if ("{".equals(e.getCharacter()) && text.getSelection().getLength() > 0) {
                    int start = text.getSelection().getStart();
                    int end = text.getSelection().getEnd();
                    text.setText(Cloze.wrap(text.getText(), start, end));
                    text.positionCaret(end + 2);
                    e.consume();
                }
            });
        }
        List<String> images = front ? flashcard.frontImages() : flashcard.backImages();
        boolean withPictures = flashcard.type() != FlashcardType.OCCLUSION && flashcard.type() != FlashcardType.CHOICE
                || front && flashcard.type() == FlashcardType.CHOICE;
        HBox head = new HBox(6, name);
        head.setAlignment(Pos.CENTER_LEFT);
        FlowPane thumbs = new FlowPane(6, 6);
        if (withPictures) {
            Pane space = new Pane();
            HBox.setHgrow(space, Priority.ALWAYS);
            Button add = new Button();
            add.setGraphic(Icons.icon("image", 14));
            add.getStyleClass().add("deck-back");
            add.setTooltip(new Tooltip("Imagem"));
            add.setFocusTraversable(false);
            add.setOnAction(e -> {
                String path = pictures.choose();
                if (path != null) {
                    images.add(path);
                    changed.run();
                    fill();
                }
            });
            head.getChildren().addAll(space, add);
            text.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
                if (PASTE.match(e) && Clipboard.getSystemClipboard().hasImage()) {
                    String path = pictures.store(Clipboard.getSystemClipboard().getImage());
                    if (path != null) {
                        images.add(path);
                        changed.run();
                        fill();
                    }
                    e.consume();
                }
            });
            for (String path : images) {
                thumbs.getChildren().add(thumb(path, () -> {
                    images.remove(path);
                    changed.run();
                    fill();
                }));
            }
        }
        order.add(text);
        VBox box = new VBox(6, head, text);
        if (!thumbs.getChildren().isEmpty()) {
            box.getChildren().add(thumbs);
        }
        return box;
    }

    private Node thumb(String path, Runnable remove) {
        Image image = pictures.load(path);
        ImageView view = new ImageView(image);
        view.setFitHeight(56);
        view.setPreserveRatio(true);
        Button x = new Button();
        x.setGraphic(Icons.icon("close", 10));
        x.getStyleClass().add("flashcard-thumb-remove");
        x.setFocusTraversable(false);
        x.setOnAction(e -> remove.run());
        StackPane box = new StackPane(view, x);
        StackPane.setAlignment(x, Pos.TOP_RIGHT);
        box.getStyleClass().add("flashcard-thumb");
        return box;
    }

    private Node inverter() {
        CheckBox inverter = new CheckBox("Inversor");
        inverter.getStyleClass().add("flashcard-inverter");
        inverter.setSelected(flashcard.inverter());
        inverter.selectedProperty().addListener((o, was, now) -> {
            flashcard.setInverter(now);
            changed.run();
            refreshPreview();
        });
        order.add(inverter);
        return inverter;
    }

    private Node choices() {
        VBox box = new VBox(6);
        Label name = new Label("Alternativas");
        name.getStyleClass().add("flashcard-field-label");
        box.getChildren().add(name);
        ToggleGroup right = new ToggleGroup();
        List<Flashcard.Choice> choices = flashcard.choices();
        if (choices.isEmpty()) {
            choices.add(new Flashcard.Choice("", true));
            choices.add(new Flashcard.Choice("", false));
        }
        for (int i = 0; i < choices.size(); i++) {
            int index = i;
            RadioButton correct = new RadioButton();
            correct.setToggleGroup(right);
            correct.setSelected(choices.get(i).correct());
            correct.setFocusTraversable(false);
            correct.setOnAction(e -> {
                for (int j = 0; j < choices.size(); j++) {
                    choices.set(j, new Flashcard.Choice(choices.get(j).text(), j == index));
                }
                changed.run();
                refreshPreview();
            });
            TextField text = new TextField(choices.get(i).text());
            text.getStyleClass().add("flashcard-field");
            HBox.setHgrow(text, Priority.ALWAYS);
            text.textProperty().addListener((o, was, now) -> {
                choices.set(index, new Flashcard.Choice(now, choices.get(index).correct()));
                changed.run();
                refreshPreview();
            });
            Button remove = new Button();
            remove.setGraphic(Icons.icon("close", 12));
            remove.getStyleClass().add("deck-back");
            remove.setFocusTraversable(false);
            remove.setDisable(choices.size() <= 2);
            remove.setOnAction(e -> {
                boolean wasRight = choices.get(index).correct();
                choices.remove(index);
                if (wasRight && !choices.isEmpty()) {
                    choices.set(0, new Flashcard.Choice(choices.getFirst().text(), true));
                }
                changed.run();
                fill();
            });
            order.add(text);
            HBox line = new HBox(8, correct, text, remove);
            line.setAlignment(Pos.CENTER_LEFT);
            box.getChildren().add(line);
        }
        Button add = new Button("Alternativa", Icons.icon("plus", 12));
        add.getStyleClass().add("deck-back");
        add.setOnAction(e -> {
            choices.add(new Flashcard.Choice("", false));
            changed.run();
            fill();
            order.get(order.size() - 1).requestFocus();
        });
        box.getChildren().add(add);
        return box;
    }

    /** Draws the editor again, its picture keeping the keys it had. */
    private void fillKeepingArea() {
        fill();
        Node area = lookup(".flashcard-occlusion");
        if (area != null) {
            area.requestFocus();
        }
    }

    /** The picture with its regions, drawn by dragging; the covers stacked on its right. */
    private Node occlusion() {
        Pane area = new Pane();
        area.getStyleClass().add("flashcard-occlusion");
        Image image = flashcard.image() == null ? null : pictures.load(flashcard.image());
        double width = 300;
        double height = 200;
        if (image != null && image.getWidth() > 0) {
            height = width * image.getHeight() / image.getWidth();
            ImageView view = new ImageView(image);
            view.setFitWidth(width);
            view.setFitHeight(height);
            area.getChildren().add(view);
        } else {
            Button choose = new Button();
            choose.setGraphic(Icons.icon("image", 22));
            choose.getStyleClass().add("deck-back");
            choose.setLayoutX(width / 2 - 20);
            choose.setLayoutY(height / 2 - 20);
            choose.setOnAction(e -> {
                String path = pictures.choose();
                if (path != null) {
                    flashcard.setImage(path);
                    changed.run();
                    fill();
                }
            });
            area.getChildren().add(choose);
        }
        area.setPrefSize(width, height);
        area.setMinSize(width, height);
        area.setMaxSize(width, height);
        area.setFocusTraversable(true);
        // A press anywhere on it, a region included, gives it the keys: Delete and Ctrl V.
        area.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> area.requestFocus());
        area.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (PASTE.match(e) && Clipboard.getSystemClipboard().hasImage()) {
                String path = pictures.store(Clipboard.getSystemClipboard().getImage());
                if (path != null) {
                    flashcard.setImage(path);
                    changed.run();
                    fillKeepingArea();
                }
                e.consume();
            }
        });
        double w = width;
        double h = height;
        for (int i = 0; i < flashcard.regions().size(); i++) {
            Flashcard.Region region = flashcard.regions().get(i);
            int index = i;
            Rectangle shape = new Rectangle(region.x() * w, region.y() * h, region.width() * w, region.height() * h);
            shape.getStyleClass().addAll("flashcard-region", "flashcard-region-" + region.cover().key());
            if (i == pickedRegion) {
                shape.getStyleClass().add("flashcard-region-picked");
            }
            shape.setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.SECONDARY) {
                    flashcard.regions().remove(index);
                    pickedRegion = -1;
                    changed.run();
                } else {
                    pickedRegion = index;
                }
                e.consume();
                fillKeepingArea();
            });
            area.getChildren().add(shape);
        }
        if (image != null) {
            double[] start = new double[2];
            Rectangle drawing = new Rectangle();
            drawing.getStyleClass().add("flashcard-region");
            area.setOnMousePressed(e -> {
                if (e.getButton() != MouseButton.PRIMARY || e.getTarget() != area && !(e.getTarget() instanceof ImageView)) {
                    return;
                }
                start[0] = clamp(e.getX(), w);
                start[1] = clamp(e.getY(), h);
                drawing.setX(start[0]);
                drawing.setY(start[1]);
                drawing.setWidth(0);
                drawing.setHeight(0);
                area.getChildren().add(drawing);
            });
            area.setOnMouseDragged(e -> {
                if (!area.getChildren().contains(drawing)) {
                    return;
                }
                double x = clamp(e.getX(), w);
                double y = clamp(e.getY(), h);
                drawing.setX(Math.min(x, start[0]));
                drawing.setY(Math.min(y, start[1]));
                drawing.setWidth(Math.abs(x - start[0]));
                drawing.setHeight(Math.abs(y - start[1]));
            });
            area.setOnMouseReleased(e -> {
                if (!area.getChildren().remove(drawing)) {
                    return;
                }
                if (drawing.getWidth() > 4 && drawing.getHeight() > 4) {
                    flashcard.regions().add(new Flashcard.Region(drawing.getX() / w, drawing.getY() / h,
                            drawing.getWidth() / w, drawing.getHeight() / h, cover));
                    pickedRegion = flashcard.regions().size() - 1;
                    changed.run();
                    fillKeepingArea();
                }
            });
            area.setOnKeyPressed(e -> {
                if ((e.getCode() == KeyCode.DELETE || e.getCode() == KeyCode.BACK_SPACE) && pickedRegion >= 0
                        && pickedRegion < flashcard.regions().size()) {
                    flashcard.regions().remove(pickedRegion);
                    pickedRegion = -1;
                    changed.run();
                    fillKeepingArea();
                    e.consume();
                }
            });
        }
        VBox covers = new VBox(6);
        for (Flashcard.Cover option : Flashcard.Cover.values()) {
            Button button = new Button();
            button.setGraphic(coverIcon(option));
            button.getStyleClass().add("flashcard-cover");
            Flashcard.Region picked = pickedRegion >= 0 && pickedRegion < flashcard.regions().size()
                    ? flashcard.regions().get(pickedRegion) : null;
            button.pseudoClassStateChanged(ON, picked != null ? picked.cover() == option : cover == option);
            button.setTooltip(new Tooltip(option.label()));
            button.setFocusTraversable(false);
            button.setUserData(option);
            button.setOnAction(e -> {
                cover = option;
                if (picked != null) {
                    flashcard.regions().set(pickedRegion, picked.covered(option));
                    changed.run();
                }
                fill();
            });
            covers.getChildren().add(button);
        }
        HBox box = new HBox(8, area, covers);
        box.setAlignment(Pos.TOP_LEFT);
        return box;
    }

    private static double clamp(double value, double max) {
        return Math.max(0, Math.min(max, value));
    }

    /** The covers as small pictures: a dashed square, a blurred dot, //// and a grid. */
    static Node coverIcon(Flashcard.Cover cover) {
        double s = 16;
        Pane icon = new Pane();
        icon.setPrefSize(s, s);
        icon.setMinSize(s, s);
        icon.setMaxSize(s, s);
        Color ink = Palette.TEXT_2;
        switch (cover) {
            case OUTLINE -> {
                Rectangle square = new Rectangle(2, 2, s - 4, s - 4);
                square.setFill(Color.TRANSPARENT);
                square.setStroke(ink);
                square.getStrokeDashArray().addAll(3.0, 2.0);
                icon.getChildren().add(square);
            }
            case BLUR -> {
                Circle dot = new Circle(s / 2, s / 2, s / 2 - 1);
                dot.setFill(new RadialGradient(0, 0, 0.5, 0.5, 0.5, true, CycleMethod.NO_CYCLE,
                        new Stop(0, ink), new Stop(1, Color.TRANSPARENT)));
                icon.getChildren().add(dot);
            }
            case HATCH -> {
                for (int i = 0; i < 4; i++) {
                    double x = 2 + i * 4;
                    Line line = new Line(x, s - 2, x + 4, 2);
                    line.setStroke(ink);
                    icon.getChildren().add(line);
                }
            }
            case GRID -> {
                for (int i = 0; i < 4; i++) {
                    double at = 2 + i * 4;
                    Line across = new Line(2, at, s - 2, at);
                    Line down = new Line(at, 2, at, s - 2);
                    across.setStroke(ink);
                    down.setStroke(ink);
                    icon.getChildren().addAll(across, down);
                }
            }
        }
        return icon;
    }

    private final VBox preview = new VBox(8);

    private Node preview() {
        preview.getStyleClass().add("flashcard-preview");
        refreshPreview();
        return preview;
    }

    /** One card for each question the type asks, as the review shows it before Mostrar resposta. */
    private void refreshPreview() {
        preview.getChildren().clear();
        if (flashcard == null) {
            return;
        }
        List<String> questions = new ArrayList<>();
        switch (flashcard.type()) {
            case BASIC -> {
                questions.add(flashcard.front());
                if (flashcard.inverter()) {
                    questions.add(flashcard.back());
                }
            }
            case CLOZE -> {
                int count = Math.max(1, Cloze.count(flashcard.front()));
                questions.add(Cloze.plain(Cloze.question(flashcard.front(), 1)));
                if (count > 1) {
                    questions.add("+" + (count - 1));
                }
            }
            default -> questions.add(flashcard.front());
        }
        for (String question : questions) {
            Label card = new Label(question);
            card.setWrapText(true);
            card.setMaxWidth(Double.MAX_VALUE);
            card.getStyleClass().add("flashcard-preview-card");
            preview.getChildren().add(card);
        }
    }
}
