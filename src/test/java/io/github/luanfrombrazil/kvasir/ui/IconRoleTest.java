package io.github.luanfrombrazil.kvasir.ui;

import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.shape.SVGPath;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * In a high contrast theme the text and the secondary text have the same color: an icon asked in
 * one of them still takes that one's role, so it follows the next theme as it should. No window opens.
 */
class IconRoleTest {

    @Test
    void anIconKeepsTheRoleItWasAskedIn() {
        try {
            for (Themes.Theme theme : Themes.Theme.values()) {
                if (theme == Themes.Theme.CUSTOM) {
                    continue;
                }
                Palette.use(Themes.classes(theme, true));
                assertTrue(classOf(Icons.icon("sync", 14, Palette.TEXT)).equals("icon-text"), theme + ": TEXT");
                assertTrue(classOf(Icons.icon("sync", 14, Palette.TEXT_2)).equals("icon-default"), theme + ": TEXT_2");
                assertTrue(classOf(Icons.icon("sync", 14, Palette.TEXT_3)).equals("icon-faint"), theme + ": TEXT_3");
            }
        } finally {
            Palette.use(Themes.classes(Themes.theme(), Themes.contrast()));
        }
    }

    private static String classOf(Node icon) {
        List<Node> all = new ArrayList<>(List.of(icon));
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i) instanceof SVGPath path) {
                return path.getStyleClass().stream().filter(c -> c.startsWith("icon-")).findFirst().orElse("");
            }
            if (all.get(i) instanceof Parent parent) {
                all.addAll(parent.getChildrenUnmodifiable());
            }
            if (all.get(i) instanceof Group group) {
                all.addAll(group.getChildren());
            }
        }
        return "";
    }
}
