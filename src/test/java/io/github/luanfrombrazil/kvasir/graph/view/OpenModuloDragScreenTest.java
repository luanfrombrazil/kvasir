package io.github.luanfrombrazil.kvasir.graph.view;

import io.github.luanfrombrazil.kvasir.graph.Edge;
import io.github.luanfrombrazil.kvasir.graph.Graph;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.layout.dependency.DependencyLayout;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import io.github.luanfrombrazil.kvasir.ui.Hands;
import javafx.geometry.Point2D;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * On screen (N-10): with a Módulo open, a card dragged under the card drawn after it lands in that
 * column, where the mouse lets it go. Only runs with:
 * mvn test -Dcapture=true -Dtest=OpenModuloDragScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class OpenModuloDragScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    @Test
    void aCardDroppedUnderTheCardAfterTheModuloTakesItsColumn() throws Exception {
        GraphView[] graph = new GraphView[1];
        Hands.play(() -> {
            io.github.luanfrombrazil.kvasir.ui.Fonts.load();
            GraphView view = new GraphView(new ViewParameters(), new DependencyLayout());
            Map<String, CardData> cards = new LinkedHashMap<>();
            cards.put("m", new CardData("m", "Derivadas", Color.GRAY, 0, 0.5, List.of(), List.of(), true, false, false,
                    false, new Look.Container(List.of(), 0, 0), null, null));
            cards.put("x", card("x", "Regra da cadeia"));
            cards.put("z", card("z", "Limites"));
            view.show(new Graph(List.of(new Node("m", null, null), new Node("x", null, null), new Node("z", null, null)),
                    List.of(new Edge("m", "x")), List.of()), cards, List.of());
            view.setExpanded("m", true);
            view.makeRoom();
            view.settle();
            view.fit();
            graph[0] = view;
            return view;
        }, 1400, 800, CSS, hands -> {
            hands.pause(30);
            hands.capture("modulo-aberto-antes-de-arrastar.png");
            // From the middle of "Limites" to just under "Regra da cadeia", drawn after the open Módulo.
            hands.drag(() -> title(graph[0], "z", 0), () -> title(graph[0], "x", 120));
            hands.pause(60);
            hands.then(() -> graph[0].settle());
            hands.pause(10);
            hands.capture("modulo-aberto-depois-de-arrastar.png");
            hands.check(() -> graph[0].visuals.get("z").baseX == graph[0].visuals.get("x").baseX,
                    () -> "the card did not land in the column of the card drawn there: "
                            + graph[0].visuals.get("z").baseX + " vs " + graph[0].visuals.get("x").baseX);
        });
    }

    private static CardData card(String id, String title) {
        return new CardData(id, title, Color.GRAY, 0, 0.5, List.of(), List.of(), false, false, false, false);
    }

    /** The point on the screen on the title of a card, or that far below it. */
    private static Point2D title(GraphView view, String id, double below) {
        GraphView.Visual visual = view.visuals.get(id);
        return view.localToScreen(view.camera().screenX(visual.x + Node.WIDTH / 2),
                view.camera().screenY(visual.y + 20 + below));
    }
}
