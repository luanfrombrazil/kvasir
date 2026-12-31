package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.calendar.CalendarEntry;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardTree;
import io.github.luanfrombrazil.kvasir.desk.CaptureBox;
import io.github.luanfrombrazil.kvasir.desk.Desk;
import io.github.luanfrombrazil.kvasir.focus.Focus;
import io.github.luanfrombrazil.kvasir.focus.FocusStore;
import io.github.luanfrombrazil.kvasir.property.AlarmText;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.property.Property;
import io.github.luanfrombrazil.kvasir.property.Recurrence;
import io.github.luanfrombrazil.kvasir.reminder.NoticeBoard;
import io.github.luanfrombrazil.kvasir.reminder.NoticeQueue.Due;
import io.github.luanfrombrazil.kvasir.reminder.NoticeQueue;
import io.github.luanfrombrazil.kvasir.reminder.Reminder;
import io.github.luanfrombrazil.kvasir.reminder.ReminderBox;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.geometry.Side;
import javafx.scene.Parent;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.paint.Color;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Joins the Foco, the reminders and the inbox to the vault and the window (2.3.4). */
final class DayBridge {

    /** What the window does for them. */
    interface Host {
        void ring(double progress, Color color);

        void dialog(Parent box);

        /** Brings the window to the front, even from the tray. */
        void showWindow();

        boolean windowFocused();

        void openCard(String id);

        void moveCard(String id, Track to);

        /** The inbox or a reminder changed. */
        void changed();

        void failed(IOException error);
    }

    /** A reminder in the calendar has this before its id, where a date has its card. */
    static final String REMINDER = "reminder:";
    private static final String REMINDERS = "reminders";
    private static final LocalTime MORNING = LocalTime.of(9, 0);

    private final Vault vault;
    private final Host host;
    private final Focus focus;
    private final NoticeBoard board = new NoticeBoard();
    private final NoticeQueue queue;
    private final List<Reminder> reminders = new ArrayList<>();
    /** The reminders written wrong by hand: written back as they are. */
    private final List<Object> unreadable;
    private Desk desk = Desk.NONE;
    private CaptureBox capture;

    DayBridge(Vault vault, Host host, LocalDateTime now) throws IOException {
        this.vault = vault;
        this.host = host;
        Map<String, Object> saved = vault.readData(REMINDERS);
        Reminder.Read read = Reminder.read(saved.get("reminders"));
        reminders.addAll(read.reminders());
        unreadable = read.unreadable();
        queue = new NoticeQueue(this::due,
                saved.get("checked") instanceof String checked ? LocalDateTime.parse(checked) : null,
                kept(saved.get("held"), false), kept(saved.get("postponed"), true), now);
        focus = new Focus(new FocusStore(new FocusStore.Files() {
            @Override
            public Map<String, Object> read(String name) throws IOException {
                return vault.readData(name);
            }

            @Override
            public void save(String name, Map<String, Object> data) throws IOException {
                vault.saveData(name, data);
            }
        }), new Focus.Host() {
            @Override
            public void ring(double progress, Color color) {
                host.ring(progress, color);
            }

            @Override
            public void sound(boolean focusing) {
                io.github.luanfrombrazil.kvasir.desk.Sounds.play(focusing
                        ? io.github.luanfrombrazil.kvasir.desk.NoticeSettings.Sound.FOCUS
                        : io.github.luanfrombrazil.kvasir.desk.NoticeSettings.Sound.BREAK, desk);
            }

            @Override
            public void released() {
                showDue(queue.tick(io.github.luanfrombrazil.kvasir.calendar.CalendarSettings.now(), false));
            }

            @Override
            public int held() {
                return queue.held();
            }

            @Override
            public void dialog(Parent box) {
                host.dialog(box);
            }

            @Override
            public void failed(IOException error) {
                host.failed(error);
            }
        });
    }

    Focus focus() {
        return focus;
    }

