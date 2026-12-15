package io.github.luanfrombrazil.secondbrain.ui;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Control;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Tab and Shift+Tab go from field to field of a form, as in an HTML form (interface.md, Teclado nos
 * formulários): a text area does not take the Tab, and the last field goes back to the first.
 */
public final class FormTab {

    private FormTab() {
    }

    /** From now on, Tab in the form goes to the next field. */
    public static void install(Parent form) {
        form.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.TAB && !e.isControlDown() && !e.isAltDown() && !e.isMetaDown()
                    && move(form, e.isShiftDown() ? -1 : 1)) {
                e.consume();
            }
        });
    }

    /** The fields of the form, in the order they appear. */
    public static List<Control> fields(Parent form) {
        List<Control> fields = new ArrayList<>();
        collect(form, fields);
        return fields;
    }

    /** Moves the focus by one field; false when the focus is in none of them. */
    public static boolean move(Parent form, int step) {
        if (form.getScene() == null) {
            return false;
        }
        Node owner = form.getScene().getFocusOwner();
        List<Control> fields = fields(form);
        int at = -1;
        for (int i = 0; i < fields.size() && at < 0; i++) {
            if (inside(owner, fields.get(i))) {
                at = i;
            }
        }
        if (at < 0) {
            return false;
        }
        int target = Math.floorMod(at + step, fields.size());
        focus(fields.get(target));
        // Leaving a field may save it and draw the form again: the field at the same place takes the focus.
        if (!settled(form, target)) {
            javafx.application.Platform.runLater(() -> settled(form, target));
        }
        return true;
    }

    private static boolean settled(Parent form, int target) {
        if (form.getScene() == null) {
            return true;
        }
        List<Control> now = fields(form);
        if (now.isEmpty()) {
            return true;
        }
        Control field = now.get(Math.min(target, now.size() - 1));
        if (inside(form.getScene().getFocusOwner(), field)) {
            return true;
        }
        focus(field);
        return false;
    }

    private static void focus(Control field) {
        field.requestFocus();
        if (field instanceof TextInputControl text) {
            text.selectAll();
        }
    }

    private static boolean inside(Node node, Node field) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n == field) {
                return true;
            }
        }
        return false;
    }

    private static void collect(Node node, List<Control> fields) {
        if (!node.isVisible() || node.isDisabled()) {
            return;
        }
        if (node instanceof TextInputControl text) {
            if (text.isEditable() && !(text.getParent() instanceof Spinner<?>) && !inPicker(text)) {
                fields.add(text);
            }
            return;
        }
        if (node instanceof ComboBoxBase<?> || node instanceof Spinner<?> || node instanceof CheckBox
                || node instanceof ChoiceBox<?>) {
            fields.add((Control) node);
            return;
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                collect(child, fields);
            }
        }
    }

    private static boolean inPicker(Node node) {
        for (Node n = node.getParent(); n != null; n = n.getParent()) {
            if (n instanceof ComboBoxBase<?> || n instanceof Spinner<?>) {
                return true;
            }
        }
        return false;
    }
}
