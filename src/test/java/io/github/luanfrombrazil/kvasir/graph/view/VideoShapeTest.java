package io.github.luanfrombrazil.kvasir.graph.view;

import io.github.luanfrombrazil.kvasir.graph.Edge;
import io.github.luanfrombrazil.kvasir.graph.Graph;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.Point;
import io.github.luanfrombrazil.kvasir.graph.layout.dependency.DependencyLayout;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import io.github.luanfrombrazil.kvasir.ui.Fonts;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.PixelWriter;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Vídeo card: the whole thumbnail with a bar below, a taller card that the layout stacks without
 * overlap, and a state band that keeps inside the corners. Only runs with: mvn test -Dcapture=true -Dtest=VideoShapeTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class VideoShapeTest {

    private static final int WIDTH = 1300;
    private static final int HEIGHT = 820;
    private static final Color BAND = Color.web("#ff0000");

    @Test
    void theVideoCardIsTallerAndTheLayoutMakesRoomForIt() {
        CardData video = card("video", new Look.Video("Regra da cadeia", "Canal", "12:34", null, null, false));
        double height = GraphRenderer.height(video);
        assertEquals(Node.WIDTH * 9 / 16 + 62, height, 0.01);
        assertEquals(GraphRenderer.THIN_HEIGHT, GraphRenderer.height(card("topic", Look.TOPIC)), 0.01);

        // A parent with two children, one of them a video with a child of its own.
        Graph graph = new Graph(List.of(node("a"), node("v"), node("b"), node("c")),
                List.of(new Edge("a", "v"), new Edge("a", "b"), new Edge("v", "c")), List.of())
                .withHeights(id -> id.equals("v") ? height : Node.HEIGHT);
        Map<String, Point> at = new DependencyLayout().compute(graph);
        double gap = Math.abs(at.get("v").y() - at.get("b").y()) - (height + Node.HEIGHT) / 2;
        assertTrue(gap >= 39, "the cards in the column overlap or touch: " + gap);
        assertEquals((at.get("v").y() + at.get("b").y()) / 2, at.get("a").y(), 0.5, "two children: parent centered");
        assertEquals(at.get("v").y(), at.get("c").y(), 0.5, "one child: same row");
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
                for (double zoom : new double[]{1.0, 0.7, 0.45}) {
                    WritableImage image = render(zoom);
                    ImageIO.write(toBuffered(image), "png",
                            folder.resolve("video-card-" + (int) (zoom * 100) + ".png").toFile());
                    if (zoom == 1.0) {
                        checkBand(image, "chain");
                        checkBand(image, "list");
                    }
                }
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

    private GraphView view;

    private WritableImage render(double zoom) {
        view = new GraphView(new ViewParameters(), new DependencyLayout());
        view.stopAnimation();
        new Scene(view, WIDTH, HEIGHT);
        view.resize(WIDTH, HEIGHT);
        view.layout();
        Map<String, CardData> cards = new LinkedHashMap<>();
        cards.put("intro", card("intro", "Introdução", Look.TOPIC));
        cards.put("chain", card("chain", new Look.Video("Regra da cadeia explicada com exemplos", "Canal de Matemática",
                "12:34", thumbnail(Color.web("#3574f0"), Color.web("#f2d16b")), "https://youtu.be/a", false, "12/03/2021")));
        cards.put("implicit", card("implicit", new Look.Video(
                "Derivada implícita em 10 minutos, com todos os exercícios da lista resolvidos passo a passo",
                "Aulas de Cálculo", "1:02:05", thumbnail(Color.web("#7fc890"), Color.web("#c3a6f2")), "https://youtu.be/b",
                true, null)));
        cards.put("empty", card("empty", "Aula sem vídeo", new Look.Video(null, null, null, null, null, false)));
        cards.put("list", card("list", "Lista de exercícios", Look.TOPIC));
        Graph graph = new Graph(cards.keySet().stream().map(VideoShapeTest::node).toList(),
                List.of(new Edge("intro", "chain"), new Edge("intro", "empty"), new Edge("chain", "implicit"),
                        new Edge("implicit", "list"), new Edge("empty", "list")), List.of());
        view.show(graph, cards, List.of());
        view.settle();
        view.frameImmediately();
        view.camera().zoomAtCursor(WIDTH / 2.0, HEIGHT / 2.0, zoom / view.camera().scale());
        Point chain = new Point(view.visuals.get("chain").x, view.visuals.get("chain").y);
        view.camera().centerOn(chain.x() + Node.WIDTH, chain.y(), WIDTH, HEIGHT);
        view.camera().jumpToTarget();
        view.settle();
        view.drawNow();
        return view.canvas().snapshot(null, null);
    }

    /** The pixels just outside the rounded corner stay the background: no red of the band sticks out. */
    private void checkBand(WritableImage image, String id) {
        GraphView.Visual v = view.visuals.get(id);
        double e = view.camera().scale();
        double left = view.camera().screenX(v.x) - Node.WIDTH * e / 2;
        double top = view.camera().screenY(v.y) - GraphRenderer.height(view.cards.get(id)) * e / 2;
        double right = left + Node.WIDTH * e;
        PixelReader pixels = image.getPixelReader();
        for (int d = 0; d <= 1; d++) {
            assertFalse(red(pixels.getColor((int) Math.round(left) + d, (int) Math.round(top) + d)), id + ": left corner");
            assertFalse(red(pixels.getColor((int) Math.round(right) - 1 - d, (int) Math.round(top) + d)), id + ": right corner");
        }
        // The band itself is there, in the middle of the top edge.
        assertTrue(red(pixels.getColor((int) ((left + right) / 2), (int) Math.round(top) + 2)), id + ": the band");
    }

    private static boolean red(Color c) {
        return c.getRed() > 0.6 && c.getGreen() < 0.35 && c.getBlue() < 0.35;
    }

    private static WritableImage thumbnail(Color from, Color to) {
        WritableImage image = new WritableImage(320, 180);
        PixelWriter writer = image.getPixelWriter();
        for (int y = 0; y < 180; y++) {
            for (int x = 0; x < 320; x++) {
                writer.setColor(x, y, from.interpolate(to, (x + y) / 500.0));
            }
        }
        return image;
    }

    private static Node node(String id) {
        return new Node(id, null, null);
    }

    private static CardData card(String id, Look look) {
        return card(id, id, look);
    }

    private static CardData card(String id, String title, Look look) {
        return new CardData(id, title, BAND, 0, 0.6, List.of(), List.of(), false, false, false, false, look);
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
