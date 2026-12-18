package io.github.luanfrombrazil.kvasir.note;

import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.stage.Popup;
import org.fxmisc.richtext.CodeArea;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The list of completions beside the cursor of the .tex: it opens as a command, an environment, a
 * citation or a label is typed and follows what is typed. Up and Down choose, Enter or Tab write, Esc
 * closes. The fields of what was written are reached with Tab.
 */
final class TexCompleter {

    private final CodeArea code;
    private final Supplier<String> preamble;
    private final Supplier<List<TexCompletion.Entry>> citations;
    private final Popup popup = new Popup();
    private final ListView<TexCompletion.Entry> list = new ListView<>();
    private final List<Integer> fields = new ArrayList<>();
    private TexCompletion.Query query;
    private List<TexCompletion.Entry> own;
    private Map<String, Integer> uses;
    private boolean refreshing;

    TexCompleter(CodeArea code, Supplier<String> preamble, Supplier<List<TexCompletion.Entry>> citations) {
        this.code = code;
        this.preamble = preamble;
        this.citations = citations;
        list.getStyleClass().add("completion-list");
        list.setFocusTraversable(false);
        list.setPrefWidth(340);
        list.setFixedCellSize(26);
        list.setCellFactory(v -> new ListCell<>() {
            @Override
            protected void updateItem(TexCompletion.Entry entry, boolean empty) {
                super.updateItem(entry, empty);
                if (empty || entry == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                Label name = new Label(entry.name().replace("\n", " "));
                name.getStyleClass().add("completion-name");
                Label detail = new Label(entry.detail());
                detail.getStyleClass().add("completion-detail");
                Pane space = new Pane();
                HBox.setHgrow(space, Priority.ALWAYS);
                HBox row = new HBox(8, name, space, detail);
                setGraphic(row);
                setText(null);
            }
        });
        list.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                accept();
            }
        });
        popup.getContent().setAll(list);
        popup.setAutoHide(true);
        code.addEventFilter(KeyEvent.KEY_PRESSED, this::keys);
        code.addEventHandler(KeyEvent.KEY_TYPED, e -> Platform.runLater(() -> refresh(true)));
        code.caretPositionProperty().addListener((o, was, now) -> {
            if (popup.isShowing() && !refreshing) {
                Platform.runLater(() -> refresh(false));
            }
        });
        code.plainTextChanges().subscribe(change -> {
            int delta = change.getNetLength();
            int position = change.getPosition();
            for (int i = 0; i < fields.size(); i++) {
                int at = fields.get(i);
                if (at > position) {
                    fields.set(i, Math.max(position, at + delta));
                } else if (at == position) {
                    fields.set(i, at + change.getInserted().length());
                }
            }
        });
        code.focusedProperty().addListener((o, was, now) -> {
            if (!now) {
                popup.hide();
            }
        });
    }

    /** The places Tab goes to next, after something written elsewhere. */
    void setFields(List<Integer> places) {
        fields.clear();
        fields.addAll(places);
    }

    boolean showing() {
        return popup.isShowing();
    }

    List<TexCompletion.Entry> entries() {
        return list.getItems();
    }

    /** Takes the keys while the list is open, and Tab while fields of what was written wait. */
    private void keys(KeyEvent e) {
        if (popup.isShowing()) {
            switch (e.getCode()) {
                case DOWN -> move(1);
                case UP -> move(-1);
                case PAGE_DOWN -> move(8);
                case PAGE_UP -> move(-8);
                case ENTER, TAB -> accept();
                case ESCAPE -> popup.hide();
                default -> {
                    return;
                }
            }
            e.consume();
            return;
        }
        if (e.getCode() == KeyCode.ESCAPE) {
            fields.clear();
        } else if (e.getCode() == KeyCode.TAB && !e.isShiftDown() && !e.isShortcutDown()
                && code.getSelection().getLength() == 0 && nextField()) {
            e.consume();
        }
    }

    private void move(int by) {
        int size = list.getItems().size();
        if (size == 0) {
            return;
        }
        int at = Math.floorMod(list.getSelectionModel().getSelectedIndex() + by, size);
        list.getSelectionModel().select(at);
        list.scrollTo(Math.max(0, at - 3));
    }

    /** Goes to the next field after the cursor; false when there is none. */
    private boolean nextField() {
        int caret = code.getCaretPosition();
        while (!fields.isEmpty()) {
            int at = fields.removeFirst();
            if (at >= caret && at <= code.getLength()) {
                code.moveTo(at);
                code.requestFollowCaret();
                return true;
            }
        }
        return false;
    }

    /** Opens, follows or closes the list for what is typed at the cursor. */
    void refresh(boolean mayOpen) {
        if (!code.isFocused() && !mayOpen || code.getSelection().getLength() > 0) {
            popup.hide();
            return;
        }
        String text = code.getText();
        TexCompletion.Query now = TexCompletion.query(text, code.getCaretPosition());
        if (now == null || !popup.isShowing() && !mayOpen) {
            popup.hide();
            return;
        }
        if (!popup.isShowing() || query == null || query.kind() != now.kind()) {
            own = switch (now.kind()) {
                case COMMAND, ENVIRONMENT -> TexCompletion.own(preamble.get(), text);
                case CITATION -> citations.get();
                case LABEL -> TexCompletion.labels(text);
            };
            uses = TexCompletion.uses(text);
        }
        query = now;
        List<TexCompletion.Entry> found = TexCompletion.suggest(now, own, uses);
        if (found.isEmpty()) {
            popup.hide();
            return;
        }
        list.getItems().setAll(found);
        list.getSelectionModel().select(0);
        list.scrollTo(0);
        list.setPrefHeight(Math.min(found.size(), 8) * list.getFixedCellSize() + 2);
        if (!popup.isShowing()) {
            Bounds caret = code.getCaretBounds().orElse(null);
            if (caret == null || code.getScene() == null) {
                return;
            }
            list.getStylesheets().setAll(code.getScene().getStylesheets());
            popup.show(code, caret.getMinX(), caret.getMaxY() + 2);
        }
    }

    /** Writes the chosen entry in place of what was typed. */
    void accept() {
        TexCompletion.Entry entry = list.getSelectionModel().getSelectedItem();
        popup.hide();
        if (entry == null || query == null) {
            return;
        }
        TexCompletion.Insertion insertion = TexCompletion.insert(code.getText(), code.getCaretPosition(), query, entry);
        refreshing = true;
        code.getUndoManager().preventMerge();
        code.replaceText(insertion.start(), insertion.end(), insertion.text());
        code.getUndoManager().preventMerge();
        fields.clear();
        fields.addAll(insertion.fields());
        code.moveTo(insertion.caret());
        code.requestFollowCaret();
        refreshing = false;
        query = null;
        // After \begin{ or \cite{ the list may go on.
        Platform.runLater(() -> refresh(true));
    }
}
