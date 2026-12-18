package io.github.luanfrombrazil.kvasir.calendar;

import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * In the week, each day's border in the header matches the border of its hours within 1 px, at
 * several widths. Only runs with: mvn test -Dcapture=true -Dtest=WeekAlignmentTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class WeekAlignmentTest {

    @Test
    void theHeaderLinesUpWithTheHours() throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.runLater(() -> {
            try {
                CalendarView calendar = new CalendarView();
                calendar.setSource(new CalendarSource() {
                    @Override
                    public List<CalendarEntry> entries(java.time.LocalDate from, java.time.LocalDate to) {
                        return List.of();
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
                    public void moveDate(String cardId, String dateUid, java.time.LocalDate from, java.time.LocalDate to) {
                    }

                    @Override
                    public void setDateTime(String cardId, String dateUid, java.time.LocalTime time) {
                    }

                    @Override
                    public void addDate(String cardId, java.time.LocalDate day, java.time.LocalTime time) {
                    }

                    @Override
                    public void createCard(String title, java.time.LocalDate day, java.time.LocalTime time) {
                    }

                    @Override
                    public void openCard(String cardId) {
                    }
                });
                Scene scene = new Scene(calendar, 1200, 800);
                scene.getStylesheets().add(getClass().getResource(
                        "/io/github/luanfrombrazil/kvasir/app/kvasir.css").toExternalForm());
                Stage stage = new Stage();
                stage.setScene(scene);
                stage.show();
                calendar.setMode(CalendarView.Mode.WEEK);
                for (double width : new double[]{1200, 937, 1513, 760}) {
                    stage.setWidth(width);
                    for (int i = 0; i < 3; i++) {
                        calendar.applyCss();
                        calendar.layout();
                    }
                    List<Node> days = new ArrayList<>(calendar.lookupAll(".calendar-weekday"));
                    List<Node> hours = new ArrayList<>(calendar.lookupAll(".calendar-scroll .calendar-hour"));
                    if (days.size() != 7) {
                        throw new AssertionError("Expected 7 days, got " + days.size());
                    }
                    for (int d = 0; d < 7; d++) {
                        Region day = (Region) days.get(d).getParent();
                        Region column = (Region) hours.get(d * 24).getParent();
                        Bounds a = day.localToScene(day.getLayoutBounds());
                        Bounds b = column.localToScene(column.getLayoutBounds());
                        if (Math.abs(a.getMinX() - b.getMinX()) > 1 || Math.abs(a.getMaxX() - b.getMaxX()) > 1) {
                            throw new AssertionError("At " + width + ", day " + d + " is at " + a.getMinX() + "–"
                                    + a.getMaxX() + " and its hours at " + b.getMinX() + "–" + b.getMaxX());
                        }
                    }
                }
                stage.close();
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }
}
