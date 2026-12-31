package io.github.luanfrombrazil.kvasir.graph.view.data;

import java.util.List;

/**
 * Low-weight note: left out of the layout, shown up close next to the focused card.
 *
 * @param elementId the file it stands for, to open it on a click; null for none
 */
public record PointNote(String title, List<String> linkedTo, String elementId) {

    public PointNote(String title, List<String> linkedTo) {
        this(title, linkedTo, null);
    }
}
