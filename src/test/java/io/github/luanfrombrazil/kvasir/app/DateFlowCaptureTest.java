package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * A new date starts by its day and then its name, with the fewest clicks; Toda semana marks and
 * unmarks the weekdays, never the last one, and the fields fit the editor.
 * Only runs with: mvn test -Dcapture=true -Dtest=DateFlowCaptureTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class DateFlowCaptureTest {

    @TempDir
    Path root;

    @Test
    void aDateIsMadeByItsDayThenItsName() throws Exception {
        Path folder = Path.of("target", "captures");
        Files.createDirectories(folder);
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card card = new LevelEditor(vault, track).createCard("Prova", null);
            LocalDate day = LocalDate.of(2026, 12, 10);
            run(vault, (view, scene, done) -> {
                view.showView("graph");
                view.openCard(card.id());
                // Adicionar › Data: the calendar for the day, no date yet.
                view.addToCard(card.id(), "dates");
                waitFor(() -> scene.lookup("#dates-new") != null, () -> {
                    check(dates(card).isEmpty(), "a date was made before the day");
                    ((DatePicker) scene.lookup("#dates-new")).setValue(day);
                    waitFor(() -> focused(scene, "dates-field"), () -> {
                        check(dates(card).size() == 1 && dates(card).getFirst().day().equals(day), "the day did not make the date");
                        TextField name = (TextField) scene.getFocusOwner();
                        check(name.getSelectedText().equals(name.getText()), "the name is not all selected");
                        name.replaceSelection("P1");
                        name.fireEvent(new javafx.event.ActionEvent());
                        check(dates(card).getFirst().name().equals("P1"), "Enter did not keep the name");
                        // Closed with no day: nothing is made.
                        view.addToCard(card.id(), "dates");
                        waitFor(() -> scene.lookup("#dates-new") != null, () -> {
                            DatePicker picker = (DatePicker) scene.lookup("#dates-new");
                            picker.show();
                            picker.hide();
                            waitFor(() -> scene.lookup("#dates-new") == null, () -> {
                                check(dates(card).size() == 1, "an empty date was left");
                                view.addToCard(card.id(), "dates:" + dates(card).getFirst().uid());
                                waitFor(() -> scene.lookup(".date-fields") != null, () -> {
                                    weekly(view, scene, card, day, folder);
                                    waitFor(() -> true, () -> ending(view, scene, card, folder), done, "");
                                    waitFor(() -> scene.lookup("#repeat-until") != null, () -> {
                                        view.applyCss();
                                        view.layout();
                                        write(scene.getRoot().lookup(".card-editor").snapshot(null, null), folder.resolve("datas-termina-em.png"));
                                        done.complete(null);
                                    }, done, "no end day");
                                }, done, "the date did not open: " + scene.getRoot().lookupAll(".card-editor").size());
                            }, done, "the calendar did not close");
                        }, done, "no calendar the second time");
                    }, done, "the name did not take the keyboard");
                }, done, "no calendar for the day");
            });
        }
    }

    /** Toda semana: the date's weekday comes marked; a click turns a day on or off, never the last. */
    @SuppressWarnings("unchecked")
    private static void weekly(MainView view, Scene scene, Card card, LocalDate day, Path folder) throws IOException {
        ComboBox<Object> frequency = (ComboBox<Object>) scene.getRoot().lookupAll(".combo-box").stream()
                .filter(n -> n instanceof ComboBox<?> box && box.getItems().stream().anyMatch(i -> i.toString().contains("Toda semana")))
                .findFirst().orElseThrow(() -> new AssertionError("no repetition: " + scene.getRoot().lookupAll(".combo-box").stream().map(n -> ((ComboBox<?>) n).getItems().toString()).toList() + " fields " + scene.getRoot().lookupAll(".date-fields").size()));
        frequency.setValue(frequency.getItems().stream().filter(i -> i.toString().contains("Toda semana")).findFirst().orElseThrow());
        // 10/12/2026 is a Thursday.
        check("FREQ=WEEKLY;BYDAY=TH".equals(dates(card).getFirst().recurrence()), "rule " + dates(card).getFirst().recurrence());
        check(toggle(scene, 4).isSelected() && !toggle(scene, 1).isSelected(), "the date's weekday is not marked");
        toggle(scene, 1).fire();
        check("FREQ=WEEKLY;BYDAY=MO,TH".equals(dates(card).getFirst().recurrence()), "rule " + dates(card).getFirst().recurrence());
        check(toggle(scene, 1).isSelected(), "Monday does not show on");
        toggle(scene, 4).fire();
        check("FREQ=WEEKLY;BYDAY=MO".equals(dates(card).getFirst().recurrence()), "rule " + dates(card).getFirst().recurrence());
        toggle(scene, 1).fire();
        check("FREQ=WEEKLY;BYDAY=MO".equals(dates(card).getFirst().recurrence()), "the last day was taken away");
        check(toggle(scene, 1).isSelected(), "the last day shows off");
        toggle(scene, 3).fire();
    }

    @SuppressWarnings("unchecked")
    private static void ending(MainView view, Scene scene, Card card, Path folder) throws IOException {
        // Termina depois de, then a capture of the section.
        ComboBox<Object> end = (ComboBox<Object>) scene.getRoot().lookupAll(".combo-box").stream()
                .filter(n -> n instanceof ComboBox<?> box && box.getItems().stream().anyMatch(i -> i.toString().contains("Termina")))
                .findFirst().orElseThrow();
        end.getSelectionModel().select(1);
        check(dates(card).getFirst().recurrence().contains("COUNT=10"), "rule " + dates(card).getFirst().recurrence() + " editors " + scene.getRoot().lookupAll(".card-editor").size() + " ends " + scene.getRoot().lookupAll(".combo-box").stream().map(n -> String.valueOf(((ComboBox<?>) n).getValue())).toList());
        view.applyCss();
        view.layout();
        Node editor = scene.getRoot().lookup(".card-editor");
        write(editor.snapshot(null, null), folder.resolve("datas-toda-semana.png"));
        check(scene.lookup("#repeat-count") != null, "no count");
        end = (ComboBox<Object>) scene.getRoot().lookupAll(".combo-box").stream().filter(n -> n instanceof ComboBox<?> box && box.getItems().size() == 3 && box.getItems().get(2).toString().equals("Termina em")).findFirst().orElseThrow();
        end.getSelectionModel().select(2);
        view.applyCss();
        view.layout();
    }

    private static ToggleButton toggle(Scene scene, int weekday) {
        return (ToggleButton) scene.lookup("#weekday-" + weekday);
    }

    private static List<DateProperty> dates(Card card) {
        return card.properties().stream().filter(DateProperty.class::isInstance).map(DateProperty.class::cast).toList();
    }

    private interface Body {
        void run(MainView view, Scene scene, CompletableFuture<Void> done) throws Exception;
    }

    private static void run(Vault vault, Body body) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        Platform.runLater(() -> {
            try {
                MainView view = new MainView(vault);
                Scene scene = new Scene(view, 1300, 900);
                scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                javafx.stage.Stage stage = new javafx.stage.Stage();
                stage.setScene(scene);
                stage.show();
                done.whenComplete((ok, error) -> Platform.runLater(stage::close));
                body.run(view, scene, done);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(60, TimeUnit.SECONDS);
    }

    private static boolean focused(Scene scene, String id) {
        Node owner = scene.getFocusOwner();
        return owner != null && id.equals(owner.getId());
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    private interface Step {
        void run() throws Exception;
    }

    private static void waitFor(BooleanSupplier ready, Step then, CompletableFuture<Void> done, String failure) {
        new javafx.animation.AnimationTimer() {
            private final long start = System.nanoTime();

            @Override
            public void handle(long now) {
                if (ready.getAsBoolean()) {
                    stop();
                    try {
                        then.run();
                    } catch (Throwable e) {
                        done.completeExceptionally(e);
                    }
                } else if (now - start > 5_000_000_000L) {
                    stop();
                    done.completeExceptionally(new AssertionError(failure));
                }
            }
        }.start();
    }

    private static void write(WritableImage image, Path file) throws IOException {
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        BufferedImage output = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        PixelReader reader = image.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                output.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        ImageIO.write(output, "png", file.toFile());
    }
}
