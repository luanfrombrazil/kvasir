package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.property.PropertyKind;
import javafx.scene.Node;

/**
 * The section of one kind of property in the card editor (A4): the kind draws what it shows and how
 * it is edited, and the editor only puts the sections in order, folds them and puts the keyboard in them.
 */
interface PropertySection {

    /** The name of the section, to fold it and to put the keyboard in it. */
    String key();

    /** The kind of property the section shows. */
    PropertyKind<?> kind();

    /** The section drawn again from the card: a heading, what the card has and the field that adds more. */
    Node draw();
}
