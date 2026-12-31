package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.graph.view.GraphRenderer.Control;
import io.github.luanfrombrazil.kvasir.graph.view.GraphView;
import io.github.luanfrombrazil.kvasir.property.PropertyKind;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import io.github.luanfrombrazil.kvasir.video.VideoSource;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.geometry.Point2D;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.robot.Robot;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * The Vídeo card with the real mouse: the check, the play button, the double and the right click.
 * Only runs with: mvn test -Dcapture=true -Dtest=VideoCardTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class VideoCardTest {

    @TempDir
    Path root;

    private final Deque<Runnable> steps = new ArrayDeque<>();
    private final List<String> opened = new ArrayList<>();
    private Robot robot;
    private GraphView graph;

    @Test
    void theVideoCardIsWatchedCheckedAndOpened() throws Exception {
        MediaController.useVideoSource(new VideoSource() {
            @Override
            public Info fetch(String url) throws IOException {
                if (url.contains("ccccccccccc")) {
                    throw new IOException("offline");
                }
                return url.contains("aaaaaaaaaaa")
                        ? new Info("Regra da cadeia", "Canal de Matemática", null, "https://i/a.jpg", "12:34")
                        : new Info("Derivada implícita em 10 minutos, com todos os exercícios da lista resolvidos passo a passo",
                        "Aulas de Cálculo", null, "https://i/b.jpg", "1:02:05");
            }

            @Override
            public byte[] download(String url) throws IOException {
                return thumbnail(url.contains("a.jpg"));
            }
        });
        MediaController.useBrowser(opened::add);
        CompletableFuture<Void> done = new CompletableFuture<>();
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor setup = new LevelEditor(vault, track);
            Card chain = video(setup, "Aula 1", "https://youtu.be/aaaaaaaaaaa");
            Card implicit = video(setup, "Aula 2", "https://youtu.be/bbbbbbbbbbb");
            Card offline = video(setup, "Aula 3, sem internet", "https://youtu.be/ccccccccccc");
            Card empty = video(setup, "Aula 4, sem vídeo", null);
            Card exercises = setup.createCard("Lista de exercícios", null);
            setup.connect(chain.id(), implicit.id());
            setup.connect(implicit.id(), offline.id());
            setup.connect(implicit.id(), empty.id());
            setup.connect(offline.id(), exercises.id());
            setup.connect(empty.id(), exercises.id());
            try {
                Platform.startup(() -> {
                });
            } catch (IllegalStateException alreadyStarted) {
                // started by another test
            }
            Platform.setImplicitExit(false);
            Platform.runLater(() -> {
                try {
                    io.github.luanfrombrazil.kvasir.ui.Fonts.load();
                    MainView view = new MainView(vault);
                    Scene scene = new Scene(view, 1500, 860);
                    scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                    Stage stage = new Stage();
                    stage.setScene(scene);
                    stage.setX(20);
                    stage.setY(20);
                    stage.show();
                    stage.toFront();
                    view.showView("graph");
                    robot = new Robot();
                    graph = view.graphView();
                    pause(90);
                    then(() -> zoom(implicit.id(), 1.0));
                    pause(60);
                    then(() -> capture(scene, "video-1-near.png"));
                    // The play button opens the browser; the card stays as it is.
                    click(() -> control(chain, Control.Kind.PLAY), 1, MouseButton.PRIMARY);
                    pause(40);
                    then(() -> check(opened.equals(List.of("https://youtu.be/aaaaaaaaaaa")), "opened " + opened));
                    // The check: done, and the next one is free.
                    then(() -> check(state(implicit).equals("blocked"), "the second video should start blocked"));
                    click(() -> control(chain, Control.Kind.DONE), 1, MouseButton.PRIMARY);
                    pause(40);
                    then(() -> {
                        check(state(chain).equals("done"), "the check left it " + state(chain));
                        check(state(implicit).equals("available"), "the next one is " + state(implicit));
                        capture(scene, "video-2-done.png");
                    });
                    click(() -> control(chain, Control.Kind.DONE), 1, MouseButton.PRIMARY);
                    pause(40);
                    then(() -> {
                        // Its video was opened: unchecked, it is in progress again (the state follows what it has).
                        check(state(chain).equals("in-progress"), "the second click left it " + state(chain));
                        check(state(implicit).equals("blocked"), "the next one is " + state(implicit));
                    });
                    click(() -> control(chain, Control.Kind.DONE), 1, MouseButton.PRIMARY);
                    pause(40);
                    then(() -> zoom(implicit.id(), 0.7));
                    pause(60);
                    then(() -> capture(scene, "video-3-medium.png"));
                    then(() -> zoom(implicit.id(), 0.4));
                    pause(60);
                    then(() -> capture(scene, "video-4-far.png"));
                    then(() -> zoom(implicit.id(), 0.1));
                    pause(60);
                    then(() -> capture(scene, "video-5-dots.png"));
                    then(() -> zoom(implicit.id(), 1.0));
                    pause(60);
                    // Right click: the menu of every card.
                    click(() -> control(implicit, Control.Kind.PLAY), 1, MouseButton.SECONDARY);
                    pause(20);
                    then(() -> {
                        boolean menu = javafx.stage.Window.getWindows().stream().anyMatch(w ->
                                w instanceof javafx.scene.control.ContextMenu m && m.isShowing()
                                        && m.getItems().stream().anyMatch(i -> "Excluir".equals(i.getText())));
                        check(menu, "no menu on the right click");
                        robot.keyType(javafx.scene.input.KeyCode.ESCAPE);
                    });
                    pause(20);
                    // A double click on the play button opens the card, not the video.
                    click(() -> control(implicit, Control.Kind.PLAY), 2, MouseButton.PRIMARY);
                    pause(60);
                    then(() -> {
                        check(opened.size() == 1, "the double click opened " + opened);
                        check(view.lookup(".editor-header") != null, "the double click did not open the editor");
                        capture(scene, "video-6-editor.png");
                        stage.close();
                        done.complete(null);
                    });
                    run(done);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(90, TimeUnit.SECONDS);
        } finally {
            MediaController.useBrowser(null);
        }
    }

    private static Card video(LevelEditor setup, String title, String url) throws IOException {
        Card card = setup.createCard(title, null, LevelEditor.NEW_VIDEO);
        if (card.shape() != CardShape.VIDEO) {
            throw new AssertionError("Novo › Vídeo made a " + card.shape());
        }
        if (url != null) {
            setup.add(card, PropertyKind.VIDEOS, p -> p.add(url));
        }
        return card;
    }

    private static String state(Card card) {
        return card.property(StateProperty.class).orElseThrow().optionId();
    }

    private void zoom(String id, double scale) {
        graph.focusCard(id);
        graph.camera().zoomAtCursor(graph.getWidth() / 2, graph.getHeight() / 2, scale / graph.camera().scale());
        graph.camera().jumpToTarget();
        graph.markDirty();
    }

    private Control control(Card card, Control.Kind kind) {
        return graph.controls().stream().filter(c -> c.cardId().equals(card.id()) && c.kind() == kind).findFirst()
                .orElseThrow(() -> new AssertionError("no " + kind + " on " + card.title()));
    }

    private void click(Supplier<Control> target, int times, MouseButton with) {
        then(() -> {
            Control c = target.get();
            Point2D at = graph.canvas().localToScreen(c.x() + c.width() / 2, c.y() + c.height() / 2);
            robot.mouseMove(at);
        });
        pause(8);
        for (int i = 0; i < times; i++) {
            then(() -> robot.mousePress(with));
            pause(2);
            then(() -> robot.mouseRelease(with));
            pause(2);
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }

    private void then(Runnable step) {
        steps.add(step);
    }

    private void pause(int pulses) {
        for (int i = 0; i < pulses; i++) {
            steps.add(() -> {
            });
        }
    }

    private void run(CompletableFuture<Void> done) {
        new AnimationTimer() {
            @Override
            public void handle(long now) {
                Runnable next = steps.poll();
                if (next == null) {
                    stop();
                    return;
                }
                try {
                    next.run();
                } catch (Throwable e) {
                    stop();
                    done.completeExceptionally(e);
                }
            }
        }.start();
    }

    /** As YouTube gives it: 4:3, with black bands above and below the picture. */
    private static byte[] thumbnail(boolean first) throws IOException {
        BufferedImage image = new BufferedImage(480, 360, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setPaint(new GradientPaint(0, 45, first ? new Color(0x1f6f8b) : new Color(0x7a3b69), 480, 315,
                first ? new Color(0x99c24d) : new Color(0xf2a65a)));
        g.fillRect(0, 45, 480, 270);
        g.setColor(new Color(255, 255, 255, 220));
        g.setFont(new java.awt.Font("Segoe UI", java.awt.Font.BOLD, 54));
        g.drawString(first ? "(f∘g)'" : "dy/dx", 40, 140);
        g.setStroke(new java.awt.BasicStroke(6));
        g.drawArc(220, 120, 220, 260, 20, 140);
        g.dispose();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", bytes);
        return bytes.toByteArray();
    }

    private static void capture(Scene scene, String name) {
        try {
            var image = scene.snapshot(null);
            BufferedImage out = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < out.getHeight(); y++) {
                for (int x = 0; x < out.getWidth(); x++) {
                    out.setRGB(x, y, image.getPixelReader().getArgb(x, y));
                }
            }
            Path file = Path.of("target/screenshots", name);
            Files.createDirectories(file.getParent());
            ImageIO.write(out, "png", file.toFile());
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