    /** The app's time zone changed in Configurações › Calendário: the notices go by the new one. */
    void zoneChanged(ZoneId from, ZoneId to) {
        queue.zoneChanged(from, to);
        // A loose reminder put off with Adiar comes at the same moment as before.
        for (Reminder reminder : List.copyOf(reminders)) {
            if (!reminder.done() && !reminder.notifyAt().equals(reminder.at())) {
                change(reminder.uid(), r -> r.postponed(NoticeQueue.sameMoment(r.notifyAt(), from, to)));
            }
        }
    }

    NoticeBoard board() {
        return board;
    }

    /** The desk the sounds fall back to. */
    Desk desk() {
        return desk;
    }

    void setDesk(Desk desk) {
        this.desk = desk;
    }

    /** Once a second. */
    void tick(LocalDateTime now) {
        showDue(queue.tick(now, focus.silent()
                && io.github.luanfrombrazil.kvasir.desk.NoticeSettings.current().holdInFocus()));
        focus.tick(now);
    }

    void close() {
        focus.close();
        if (capture != null) {
            capture.stage().hide();
        }
        // Nothing is written for a vault that never had a notice.
        if (!reminders.isEmpty() || hasAlarms()) {
            save();
        }
    }

    private boolean hasAlarms() {
        return vault.tracks().stream().anyMatch(track -> CardTree.stream(track.cards()).anyMatch(card -> card.properties().stream()
                .anyMatch(property -> property instanceof DateProperty date && !date.alarms().isEmpty())));
    }

    private void save() {
        Map<String, Object> data = new LinkedHashMap<>();
        // Not rounded: a notice taken in the last second is not taken again from the vault.
        data.put("checked", queue.checked().toString());
        data.put("held", queue.heldNotices().stream().map(Due::toData).toList());
        data.put("postponed", queue.postponedNotices().stream().map(Due::toData).toList());
        List<Object> all = new ArrayList<>(reminders.stream().map(Reminder::toData).toList());
        all.addAll(unreadable);
        data.put("reminders", all);
        try {
            vault.saveData(REMINDERS, data);
        } catch (IOException e) {
            host.failed(e);
        }
    }

    // Notices

    private List<Due> due(LocalDateTime after, LocalDateTime upTo) {
        List<Due> due = new ArrayList<>();
        for (Reminder reminder : reminders) {
            if (!reminder.done() && reminder.notifyAt().isAfter(after) && !reminder.notifyAt().isAfter(upTo)) {
                due.add(new Due(null, reminder.uid(), reminder.text(), "Lembrete", null, reminder.at(), false,
                        reminder.notifyAt()));
            }
        }
        for (Track track : vault.tracks()) {
            collect(track, track.cards(), after, upTo, due);
        }
        return due;
    }

    /** The notices kept from the last time that still have something to tell. */
    private List<Due> kept(Object data, boolean postponed) {
        return data instanceof List<?> list
                ? list.stream().flatMap(item -> Due.from(item).stream()).filter(due -> stillDue(due, postponed)).toList()
                : List.of();
    }

    /**
     * Whether a notice kept from the last time still says what the vault says now, which may have
     * changed meanwhile (a git pull, another computer): its reminder not done and at the same
     * times, or a date of its card, not cancelled and starting when the notice says; one held for a
     * focus block also needs the alarm that made it. A date is found by its times and not by its
     * uid, which a date written without one gets anew each time the vault opens. A postponed
     * reminder is never kept here: Adiar moves the reminder itself.
     */
    private boolean stillDue(Due due, boolean postponed) {
        if (due.cardId() == null) {
            return !postponed && reminders.stream().anyMatch(r -> due.uid().equals(r.uid()) && !r.done()
                    && due.start().equals(r.at()) && due.at().equals(r.notifyAt()));
        }
        long minutes = ChronoUnit.MINUTES.between(due.at(), due.start());
        return vault.tracks().stream().flatMap(track -> CardTree.stream(track.cards()))
                .filter(card -> due.cardId().equals(card.id()))
                .flatMap(card -> card.properties().stream())
                .anyMatch(property -> property instanceof DateProperty date && !"CANCELLED".equals(date.status())
                        && startsAt(date, due.start())
                        && (postponed ? !date.alarms().isEmpty() : date.alarms().contains((int) minutes)));
    }

