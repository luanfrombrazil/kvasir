package io.github.luanfrombrazil.kvasir.calendar;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The bottom edge of a block on the week: only a drag changes the end, a click leaves the date as it is. */
class WeekBlockEdgeTest {

    @Test
    void aClickOnTheEdgeKeepsTheEndAndADragChangesIt() throws Exception {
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
                List<LocalTime> ends = new ArrayList<>();
                List<CalendarEntry> list = List.of(new CalendarEntry("c", "d", "t", "Viagem", Color.web("#3574f0"),
                        today, LocalTime.of(9, 0), false, today));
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

                    @Override
                    public void setDateEnd(String cardId, String dateUid, LocalTime end) {
                        ends.add(end);
                    }
                });
                Scene scene = new Scene(calendar, 1280, 760);
                calendar.setMode(CalendarView.Mode.WEEK);
                for (int i = 0; i < 3; i++) {
                    calendar.applyCss();
                    calendar.layout();
                }
                Node edge = calendar.lookup(".calendar-block-edge");
                Bounds box = edge.localToScene(edge.getLayoutBounds());
                double x = box.getCenterX();
                double y = box.getCenterY();

                mouse(edge, MouseEvent.MOUSE_PRESSED, x, y);
                mouse(edge, MouseEvent.MOUSE_RELEASED, x, y);
                assertEquals(List.of(), ends, "a click is not a drag");

                mouse(edge, MouseEvent.MOUSE_PRESSED, x, y);
                mouse(edge, MouseEvent.MOUSE_DRAGGED, x, y + 44);
                mouse(edge, MouseEvent.MOUSE_RELEASED, x, y + 44);
                assertEquals(List.of(LocalTime.of(11, 0)), ends);
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }

    private static void mouse(Node target, javafx.event.EventType<MouseEvent> type, double sceneX, double sceneY) {
        Event.fireEvent(target, new MouseEvent(type, sceneX, sceneY, sceneX, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, false, false, false, null));
    }
}
