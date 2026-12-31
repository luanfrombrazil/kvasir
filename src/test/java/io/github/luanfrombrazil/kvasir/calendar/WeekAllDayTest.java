package io.github.luanfrombrazil.kvasir.calendar;

import io.github.luanfrombrazil.kvasir.ui.Fonts;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The week: Dia todo above the hours, and the arrow that folds it. Pictures with -Dcapture=true. */
class WeekAllDayTest {

    @Test
    void theArrowFoldsDiaTodo() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                LocalDate today = LocalDate.now();
                List<CalendarEntry> list = new ArrayList<>();
                for (int i = 0; i < 4; i++) {
                    list.add(new CalendarEntry("c" + i, "d" + i, "t", "Estudo · Tema " + i, Color.web("#8e7cc3"),
                            today, null, false, today));
                }
                list.add(new CalendarEntry("x", "y", "t", "Aula", Color.web("#3574f0"), today, LocalTime.of(9, 0),
                        false, today, LocalTime.of(10, 30), today));
                CalendarView calendar = new CalendarView();
                calendar.setSource(new CalendarSource() {
                    @Override
                    public List<CalendarEntry> entries(LocalDate from, LocalDate to) {
                        return list;
                    }

                    @Override
                    public List<TrackCalendar> tracks() {
                        return List.of();
                    }

                    @Override
                    public List<Undated> undated() {
                        return List.of();
                    }

                    @Override
                    public void trackShown(String trackId, boolean shown) {
                    }

                    @Override
                    public void moveDate(String cardId, String dateUid, LocalDate from, LocalDate to) {
                    }

                    @Override
                    public void setDateTime(String cardId, String dateUid, LocalTime time) {
                    }

                    @Override
                    public void addDate(String cardId, LocalDate day, LocalTime time) {
                    }

                    @Override
                    public void createCard(String title, LocalDate day, LocalTime time) {
                    }

                    @Override
                    public void openCard(String cardId) {
                    }
                });
                Fonts.load();
                Scene scene = new Scene(calendar, 1280, 760);
                scene.getStylesheets().add(getClass().getResource(
                        "/io/github/luanfrombrazil/kvasir/app/kvasir.css").toExternalForm());
                calendar.setMode(CalendarView.Mode.WEEK);
                layout(calendar);
                assertTrue(visibleAllDay(calendar) == 7, "the band of every day");
                capture(scene, "week-all-day.png");
                Button fold = (Button) calendar.lookup(".calendar-fold");
                fold.fire();
                layout(calendar);
                assertEquals(0, visibleAllDay(calendar), "folded");
                capture(scene, "week-all-day-folded.png");
                ((Button) calendar.lookup(".calendar-fold")).fire();
                layout(calendar);
                assertEquals(7, visibleAllDay(calendar));
                // The line of the time now, on today only, at its height in the hours.
                assertEquals(1, calendar.lookupAll(".calendar-now-line").size());
                LocalTime now = CalendarSettings.now().toLocalTime();
                double y = calendar.lookup(".calendar-now-line").getLayoutY() + 1;
                assertEquals((now.getHour() * 60 + now.getMinute()) / 60.0 * 44, y, 44 / 60.0 * 2);
                calendar.setMode(CalendarView.Mode.DAY);
                layout(calendar);
                assertEquals(1, calendar.lookupAll(".calendar-now-line").size());
                // In the accent of the theme, and gone once Linha da hora atual is off.
                Region line = (Region) calendar.lookup(".calendar-now-line");
                assertEquals(Palette.ACCENT, line.getBackground().getFills().getFirst().getFill());
                CalendarSettings before = CalendarSettings.current();
                try {
                    CalendarSettings.set(before.withNowLine(false));
                    calendar.refresh();
                    layout(calendar);
                    assertEquals(0, calendar.lookupAll(".calendar-now-line").size(), "day");
                    calendar.setMode(CalendarView.Mode.WEEK);
                    layout(calendar);
                    assertEquals(0, calendar.lookupAll(".calendar-now-line").size(), "week");
                } finally {
                    CalendarSettings.set(before);
                }
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }

    private static long visibleAllDay(Node root) {
        return root.lookupAll(".calendar-all-day").stream().filter(Node::isVisible).count();
    }

    private static void layout(javafx.scene.Parent root) {
        for (int i = 0; i < 3; i++) {
            root.applyCss();
            root.layout();
        }
    }

    private static void capture(Scene scene, String name) throws Exception {
        if (!Boolean.getBoolean("capture")) {
            return;
        }
        Path folder = Path.of("target", "captures");
        Files.createDirectories(folder);
        javafx.scene.image.WritableImage image = scene.snapshot(null);
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        java.awt.image.BufferedImage output = new java.awt.image.BufferedImage(w, h,
                java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                output.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
        }
        ImageIO.write(output, "png", folder.resolve(name).toFile());
    }
}