    /** Whether the date, or one of its repetitions, starts at that moment. */
    private static boolean startsAt(DateProperty date, LocalDateTime start) {
        LocalTime time = date.allDay() ? LocalTime.MIDNIGHT : date.time();
        return start.toLocalTime().equals(time)
                && Recurrence.startsTouching(date, start.toLocalDate(), start.toLocalDate()).contains(start.toLocalDate());
    }

    private static void collect(Track track, List<Card> cards, LocalDateTime after, LocalDateTime upTo, List<Due> into) {
        for (Card card : CardTree.all(cards)) {
            for (Property property : card.properties()) {
                if (!(property instanceof DateProperty date) || date.alarms().isEmpty() || "CANCELLED".equals(date.status())) {
                    continue;
                }
                LocalTime time = date.allDay() ? LocalTime.MIDNIGHT : date.time();
                for (int minutes : date.alarms()) {
                    for (LocalDate day : Recurrence.startsTouching(date, after.plusMinutes(minutes).toLocalDate(),
                            upTo.plusMinutes(minutes).toLocalDate())) {
                        LocalDateTime start = day.atTime(time);
                        LocalDateTime at = start.minusMinutes(minutes);
                        if (at.isAfter(after) && !at.isAfter(upTo)) {
                            boolean named = date.name() != null && !date.name().isBlank();
                            into.add(new Due(card.id(), date.uid(), named ? date.name() : card.title(),
                                    named ? card.title() : track.name(), track.color(), start, date.allDay(), at));
                        }
                    }
                }
            }
        }
    }

    private void showDue(List<Due> list) {
        var settings = io.github.luanfrombrazil.kvasir.desk.NoticeSettings.current();
        int postpone = settings.postpone();
        for (Due due : list) {
            if (!settings.enabled()) {
                // Turned off in Configurações: the notice passes without showing.
                continue;
            }
            String key = due.uid();
            Runnable open = due.cardId() != null ? () -> host.openCard(due.cardId()) : () -> openReminder(due.uid());
            NoticeBoard.Action first = due.cardId() != null ? new NoticeBoard.Action("Abrir card", open)
                    : new NoticeBoard.Action("Concluir", () -> change(due.uid(), r -> r.withDone(true)));
            NoticeBoard.Action later = new NoticeBoard.Action("Adiar " + AlarmText.span(postpone), () -> {
                LocalDateTime to = io.github.luanfrombrazil.kvasir.calendar.CalendarSettings.now().plusMinutes(postpone);
                if (due.cardId() != null) {
                    queue.postpone(due, to);
                } else {
                    change(due.uid(), r -> r.postponed(to));
                }
            });
            notice(new NoticeBoard.Notice(key, due.place(), due.title(), when(due, io.github.luanfrombrazil.kvasir.calendar.CalendarSettings.now()),
                    due.color() == null ? null : Color.web(due.color()), List.of(first, later)), open);
        }
        if (!list.isEmpty()) {
            save();
        }
    }

    /** "Hoje, 15:00 · em 10 min" */
    static String when(Due due, LocalDateTime now) {
        long days = ChronoUnit.DAYS.between(now.toLocalDate(), due.start().toLocalDate());
        String day = days == 0 ? "Hoje" : days == 1 ? "Amanhã" : days == -1 ? "Ontem"
                : due.start().format(DateTimeFormatter.ofPattern("dd/MM"));
        if (due.allDay()) {
            return day;
        }
        long minutes = Math.round(ChronoUnit.SECONDS.between(now, due.start()) / 60.0);
        return day + ", " + due.start().toLocalTime().truncatedTo(ChronoUnit.MINUTES)
                + (minutes > 0 ? " · em " + AlarmText.span(minutes) : "");
    }

