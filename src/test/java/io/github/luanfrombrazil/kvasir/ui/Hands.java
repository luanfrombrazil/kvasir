package io.github.luanfrombrazil.kvasir.ui;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.robot.Robot;
import javafx.stage.Stage;
import javafx.stage.Window;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Uses a window as a person does, one step per frame: clicks, drags, types and takes pictures. Run
 * it with -Dglass.platform=Headless and neither the window nor the mouse are the real ones.
 */
public final class Hands {

    private final Deque<Runnable> steps = new ArrayDeque<>();
    private final CompletableFuture<Void> done = new CompletableFuture<>();
    private static boolean control;
    private Robot robot;
    private Stage stage;

    private Hands() {
    }

    /** Builds the window on the JavaFX thread, plays the steps the script writes and closes it. */
    public static void play(java.util.concurrent.Callable<Parent> root, double width, double height, String css, Consumer<Hands> script)
            throws Exception {
        Hands hands = new Hands();
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        Platform.runLater(() -> {
            try {
                Fonts.load();
                Scene scene = new Scene(root.call(), width, height);
                scene.getStylesheets().add(Hands.class.getResource(css).toExternalForm());
                scene.addEventFilter(MouseEvent.ANY, Hands::plainClick);
                PopupGuard.install(scene);
                hands.stage = new Stage();
                hands.stage.setScene(scene);
                hands.stage.setX(20);
                hands.stage.setY(20);
                hands.stage.show();
                hands.robot = new Robot();
                hands.pause(30);
                script.accept(hands);
                hands.start();
            } catch (Throwable e) {
                hands.done.completeExceptionally(e);
            }
        });
        try {
            hands.done.get(120, TimeUnit.SECONDS);
        } finally {
            Platform.runLater(() -> {
                if (hands.stage != null) {
                    hands.stage.close();
                }
            });
        }
    }

    /** The headless mouse says every click asks for a menu, and table headings ignore those. */
    private static void plainClick(MouseEvent e) {
        boolean button = e.getEventType() == MouseEvent.MOUSE_PRESSED || e.getEventType() == MouseEvent.MOUSE_RELEASED;
        if (e.isPopupTrigger() && e.getButton() == MouseButton.PRIMARY && button
                || control && !e.isControlDown() && (button || e.getEventType() == MouseEvent.MOUSE_CLICKED)) {
            e.consume();
            javafx.event.Event.fireEvent(e.getTarget(), new MouseEvent(e.getEventType(), e.getSceneX(), e.getSceneY(),
                    e.getScreenX(), e.getScreenY(), e.getButton(), e.getClickCount(), e.isShiftDown(), e.isControlDown() || control,
                    e.isAltDown(), e.isMetaDown(), e.isPrimaryButtonDown(), e.isMiddleButtonDown(), e.isSecondaryButtonDown(),
                    e.isSynthesized(), false, e.isStillSincePress(), e.getPickResult()));
        }
    }

    public Scene scene() {
        return stage.getScene();
    }

    public void then(Runnable step) {
        steps.add(step);
    }

    public void pause(int frames) {
        for (int i = 0; i < frames; i++) {
            steps.add(() -> {
            });
        }
    }

    public void check(Supplier<Boolean> ok, Supplier<String> message) {
        then(() -> {
            if (!ok.get()) {
                throw new AssertionError(message.get());
            }
        });
    }

    public void click(Supplier<Node> target) {
        click(target, 1, MouseButton.PRIMARY);
    }

    public void click(Supplier<Node> target, int times, MouseButton with) {
        clickAt(() -> middle(target.get()), times, with);
    }

    public void clickAt(Supplier<Point2D> target, int times, MouseButton with) {
        then(() -> robot.mouseMove(target.get()));
        pause(4);
        for (int i = 0; i < times; i++) {
            then(() -> robot.mousePress(with));
            pause(1);
            then(() -> robot.mouseRelease(with));
            pause(1);
        }
        pause(12);
    }

