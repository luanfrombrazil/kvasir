package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.calendar.CalendarEntry;
import io.github.luanfrombrazil.kvasir.calendar.CalendarSource;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.filter.Filter;
import io.github.luanfrombrazil.kvasir.track.Track;

import java.util.ArrayList;
import java.util.List;

/** O Calendário (5.10): as datas dos cards e os lembretes no mês e na semana, e o que se faz arrastando e clicando neles. */
final class CalendarController implements CalendarSource {

    private final MainView main;

    CalendarController(MainView main) {
        this.main = main;
    }

    @Override
    public void openCard(String cardId) {
        main.openCard(cardId);
    }

    private java.util.Optional<io.github.luanfrombrazil.kvasir.property.DateProperty> dateOf(Card card, String uid) {
        return card.properties().stream()
                .filter(p -> p instanceof io.github.luanfrombrazil.kvasir.property.DateProperty d && d.uid().equals(uid))
                .map(p -> (io.github.luanfrombrazil.kvasir.property.DateProperty) p).findFirst();
    }

    @Override
    public List<CalendarEntry> entries(java.time.LocalDate from, java.time.LocalDate to) {
        List<CalendarEntry> entries = new ArrayList<>(
                CalendarBridge.entries(main.vault.tracks(), main.hiddenCalendars, calendarFilter(), from, to));
        entries.addAll(main.day.entries(from, to));
        return entries;
    }

    @Override
    public void createReminder(String text, java.time.LocalDate day, java.time.LocalTime time) {
        main.day.createReminder(text, day, time);
    }

    @Override
    public void openToday() {
        main.openTodayNote();
    }

    @Override
    public boolean canCreateCard() {
        return main.editor != null;
    }

    /** The filter of the calendar's view is of the open track, and holds for the cards of all of them. */
    private java.util.function.BiPredicate<Track, Card> calendarFilter() {
        if (main.editor == null) {
            return (track, card) -> true;
        }
        Filter.Group filter = main.views.views(main.CALENDAR).current().filter();
        Track home = main.editor.track();
        return (track, card) -> FilterBridge.accepts(filter, home, track, card, main.aiCards);
    }

    @Override
    public List<CalendarSource.TrackCalendar> tracks() {
        return CalendarBridge.tracks(main.vault.tracks(), main.hiddenCalendars);
    }

    @Override
    public List<CalendarSource.Undated> undated() {
        return main.editor == null ? List.of() : CalendarBridge.undated(main.editor.track(), main.views.filtered(main.CALENDAR));
    }

    @Override
    public void trackShown(String trackId, boolean shown) {
        if (shown) {
            main.hiddenCalendars.remove(trackId);
        } else {
            main.hiddenCalendars.add(trackId);
        }
        main.saveSettings();
        main.calendarView.refresh();
    }

    /** Moves the whole date, or the whole series of a repeating one, by the days dragged. */
    @Override
    public void moveDate(String cardId, String dateUid, java.time.LocalDate from, java.time.LocalDate to) {
        if (cardId.startsWith(DayBridge.REMINDER)) {
            main.day.moveReminder(dateUid, to, null);
            return;
        }
        main.locate(cardId).ifPresent(found -> dateOf(found.card(), dateUid).ifPresent(date -> main.attempt(() -> {
            long days = java.time.temporal.ChronoUnit.DAYS.between(from, to);
            main.editorFor(found.track()).updateDate(found.card(), date.movedTo(date.day().plusDays(days)));
            main.afterEdit();
        })));
    }

    @Override
    public void setDateTime(String cardId, String dateUid, java.time.LocalTime time) {
        if (cardId.startsWith(DayBridge.REMINDER)) {
            main.day.moveReminder(dateUid, null, time);
            return;
        }
        main.locate(cardId).ifPresent(found -> dateOf(found.card(), dateUid)
                .filter(date -> !java.util.Objects.equals(date.time(), time))
                .ifPresent(date -> main.attempt(() -> {
                    main.editorFor(found.track()).updateDate(found.card(), date.withTime(time));
                    main.afterEdit();
                })));
    }

