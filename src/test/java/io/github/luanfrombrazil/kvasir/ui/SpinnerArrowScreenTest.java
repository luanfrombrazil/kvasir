package io.github.luanfrombrazil.kvasir.ui;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * On screen, the arrows of a number field in the dark themes where they went dark under the mouse.
 * Only runs with: mvn test -Dcapture=true -Dtest=SpinnerArrowScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class SpinnerArrowScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    @Test
    void theArrowsShowUnderTheMouse() throws Exception {
        Theme was = new Theme(Themes.theme(), Themes.contrast());
        try {
            for (Themes.Theme theme : new Themes.Theme[]{Themes.Theme.CATPPUCCIN_MACCHIATO, Themes.Theme.TOKYO_NIGHT_STORM}) {
                @SuppressWarnings("unchecked")
                Spinner<Integer>[] field = new Spinner[1];
                Hands.play(() -> {
                    field[0] = new Spinner<>(1, 60, 25);
                    HBox row = new HBox(12, new Label("Minutos de foco"), field[0]);
                    VBox root = new VBox(row);
                    root.setPadding(new Insets(24));
                    return root;
                }, 360, 110, CSS, hands -> {
                    hands.then(() -> Themes.use(theme, false));
                    hands.pause(10);
                    hands.then(() -> hands.scene().getRoot().setStyle("-fx-background-color: -sb-app;"));
                    hands.clickAt(() -> Hands.middle(arrow(field[0])), 0, javafx.scene.input.MouseButton.PRIMARY);
                    hands.pause(10);
                    hands.capture("setas-do-campo-" + theme.id + ".png");
                });
            }
        } finally {
            Themes.use(was.theme(), was.contrast());
        }
    }

    private static Node arrow(Spinner<Integer> number) {
        return number.lookup(".increment-arrow-button");
    }

    private record Theme(Themes.Theme theme, boolean contrast) {
    }
}