    public void drag(Supplier<Point2D> from, Supplier<Point2D> to) {
        Point2D[] ends = new Point2D[2];
        then(() -> {
            ends[0] = from.get();
            ends[1] = to.get();
            robot.mouseMove(ends[0]);
        });
        pause(3);
        then(() -> robot.mousePress(MouseButton.PRIMARY));
        for (int i = 1; i <= 12; i++) {
            double part = i / 12.0;
            then(() -> robot.mouseMove(ends[0].interpolate(ends[1], part)));
            pause(1);
        }
        then(() -> robot.mouseRelease(MouseButton.PRIMARY));
        pause(12);
    }

    public void key(KeyCode... keys) {
        then(() -> {
            stage.requestFocus();
            for (KeyCode key : keys) {
                robot.keyPress(key);
            }
            for (int i = keys.length - 1; i >= 0; i--) {
                robot.keyRelease(keys[i]);
            }
        });
        pause(8);
    }

    /** The clicks that follow are made with Ctrl held, which the headless keyboard cannot do. */
    public void holdControl(boolean held) {
        then(() -> control = held);
    }

    /** Writes in the field that has the focus. */
    public void type(String text) {
        then(() -> {
            Node owner = focused();
            if (!(owner instanceof javafx.scene.control.TextInputControl field)) {
                throw new AssertionError("no text field has the focus, but " + owner);
            }
            field.replaceSelection(text);
        });
        pause(4);
    }

    /** The node with the focus, in a popup when one is open. */
    public Node focused() {
        for (Window window : Window.getWindows().reversed()) {
            if (window.isShowing() && window.getScene() != null && window.getScene().getFocusOwner()
                    instanceof javafx.scene.control.TextInputControl field) {
                return field;
            }
        }
        return scene().getFocusOwner();
    }

    /** The first visible node with that style, in any window; or with that text or accessible text. */
    public Node find(String what) {
        return all(what).stream().findFirst().orElseThrow(() -> new AssertionError("nothing shows " + what));
    }

    public boolean shows(String what) {
        return !all(what).isEmpty();
    }

    public List<Node> all(String what) {
        return Window.getWindows().reversed().stream().filter(w -> w.isShowing() && w.getScene() != null)
                .flatMap(w -> w.getScene().getRoot().lookupAll("*").stream()).distinct()
                .filter(n -> what.startsWith(".") ? n.getStyleClass().contains(what.substring(1))
                        : n instanceof Labeled l && what.equals(l.getText()) || what.equals(n.getAccessibleText())
                        || n instanceof javafx.scene.text.Text t && what.equals(t.getText()))
                .filter(Hands::isSeen).toList();
    }

    private static boolean isSeen(Node node) {
        for (Node at = node; at != null; at = at.getParent()) {
            if (!at.isVisible()) {
                return false;
            }
        }
        return node.getBoundsInLocal().getWidth() > 0;
    }

    public static Point2D middle(Node node) {
        Bounds box = node.localToScreen(node.getBoundsInLocal());
        return new Point2D(box.getCenterX(), box.getCenterY());
    }

    /** A picture of the window with the popups open over it. */
    public void capture(String name) {
        then(() -> {
            BufferedImage out = image(scene());
            java.awt.Graphics2D g = out.createGraphics();
            double x0 = stage.getX() + scene().getX();
            double y0 = stage.getY() + scene().getY();
            for (Window window : Window.getWindows()) {
                if (window != stage && window.isShowing() && window instanceof javafx.stage.PopupWindow) {
                    window.getScene().setFill(javafx.scene.paint.Color.TRANSPARENT);
                    g.drawImage(image(window.getScene()), (int) (window.getX() - x0), (int) (window.getY() - y0), null);
                } else if (window != stage && window.isShowing()) {
                    g.drawImage(image(window.getScene()), (int) (window.getX() - x0), (int) (window.getY() - y0), null);
                }
            }
            g.dispose();
            try {
                Path file = Path.of("target/screenshots", name);
                Files.createDirectories(file.getParent());
                ImageIO.write(out, "png", file.toFile());
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }

    private static BufferedImage image(Scene scene) {
        var image = scene.snapshot(null);
        BufferedImage out = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < out.getHeight(); y++) {
            for (int x = 0; x < out.getWidth(); x++) {
                out.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
        }
        return out;
    }

    private void start() {
        new AnimationTimer() {
            @Override
            public void handle(long now) {
                Runnable next = steps.poll();
                if (next == null) {
                    stop();
                    done.complete(null);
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
}