    /** In the corner of the window, and as a notification of the system when the window is not being used. */
    private void notice(NoticeBoard.Notice notice, Runnable open) {
        var settings = io.github.luanfrombrazil.kvasir.desk.NoticeSettings.current();
        board.show(notice, settings.closeAfter());
        board.toFront();
        if (settings.noticeSound()) {
            io.github.luanfrombrazil.kvasir.desk.Sounds.play(io.github.luanfrombrazil.kvasir.desk.NoticeSettings.Sound.NOTICE,
                    desk);
        }
        if (settings.system() && !host.windowFocused()) {
            desk.notice(notice.title(), notice.place() + " · " + notice.detail(), () -> {
                host.showWindow();
                board.remove(notice.key());
                open.run();
            });
        }
    }

    /** A notice of the app itself, such as the news of the authors, with one button. */
    void appNotice(String key, String place, String title, String detail, String action, Runnable open) {
        notice(new NoticeBoard.Notice(key, place, title, detail, null, List.of(new NoticeBoard.Action(action, open))),
                open);
    }

    // Loose reminders

    void createReminder(String text, LocalDate day, LocalTime time) {
        reminders.add(Reminder.create(text, day.atTime(time == null ? MORNING : time)));
        save();
        host.changed();
    }

    private Optional<Reminder> reminder(String uid) {
        return reminders.stream().filter(r -> r.uid().equals(uid)).findFirst();
    }

    private void change(String uid, java.util.function.UnaryOperator<Reminder> change) {
        reminders.replaceAll(r -> r.uid().equals(uid) ? change.apply(r) : r);
        save();
        host.changed();
    }

    void moveReminder(String uid, LocalDate day, LocalTime time) {
        change(uid, r -> r.moved((day == null ? r.at().toLocalDate() : day).atTime(time == null ? r.at().toLocalTime() : time)));
    }

    void removeReminder(String uid) {
        if (reminders.removeIf(r -> r.uid().equals(uid))) {
            save();
            host.changed();
        }
    }

    void openReminder(String uid) {
        reminder(uid).ifPresent(reminder -> host.dialog(new ReminderBox(reminder, changed -> {
            if (changed == null) {
                reminders.removeIf(r -> r.uid().equals(uid));
                save();
                host.changed();
            } else {
                change(uid, r -> changed);
            }
        }, () -> host.dialog(null))));
    }

    List<CalendarEntry> entries(LocalDate from, LocalDate to) {
        return reminders.stream().filter(r -> !r.at().toLocalDate().isBefore(from) && !r.at().toLocalDate().isAfter(to))
                .map(r -> new CalendarEntry(REMINDER + r.uid(), r.uid(), REMINDERS, r.text(), Palette.TEXT_2,
                        r.at().toLocalDate(), r.at().toLocalTime(), r.done(), r.at().toLocalDate())).toList();
    }

    // Inbox

    /** The floating box, with the text to look over before it is kept. */
    void openCapture(String text, List<String> stylesheets) {
        if (capture == null) {
            capture = new CaptureBox(stylesheets, this::capture);
        }
        capture.open(text);
    }

    CaptureBox captureBox() {
        return capture;
    }

    private void capture(String text) {
        Card card;
        try {
            card = vault.capture(text, io.github.luanfrombrazil.kvasir.calendar.CalendarSettings.now());
        } catch (IOException e) {
            host.failed(e);
            return;
        }
        host.changed();
        Runnable open = () -> host.openCard(card.id());
        NoticeBoard.Action move = new NoticeBoard.Action("Mover para trilha", true, button -> {
            ContextMenu menu = new ContextMenu();
            for (Track track : vault.tracks()) {
                MenuItem item = new MenuItem(track.name());
                item.setOnAction(e -> {
                    board.remove(card.id());
                    host.moveCard(card.id(), track);
                });
                menu.getItems().add(item);
            }
            menu.show(button, Side.TOP, 0, 0);
        });
        notice(new NoticeBoard.Notice(card.id(), vault.inbox().name(), "Nota salva", "“" + card.title() + "”", null,
                List.of(new NoticeBoard.Action("Abrir", open), move)), open);
    }
}