    @Override
    public boolean isCard(String cardId) {
        return !cardId.startsWith(DayBridge.REMINDER);
    }

    @Override
    public void openNote(String cardId) {
        main.home.openCardNote(cardId);
    }

    @Override
    public void showInGraph(String cardId) {
        main.showView("graph");
        main.home.openCardInGraph(cardId);
    }

    @Override
    public void editDate(String cardId, String dateUid) {
        main.addToCard(cardId, "dates:" + dateUid);
    }

    @Override
    public void removeDate(String cardId, String dateUid) {
        if (cardId.startsWith(DayBridge.REMINDER)) {
            main.day.removeReminder(dateUid);
            return;
        }
        main.locate(cardId).ifPresent(found -> main.attempt(() -> {
            main.editorFor(found.track()).removeDate(found.card(), dateUid);
            main.afterEdit();
        }));
    }

    @Override
    public void addDate(String cardId, java.time.LocalDate day, java.time.LocalTime time) {
        Card card = main.cardIn(cardId);
        if (card == null) {
            return;
        }
        main.attempt(() -> {
            main.editor.addDate(card, time == null
                    ? io.github.luanfrombrazil.kvasir.property.DateProperty.onDay("Data", day)
                    : withReminder(io.github.luanfrombrazil.kvasir.property.DateProperty.at("Data", day, time)));
            main.afterEdit();
        });
    }

    /** Duplicar data: the card may be in any track or level. */
    @Override
    public void duplicateDate(String cardId, String dateUid) {
        main.locate(cardId).ifPresent(found -> dateOf(found.card(), dateUid).ifPresent(date -> main.attempt(() -> {
            main.editorFor(found.track()).addDate(found.card(), date.copy());
            main.afterEdit();
        })));
    }

    /** A click and a drag on the week: the card goes to the open level, with a date from one time to the other. */
    @Override
    public void createCard(String title, java.time.LocalDate day, java.time.LocalTime start, java.time.LocalTime end) {
        if (end == null || start == null) {
            createCard(title, day, start);
            return;
        }
        if (main.editor == null) {
            main.status.setText("Crie uma trilha antes de criar cards.");
            return;
        }
        main.attempt(() -> {
            Card card = main.editor.createCard(title, null);
            main.editor.addDate(card, withReminder(io.github.luanfrombrazil.kvasir.property.DateProperty.between("", day,
                    start, end)));
            main.afterEdit();
        });
    }

    @Override
    public void setDateEnd(String cardId, String dateUid, int days, java.time.LocalTime end) {
        if (cardId.startsWith(DayBridge.REMINDER)) {
            main.calendarView.refresh();
            return;
        }
        main.locate(cardId).ifPresent(found -> dateOf(found.card(), dateUid)
                .filter(date -> !java.util.Objects.equals(date.end(), date.withEnd(days, end).end()))
                .ifPresent(date -> main.attempt(() -> {
                    main.editorFor(found.track()).updateDate(found.card(), date.withEnd(days, end));
                    main.afterEdit();
                })));
    }

    /** A double click on the calendar: the card goes to the open level, with a date on that day. */
    @Override
    public void createCard(String title, java.time.LocalDate day, java.time.LocalTime time) {
        if (main.editor == null) {
            main.status.setText("Crie uma trilha antes de criar cards.");
            return;
        }
        main.attempt(() -> {
            Card card = main.editor.createCard(title, null);
            main.editor.addDate(card, time == null
                    ? io.github.luanfrombrazil.kvasir.property.DateProperty.onDay("", day)
                    : withReminder(io.github.luanfrombrazil.kvasir.property.DateProperty.at("", day, time)));
            main.afterEdit();
        });
    }

    /** A new date with a time gets the notice of Configurações › Calendário, when it asks for one. */
    static io.github.luanfrombrazil.kvasir.property.DateProperty withReminder(
            io.github.luanfrombrazil.kvasir.property.DateProperty date) {
        int minutes = io.github.luanfrombrazil.kvasir.calendar.CalendarSettings.current().reminderMinutes();
        return minutes < 0 || date.allDay() ? date : date.withAlarms(List.of(minutes));
    }
}
