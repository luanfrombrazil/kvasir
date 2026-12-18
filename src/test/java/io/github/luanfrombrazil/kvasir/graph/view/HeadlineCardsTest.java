package io.github.luanfrombrazil.kvasir.graph.view;

import io.github.luanfrombrazil.kvasir.graph.Edge;
import io.github.luanfrombrazil.kvasir.graph.Graph;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.Point;
import io.github.luanfrombrazil.kvasir.graph.layout.dependency.DependencyLayout;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.graph.view.data.Headline;
import io.github.luanfrombrazil.kvasir.ui.Fonts;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Plain cards without tasks: one line of what matters most, or thin with only the title; the layout
 * keeps its rules with the new heights. Only runs with: mvn test -Dcapture=true -Dtest=HeadlineCardsTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class HeadlineCardsTest {

    private static final int WIDTH = 1500;
    private static final int HEIGHT = 820;

    @Test
    void theHeightFollowsWhatTheCardShows() {
        assertEquals(Node.HEIGHT, GraphRenderer.height(withTasks("a")), 0.01);
        assertEquals(GraphRenderer.HEADLINE_HEIGHT, GraphRenderer.height(card("b", "B", date())), 0.01);
        assertEquals(GraphRenderer.THIN_HEIGHT, GraphRenderer.height(card("c", "C", null)), 0.01);
    }

    @Test
    void theLayoutKeepsItsRulesWithThinAndTallCards() {
        Map<String, CardData> cards = cards();
        Graph graph = graph(cards).withHeights(id -> GraphRenderer.height(cards.get(id)));
        Map<String, Point> at = new DependencyLayout().compute(graph);
        // Two children: the parent in the middle. Two parents: the child in the middle. One child: same row.
        assertEquals((at.get("limits").y() + at.get("chain").y()) / 2, at.get("intro").y(), 0.5);
        assertEquals((at.get("chain").y() + at.get("book").y()) / 2, at.get("exam").y(), 0.5);
        assertEquals(at.get("limits").y(), at.get("book").y(), 0.5);
        // No two cards of a column overlap.
        for (String a : at.keySet()) {
            for (String b : at.keySet()) {
                if (a.compareTo(b) < 0 && Math.abs(at.get(a).x() - at.get(b).x()) < 1) {
                    double gap = Math.abs(at.get(a).y() - at.get(b).y()) - (graph.height(a) + graph.height(b)) / 2;
                    assertTrue(gap > 10, a + " and " + b + " overlap: " + gap);
                }
            }
        }
        // The long connection passes between the cards it skips, not behind them.
        Point from = at.get("intro");
        Point to = at.get("exam");
        for (String id : List.of("limits", "chain", "book")) {
            Point p = at.get(id);
            if (p.x() > from.x() && p.x() < to.x()) {
                double lineY = from.y() + (to.y() - from.y()) * (p.x() - from.x()) / (to.x() - from.x());
                assertTrue(Math.abs(p.y() - lineY) >= graph.height(id) / 2, id + " is behind the long connection");
            }
        }
    }

    @Test
    void capture() throws Exception {
        Path folder = Path.of("target", "captures");
        Files.createDirectories(folder);
        CountDownLatch end = new CountDownLatch(1);
        Throwable[] failure = new Throwable[1];
        Runnable work = () -> {
            try {
                Fonts.load();
                for (double zoom : new double[]{1.0, 0.7}) {
                    ImageIO.write(toBuffered(render(zoom)), "png",
                            folder.resolve("headline-cards-" + (int) (zoom * 100) + ".png").toFile());
                }
                ImageIO.write(toBuffered(renderExpanded()), "png", folder.resolve("related-expanded.png").toFile());
            } catch (Throwable e) {
                failure[0] = e;
            } finally {
                end.countDown();
            }
        };
        try {
            Platform.startup(work);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(work);
        }
        assertTrue(end.await(120, TimeUnit.SECONDS));
        if (failure[0] != null) {
            throw new AssertionError(failure[0]);
        }
    }

    private static WritableImage render(double zoom) {
        GraphView view = new GraphView(new ViewParameters(), new DependencyLayout());
        view.stopAnimation();
        new Scene(view, WIDTH, HEIGHT);
        view.resize(WIDTH, HEIGHT);
        view.layout();
        Map<String, CardData> cards = cards();
        view.show(graph(cards), cards, List.of());
        view.settle();
        view.frameImmediately();
        view.camera().zoomAtCursor(WIDTH / 2.0, HEIGHT / 2.0, zoom / view.camera().scale());
        GraphView.Visual chain = view.visuals.get("chain");
        view.camera().centerOn(chain.x, chain.y, WIDTH, HEIGHT);
        view.camera().jumpToTarget();
        view.settle();
        view.drawNow();
        return view.canvas().snapshot(null, null);
    }

    /** A card opened with its Relacionados, each leading to its card. */
    private static WritableImage renderExpanded() {
        GraphView view = new GraphView(new ViewParameters(), new DependencyLayout());
        view.stopAnimation();
        new Scene(view, WIDTH, HEIGHT);
        view.resize(WIDTH, HEIGHT);
        view.layout();
        Map<String, CardData> cards = cards();
        CardData limits = cards.get("limits");
        cards.put("limits", new CardData("limits", limits.title(), limits.stateColor(), 0, 0.6, List.of(), List.of(
                new CardData.Detail("Prova", "09/12/2026", "Datas", "calendar"),
                new CardData.Detail("Lista de exercícios", "vínculo manual", "Relacionados", "link", null, "card:exam"),
                new CardData.Detail("Regra da cadeia", "link entre as notas · 2 obras em comum", "Relacionados", "link",
                        null, "card:chain"),
                new CardData.Detail("Leitura do capítulo 3", "termos em comum: limite, continuidade", "Relacionados",
                        "link", null, "card:book")), false, false, false, false, null, limits.headline()));
        view.show(graph(cards), cards, List.of());
        view.settle();
        view.frameImmediately();
        view.camera().zoomAtCursor(WIDTH / 2.0, HEIGHT / 2.0, 1.0 / view.camera().scale());
        view.setExpanded("limits", true);
        GraphView.Visual limitsAt = view.visuals.get("limits");
        view.camera().centerOn(limitsAt.x, limitsAt.y + 80, WIDTH, HEIGHT);
        view.camera().jumpToTarget();
        view.settle();
        view.drawNow();
        return view.canvas().snapshot(null, null);
    }

    private static Map<String, CardData> cards() {
        Map<String, CardData> cards = new LinkedHashMap<>();
        cards.put("intro", withTasks("intro"));
        cards.put("limits", card("limits", "Limites", date()));
        cards.put("chain", card("chain", "Regra da cadeia", new Headline("play",
                "Regra da cadeia explicada com exemplos", "Canal de Matemática", false)));
        cards.put("book", card("book", "Leitura do capítulo 3", new Headline("book", "Stewart, 2016", "+2", false)));
        cards.put("late", card("late", "Entregar a lista", new Headline("calendar", "Entrega · 04/12",
                "atrasada há 2 dias", true)));
        cards.put("exam", card("exam", "Prova 1", null));
        cards.put("review", card("review", "Revisão", null));
        return cards;
    }

    private static Graph graph(Map<String, CardData> cards) {
        return new Graph(cards.keySet().stream().map(id -> new Node(id, null, null)).toList(),
                List.of(new Edge("intro", "limits"), new Edge("intro", "chain"), new Edge("limits", "book"),
                        new Edge("chain", "exam"), new Edge("book", "exam"), new Edge("intro", "exam"),
                        new Edge("exam", "review"), new Edge("late", "review")), List.of());
    }

    private static Headline date() {
        return new Headline("calendar", "Prova · 09/12", "em 3 dias", false);
    }

    private static CardData withTasks(String id) {
        return new CardData(id, "Introdução", Color.web("#4f8fea"), 0.5, 0.6,
                List.of(new CardData.Task("Lista 1", true), new CardData.Task("Lista 2", false)), List.of(),
                false, true, false, false);
    }

    private static CardData card(String id, String title, Headline headline) {
        return new CardData(id, title, Color.web("#4f8fea"), 0, 0.6, List.of(), List.of(), false, false, false, false,
                null, headline);
    }

    private static BufferedImage toBuffered(WritableImage image) {
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        BufferedImage output = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        PixelReader reader = image.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                output.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        return output;
    }
}
