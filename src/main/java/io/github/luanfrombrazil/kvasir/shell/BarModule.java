package io.github.luanfrombrazil.kvasir.shell;

import javafx.scene.input.KeyCombination;

/**
 * One icon of the module bar (D-84). The bar knows only this: what the module shows is the
 * app's business, so a module never depends on another one.
 *
 * @param id       a stable key, saved with the hidden modules
 * @param name     shown in the tooltip and in the right click menu
 * @param icon     a name of {@link io.github.luanfrombrazil.kvasir.ui.Icons}
 * @param shortcut shown in the menu and opening the module; null for none
 * @param kind     what a click does
 * @param bottom   true for the icons at the foot of the bar (focus, vault, settings)
 */
public record BarModule(String id, String name, String icon, KeyCombination shortcut, Kind kind, boolean bottom) {

    public enum Kind {
        /** Shown in the center, in place of what was there (graph, kanban, calendar, shelf...). */
        VIEW,
        /** Swaps the side panel; clicking it again while open collapses the panel (explorer, search). */
        PANEL,
        /** Does something at once and is never "open" (settings, vault). */
        ACTION
    }

    public BarModule {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("A module needs an id");
        }
    }
}
