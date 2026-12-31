package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.shell.BarModule;
import javafx.scene.Node;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * One module of the bar as the app wires it (D-84): its icon, what it shows in the center and what
 * happens when it is opened. The app keeps one list of them, so a new module is one entry there
 * and an id written wrong cannot open the wrong thing.
 *
 * @param bar     the icon, its name and shortcut, and whether it is a view or an action
 * @param view    for a view, what it shows in the center; null for an action
 * @param ofTrack for a view of a track (graph, kanban, list, deck), which needs a track open
 * @param opened  what is done each time the module is opened: refreshing a view, or the action itself
 */
record AppModule(BarModule bar, Supplier<Node> view, boolean ofTrack, Runnable opened) {

    String id() {
        return bar.id();
    }

    boolean isView() {
        return bar.kind() == BarModule.Kind.VIEW;
    }

    /** A view, shown in the center. */
    static AppModule view(BarModule bar, Supplier<Node> view, boolean ofTrack, Runnable opened) {
        return new AppModule(bar, view, ofTrack, opened);
    }

    /** An action, done at once and never "open". */
    static AppModule action(BarModule bar, Runnable action) {
        return new AppModule(bar, null, false, action);
    }

    /** The module of that id among these. */
    static Optional<AppModule> find(List<AppModule> modules, String id) {
        return modules.stream().filter(m -> m.id().equals(id)).findFirst();
    }
}
