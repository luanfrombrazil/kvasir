package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.graph.Edge;
import io.github.luanfrombrazil.kvasir.graph.Graph;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.Point;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.property.ProgressProperty;
import io.github.luanfrombrazil.kvasir.property.SelectionProperty;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.property.TasksProperty;
import io.github.luanfrombrazil.kvasir.property.TextProperty;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Turns one level of a track into what the graph view shows. The graph never sees a Card. */
final class TrackGraphBridge {

    private static final double FULL_WEIGHT = 8;

    record View(Graph graph, Map<String, CardData> cards) {
    }

    /** A file placed on its own in the graph. */
    /** @param thumbnail the first page, cover or picture, or null while there is none */
    record PlacedFile(String id, String name, double[] point, boolean exists, javafx.scene.image.Image thumbnail) {

        PlacedFile(String id, String name, double[] point, boolean exists) {
            this(id, name, point, exists, null);
        }
    }

    /**
     * A deck put in this graph (D-115): its node, with the counts of today, and dashed links to
     * the linked cards of this graph.
     *
     * @param id    the id of the node, {@link #DECK_NODE} and the deck's id
     * @param total how many flashcards it has
     */
    record PlacedDeck(String id, String name, Color color, int fresh, int learning, int review, int total,
                      double[] point, List<String> cards) {
    }

    /** The ids of the deck nodes start with this, so a deck never takes the id of a card. */
    static final String DECK_NODE = "deck:";

    private TrackGraphBridge() {
    }

    /**
     * What the graph needs from the rest of the app, handed to {@link #build} instead of kept in
     * static fields.
     *
     * @param thumbnails   where the thumbnails of the videos are kept: the cache of the open vault; null for none
     * @param pictureReady called when a thumbnail has loaded, so the graph is drawn again
     * @param workFound    whether a work's file is in the Biblioteca; a missing one is drawn as a ghost (D-85)
     * @param related      the automatic Relacionados of each card, from {@link RelatedIndex}; none until it has counted
     * @param cardTitle    the title of any card of the vault, for the related ones of other tracks; null when it is not a card
     */
    record Context(java.nio.file.Path thumbnails, Runnable pictureReady, java.util.function.Predicate<String> workFound,
                   Function<String, List<RelatedCards.Match>> related, Function<String, String> cardTitle) {
        /** No vault around: no thumbnails, every work found, no related cards. */
        static final Context NONE = new Context(null, () -> {
        }, key -> true, id -> List.of(), id -> null);
    }

    /**
     * @param noteText reads a card's note, to find its automatic links; null when the file is missing
     */
    static View build(Track track, List<Card> level, Function<Card, String> noteText) {
        return build(track, level, noteText, List.of());
    }

    /**
     * @param files the files placed on their own in this graph, with a flag telling whether each still exists
     */
    static View build(Track track, List<Card> level, Function<Card, String> noteText, List<PlacedFile> files) {
        return build(track, level, noteText, files, List.of(), Context.NONE);
    }

    /**
     * @param decks the decks put in this graph
     */
    static View build(Track track, List<Card> level, Function<Card, String> noteText, List<PlacedFile> files,
                      List<PlacedDeck> decks, Context context) {
        Map<String, String> byName = linkNames(level);
        Set<String> ids = new HashSet<>();
        level.forEach(card -> ids.add(card.id()));
        files.forEach(file -> ids.add(file.id()));
        List<Node> nodes = new ArrayList<>();
        List<Edge> connections = new ArrayList<>();
        List<Edge> links = new ArrayList<>();
        Map<String, CardData> cards = new LinkedHashMap<>();
        for (PlacedFile file : files) {
            double[] point = file.point();
            nodes.add(new Node(file.id(), null, point == null ? null : new Point(point[0], point[1])));
            cards.put(file.id(), new CardData(file.id(), file.name(), Palette.LINK, 0, 0.3, List.of(), List.of(),
                    false, false, !file.exists(), true, new Look.File(Look.File.extensionOf(file.name()), file.thumbnail())));
        }
        for (PlacedDeck deck : decks) {
            double[] point = deck.point();
            nodes.add(new Node(deck.id(), null, point == null ? null : new Point(point[0], point[1])));
            cards.put(deck.id(), new CardData(deck.id(), deck.name(), deck.color(), 0, 0.5, List.of(), List.of(),
                    false, false, false, true, new Look.Deck(deck.fresh(), deck.learning(), deck.review(), deck.total())));
            deck.cards().stream().filter(ids::contains).forEach(card -> links.add(new Edge(deck.id(), card)));
        }
        for (Card card : level) {
            double[] fixed = card.fixedPoint();
            nodes.add(new Node(card.id(), null, fixed == null ? null : new Point(fixed[0], fixed[1]), card.column()));
            card.dependencies().stream().filter(ids::contains)
                    .forEach(dependency -> connections.add(new Edge(dependency, card.id())));
            card.links().stream().filter(ids::contains)
                    .forEach(link -> links.add(new Edge(card.id(), link)));
            io.github.luanfrombrazil.kvasir.note.NoteFormat.of(card.notePath())
                    .links(java.util.Objects.requireNonNullElse(noteText.apply(card), "")).stream()
                    .map(byName::get)
                    .filter(target -> target != null && !target.equals(card.id()))
                    .forEach(target -> links.add(new Edge(card.id(), target)));
            cards.put(card.id(), data(track, card, noteText, level, context));
        }
        // A link held by both cards, as a taken suggestion is, is one line.
        Set<String> pairs = new HashSet<>();
        links.removeIf(edge -> !pairs.add(edge.source().compareTo(edge.target()) < 0
                ? edge.source() + "\n" + edge.target() : edge.target() + "\n" + edge.source()));
        return new View(new Graph(nodes, connections, links), cards);
    }

    /** Each card can be named by its file name, or by its path when the name is repeated. */
    private static Map<String, String> linkNames(List<Card> level) {
        Map<String, String> names = new java.util.HashMap<>();
        for (Card card : level) {
            String path = io.github.luanfrombrazil.kvasir.note.NoteFormat.stem(card.notePath());
            names.put(path, card.id());
            names.putIfAbsent(path.substring(path.lastIndexOf('/') + 1), card.id());
        }
        return names;
    }

    /**
     * The ghost of a proposed card (M-22): drawn as the real card of its type would be, with its
     * properties and inner graph, in the color of the proposals.
     */
    static CardData proposed(Track track, Card card, String note, List<Card> level, Context context) {
        return ghost(card.id(), track, card, note, level, context, io.github.luanfrombrazil.kvasir.ui.Palette.PROPOSAL);
    }

    /** A ghost of the card under its own node id, in the color of who proposes it: the AI or the author (G-4). */
    static CardData ghost(String id, Track track, Card card, String note, List<Card> level, Context context,
                          javafx.scene.paint.Color color) {
        CardData data = data(track, card, c -> note, level, context);
        return new CardData(id, data.title(), color,
                data.progress(), data.weight(), data.tasks(), data.details(), data.hasInnerGraph(),
                data.showsProgress(), false, false, data.look(), data.headline(), data.about());
    }

    private static CardData data(Track track, Card card, Function<Card, String> noteText, List<Card> level,
                                 Context context) {
        List<CardData.Task> tasks = card.property(TasksProperty.class)
                .map(p -> p.tasks().stream().map(task -> new CardData.Task(task.text(), task.done())).toList())
                .orElse(List.of());
        int done = card.property(TasksProperty.class).map(TasksProperty::doneCount).orElse(0);
        return new CardData(card.id(), card.title(), color(track, card), progress(track, card, tasks.size(), done),
                Math.min(1, (card.properties().size() + card.dependencies().size()) / FULL_WEIGHT),
                tasks, details(track, card, context), !card.innerCards().isEmpty(),
                card.property(ProgressProperty.class).isPresent(), inError(track, card, noteText), false,
                look(track, card, context), tasks.isEmpty() ? headline(card, isDone(track, card), io.github.luanfrombrazil.kvasir.calendar.CalendarSettings.today()) : null,
                about(track, card, noteText, level));
    }

    /**
     * What the expanded forms show besides the properties (D-106): the type, the state, the track,
     * the deadline's weekday and time with its notices, the prerequisites and, for a Nota, its text.
     */
    static io.github.luanfrombrazil.kvasir.graph.view.data.About about(Track track, Card card,
                                                                            Function<Card, String> noteText,
                                                                            List<Card> level) {
        String type = shape(track, card).title();
        String state = card.property(StateProperty.class).flatMap(s -> track.option(s.optionId()))
                .map(StateOption::name).orElse(null);
        Occurrence occurrence = dueOccurrence(card, io.github.luanfrombrazil.kvasir.calendar.CalendarSettings.today());
        java.time.LocalDate due = occurrence == null ? null : occurrence.day();
        DateProperty deadline = occurrence == null ? null : occurrence.date();
        String time = null;
        List<String> reminders = List.of();
        if (deadline != null) {
            String weekday = due.getDayOfWeek().getDisplayName(java.time.format.TextStyle.SHORT, Locale.of("pt", "BR"))
                    .replace(".", "");
            time = deadline.allDay() ? weekday
                    : weekday + " · " + String.format("%02d:%02d", deadline.start().getHour(), deadline.start().getMinute());
            reminders = deadline.alarms().stream()
                    .map(minutes -> io.github.luanfrombrazil.kvasir.property.AlarmText.describe(minutes, deadline.allDay()))
                    .toList();
        }
        Map<String, String> titles = new java.util.HashMap<>();
        level.forEach(c -> titles.put(c.id(), c.title()));
        List<String> prerequisites = card.dependencies().stream().map(titles::get).filter(java.util.Objects::nonNull).toList();
        List<io.github.luanfrombrazil.kvasir.graph.view.data.About.Block> body = shape(track, card) == CardShape.NOTE
                && card.innerCards().isEmpty()
                ? io.github.luanfrombrazil.kvasir.note.NoteFormat.of(card.notePath())
                        == io.github.luanfrombrazil.kvasir.note.NoteFormat.MD
                        ? NoteBody.parseMarkdown(noteText.apply(card)) : NoteBody.parse(noteText.apply(card))
                : List.of();
        return new io.github.luanfrombrazil.kvasir.graph.view.data.About(type, state, track.name(), time, reminders,
                prerequisites, body);
    }

    /** How far ahead a date is worth the card's line: from today to a week from now. */
    static final int DATE_AHEAD = 7;

    /**
     * The one thing a card without tasks shows under its title, the first of: a date that starts or
     * ends within a week, or is going on or late while the card is not done; the first video; the
     * first work of the bibliography. Null when it has none of them, and the card is thin.
     */
    static io.github.luanfrombrazil.kvasir.graph.view.data.Headline headline(Card card, boolean done,
                                                                                java.time.LocalDate today) {
        var date = headlineDate(card, done, today);
        if (date != null) {
            return date;
        }
        var video = card.property(io.github.luanfrombrazil.kvasir.property.VideosProperty.class)
                .flatMap(videos -> videos.videos().stream().findFirst());
        if (video.isPresent()) {
            var v = video.get();
            return new io.github.luanfrombrazil.kvasir.graph.view.data.Headline("play",
                    v.known() ? v.title() : v.url(), v.channel(), false);
        }
        var works = card.property(io.github.luanfrombrazil.kvasir.property.BibliographyProperty.class)
                .map(io.github.luanfrombrazil.kvasir.property.BibliographyProperty::works).orElse(List.of());
        if (!works.isEmpty()) {
            var first = works.stream().filter(w -> w.main()).findFirst().orElse(works.getFirst());
            return new io.github.luanfrombrazil.kvasir.graph.view.data.Headline("book", reference(first),
                    works.size() > 1 ? "+" + (works.size() - 1) : null, false);
        }
        return null;
    }

    private static io.github.luanfrombrazil.kvasir.graph.view.data.Headline headlineDate(Card card, boolean done,
                                                                                             java.time.LocalDate today) {
        java.time.LocalDate horizon = today.plusDays(DATE_AHEAD);
        DateProperty best = null;
        java.time.LocalDate bestStart = null;
        java.time.LocalDate bestEnd = null;
        int bestRank = Integer.MAX_VALUE;
        for (DateProperty date : dates(card)) {
            java.time.LocalDate start = currentStart(date, today);
            java.time.LocalDate end = start.plusDays(java.time.temporal.ChronoUnit.DAYS.between(date.day(), date.lastDay()));
            boolean going = !start.isAfter(today) && !end.isBefore(today);
            boolean late = end.isBefore(today);
            boolean soon = !start.isBefore(today) && !start.isAfter(horizon) || !end.isBefore(today) && !end.isAfter(horizon);
            // Going on comes first, then late, then the soonest ahead.
            int rank;
            if (going && !done) {
                rank = 0;
            } else if (late && !done) {
                rank = 1;
            } else if (soon) {
                rank = 2;
            } else {
                continue;
            }
            if (rank < bestRank || rank == bestRank && (rank == 1 ? end.isAfter(bestEnd) : start.isBefore(bestStart))) {
                best = date;
                bestStart = start;
                bestEnd = end;
                bestRank = rank;
            }
        }
        if (best == null) {
            return null;
        }
        String name = best.name() == null || best.name().isBlank() ? "Data" : best.name();
        java.time.LocalDate start = bestStart;
        java.time.LocalDate end = bestEnd;
        String days = String.format("%02d/%02d", start.getDayOfMonth(), start.getMonthValue())
                + (end.equals(start) ? "" : " – " + String.format("%02d/%02d", end.getDayOfMonth(), end.getMonthValue()));
        String when;
        if (bestRank == 1) {
            long past = java.time.temporal.ChronoUnit.DAYS.between(end, today);
            when = past == 1 ? "atrasada desde ontem" : "atrasada há " + past + " dias";
        } else if (!start.isAfter(today) && !end.equals(start)) {
            when = "em andamento";
        } else {
            long ahead = java.time.temporal.ChronoUnit.DAYS.between(today, start);
            when = ahead == 0 ? "hoje" : ahead == 1 ? "amanhã" : "em " + ahead + " dias";
        }
        return new io.github.luanfrombrazil.kvasir.graph.view.data.Headline("calendar", name + " · " + days, when,
                bestRank == 1);
    }

    /**
     * The start of the time of the date that counts today: its own day or, for a repeating date, the one
     * going on or the next to come, and when the repetition has ended the last one.
     */
    private static java.time.LocalDate currentStart(DateProperty date, java.time.LocalDate today) {
        if (date.recurrence() == null) {
            return date.day();
        }
        var touching = io.github.luanfrombrazil.kvasir.property.Recurrence.startsTouching(date, today, today.plusYears(2));
        if (!touching.isEmpty()) {
            return touching.getFirst();
        }
        var past = io.github.luanfrombrazil.kvasir.property.Recurrence.startsTouching(date, date.day(), today);
        return past.isEmpty() ? date.day() : past.getLast();
    }

    /** "Stewart, 2016": the first author's surname and the year in the file's name, or the title without them. */
    static String reference(io.github.luanfrombrazil.kvasir.property.BibliographyProperty.Work work) {
        String author = null;
        if (work.author() != null && !work.author().isBlank()) {
            String first = work.author().split("(?i)\\s+and\\s+|;|&")[0].trim();
            author = first.contains(",") ? first.substring(0, first.indexOf(',')).trim()
                    : first.substring(first.lastIndexOf(' ') + 1);
        }
        java.util.regex.Matcher year = java.util.regex.Pattern.compile("(?<!\\d)(1[5-9]\\d\\d|20\\d\\d)(?!\\d)")
                .matcher(work.key() + " " + work.title());
        String found = year.find() ? year.group(1) : null;
        if (author == null) {
            return found == null ? work.title() : work.title() + ", " + found;
        }
        return found == null ? author : author + ", " + found;
    }

    /** The card's own shape (D-105), with what only that shape shows. */
    static Look look(Track track, Card card, Context context) {
        // A card that holds other cards is a Módulo, the binder, whatever its shape (D-95, D-105).
        if (!card.innerCards().isEmpty()) {
            return ContainerLook.container(track, card, context);
        }
        return switch (shape(track, card)) {
            // Without tasks to tick, the check finishes it, as on the Vídeo and the Atividade.
            case TOPIC -> card.property(StateProperty.class).isPresent()
                    && card.property(TasksProperty.class).map(t -> t.tasks().isEmpty()).orElse(true)
                    ? new Look.Topic(isDone(track, card)) : Look.TOPIC;
            case CONTAINER -> ContainerLook.container(track, card, context);
            case TASK -> new Look.Task(due(card), isDone(track, card), isDone(track, card)
                    ? card.property(StateProperty.class).map(StateProperty::doneOn).orElse(null) : null);
            case NOTE -> new Look.Note(card.noteColor() == null ? null : Color.web(card.noteColor().hex()),
                    Look.Tape.valueOf(card.tape().name()), card.tapeAngle());
            case VIDEO -> VideoLook.video(track, card, context);
            case PROJECT -> ProjectLook.project(card, java.time.Instant.now());
        };
    }

    /**
     * How the card is drawn: its own shape; a card that never had one takes its type's, as the
     * cards made before D-105 did; with an inner graph it is always a Módulo.
     */
    static CardShape shape(Track track, Card card) {
        if (!card.innerCards().isEmpty()) {
            return CardShape.CONTAINER;
        }
        if (card.shape() != null) {
            return card.shape();
        }
        return CardShape.TOPIC;
    }

    /** What one card holds, line by line: its tasks, then its dates, then its texts. */
    static List<Look.Item> items(Card card) {
        List<Look.Item> items = new ArrayList<>();
        card.property(TasksProperty.class).ifPresent(tasks -> {
            for (int i = 0; i < tasks.tasks().size(); i++) {
                var task = tasks.tasks().get(i);
                items.add(new Look.Item(card.id(), i, task.text(), null, task.done(), null));
            }
        });
        card.properties().stream().filter(DateProperty.class::isInstance).map(DateProperty.class::cast)
                .sorted(java.util.Comparator.comparing(DateProperty::day))
                .forEach(date -> items.add(new Look.Item(card.id(), -1,
                        date.name() == null || date.name().isBlank() ? "Data" : date.name(),
                        io.github.luanfrombrazil.kvasir.property.DateText.describe(date), false, "calendar")));
        card.properties().stream().filter(io.github.luanfrombrazil.kvasir.property.TextProperty.class::isInstance)
                .map(io.github.luanfrombrazil.kvasir.property.TextProperty.class::cast)
                .forEach(text -> items.add(new Look.Item(card.id(), -1, text.value(),
                        isPlainText(text) ? null : text.name(), false, "document")));
        card.property(io.github.luanfrombrazil.kvasir.property.BibliographyProperty.class).ifPresent(works ->
                works.works().forEach(work -> items.add(new Look.Item(card.id(), -1, work.title(), work.author(),
                        false, "book"))));
        card.property(io.github.luanfrombrazil.kvasir.property.VideosProperty.class).ifPresent(videos ->
                videos.videos().forEach(video -> items.add(new Look.Item(card.id(), -1,
                        video.known() ? video.title() : video.url(), VideoLook.videoLine(video), false, "video"))));
        return items;
    }

    /** "Prova 1 · 28/11": the next date of the card itself, for the chip under the title; null for none. */
    static String nextDate(Card card) {
        Occurrence next = next(card, io.github.luanfrombrazil.kvasir.calendar.CalendarSettings.today());
        return next == null ? null : (next.date().name() == null || next.date().name().isBlank() ? "" : next.date().name() + " · ")
                + String.format("%02d/%02d", next.day().getDayOfMonth(), next.day().getMonthValue());
    }

    /** The next date of the card from today on or, when all have passed, the last one. */
    static java.time.LocalDate due(Card card) {
        Occurrence due = dueOccurrence(card, io.github.luanfrombrazil.kvasir.calendar.CalendarSettings.today());
        return due == null ? null : due.day();
    }

    /** A date of the card and a day it happens: its own day, or one of the days a repeating date comes back. */
    record Occurrence(DateProperty date, java.time.LocalDate day) {
    }

    /** The card's first date from that day on; a repeating date counts on the day it comes next. Null for none. */
    static Occurrence next(Card card, java.time.LocalDate today) {
        Occurrence best = null;
        for (DateProperty date : dates(card)) {
            java.time.LocalDate day = date.recurrence() == null ? date.day()
                    : io.github.luanfrombrazil.kvasir.property.Recurrence.startsTouching(date, today, today.plusYears(2))
                    .stream().filter(start -> !start.isBefore(today)).findFirst().orElse(null);
            if (day != null && !day.isBefore(today) && (best == null || day.isBefore(best.day()))) {
                best = new Occurrence(date, day);
            }
        }
        return best;
    }

    /** The next date from that day on or, when all have passed, the last one that happened. */
    private static Occurrence dueOccurrence(Card card, java.time.LocalDate today) {
        Occurrence next = next(card, today);
        if (next != null) {
            return next;
        }
        Occurrence last = null;
        for (DateProperty date : dates(card)) {
            List<java.time.LocalDate> starts = date.recurrence() == null ? List.of()
                    : io.github.luanfrombrazil.kvasir.property.Recurrence.startsTouching(date, date.day(), today);
            java.time.LocalDate day = starts.isEmpty() ? date.day() : starts.getLast();
            if (last == null || day.isAfter(last.day())) {
                last = new Occurrence(date, day);
            }
        }
        return last;
    }

    private static List<DateProperty> dates(Card card) {
        return card.properties().stream().filter(DateProperty.class::isInstance).map(DateProperty.class::cast).toList();
    }

    static boolean isDone(Track track, Card card) {
        return card.property(StateProperty.class).flatMap(state -> track.option(state.optionId()))
                .filter(option -> option.category() == StateOption.Category.DONE).isPresent();
    }

    /** What the expanded card lists besides the tasks: type, state, selections and texts, in the card's order. */
    static List<CardData.Detail> details(Track track, Card card, Context context) {
        // As in the screens: after the tasks, one block per kind, each line with its icon, the
        // value and, below, what it is. The state is the stripe on top, and is not repeated here.
        List<CardData.Detail> details = new ArrayList<>();
        card.properties().stream().filter(DateProperty.class::isInstance).map(DateProperty.class::cast)
                .sorted(java.util.Comparator.comparing(DateProperty::day))
                .forEach(date -> details.add(new CardData.Detail(
                        date.name() == null || date.name().isBlank() ? "Data" : date.name(),
                        io.github.luanfrombrazil.kvasir.property.DateText.describe(date), "Datas", "calendar")));
        for (var property : card.properties()) {
            switch (property) {
                case SelectionProperty selection -> track.selections().stream()
                        .filter(s -> s.id().equals(selection.selectionId())).findFirst()
                        .ifPresent(s -> details.add(new CardData.Detail(s.options().stream()
                                .filter(o -> o.id().equals(selection.optionId())).findFirst()
                                .map(io.github.luanfrombrazil.kvasir.track.Selection.Option::name).orElse("—"),
                                s.name(), "Propriedades", "tag")));
                // The card's free text shows on its own, with no name and no heading; a named text keeps both.
                case TextProperty text -> details.add(isPlainText(text)
                        ? new CardData.Detail(text.value(), null, null, null)
                        : new CardData.Detail(text.value(), text.name(), "Propriedades", "document"));
                case io.github.luanfrombrazil.kvasir.property.VideosProperty videos -> videos.videos().forEach(video ->
                        details.add(new CardData.Detail(video.known() ? video.title() : video.url(), VideoLook.videoLine(video),
                                "Vídeos", "video", VideoLook.thumbnailUri(video, context), video.url())));
                case io.github.luanfrombrazil.kvasir.property.BibliographyProperty works -> works.works().forEach(work -> {
                    boolean found = context.workFound().test(work.key());
                    details.add(new CardData.Detail(work.title(), work.author(), "Bibliografia", "book", null,
                            found ? WORK_LINK + work.key() : null, !found));
                });
                default -> {
                }
            }
        }
        related(card, context).forEach(r -> details.add(new CardData.Detail(r.title(), r.reason(), "Relacionados", "link", null,
                CARD_LINK + r.id())));
        return details;
    }

    /** The link of a related card: a click goes to that card, in its own track if need be. */
    static final String CARD_LINK = io.github.luanfrombrazil.kvasir.graph.view.GraphView.CARD_LINK;

    /** The Relacionados of a card: the ones linked by hand first, then up to three found on their own. */
    record Related(String id, String title, String reason) {
    }

    static List<Related> related(Card card, Context context) {
        List<Related> list = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String id : card.links()) {
            String title = context.cardTitle().apply(id);
            if (title != null && seen.add(id)) {
                list.add(new Related(id, title, "vínculo manual"));
            }
        }
        for (RelatedCards.Match match : context.related().apply(card.id())) {
            String title = context.cardTitle().apply(match.id());
            if (title != null && seen.add(match.id())) {
                list.add(new Related(match.id(), title, match.reason()));
            }
        }
        return list;
    }

    /** The link of a work of the bibliography: a click opens it in the reader, not in the browser. */
    static final String WORK_LINK = "library:";

    /** The free text of the card editor, the one without a name of its own. */
    static boolean isPlainText(TextProperty text) {
        return text.name() == null || text.name().isBlank() || CardEditorPane.TEXT.equals(text.name());
    }

    /** A deleted state option or a note that vanished from the disk (D-61). */
    static boolean inError(Track track, Card card, Function<Card, String> noteText) {
        boolean stateGone = card.property(StateProperty.class)
                .map(state -> track.option(state.optionId()).isEmpty()).orElse(false);
        return stateGone || noteText.apply(card) == null;
    }

    static Color color(Track track, Card card) {
        return card.property(StateProperty.class)
                .map(state -> track.option(state.optionId()).map(o -> Color.web(o.color())).orElse(Palette.LOST_STATE))
                .orElse(Palette.NO_STATE);
    }

    /** Finished tasks plus finished inner cards. Zero for a card without the progress property. */
    static double progress(Track track, Card card, int tasks, int done) {
        if (card.property(ProgressProperty.class).isEmpty()) {
            return 0;
        }
        int innerDone = (int) card.innerCards().stream()
                .filter(inner -> inner.property(StateProperty.class)
                        .flatMap(state -> track.option(state.optionId()))
                        .filter(option -> option.category() == StateOption.Category.DONE).isPresent())
                .count();
        int total = tasks + card.innerCards().size();
        return total == 0 ? 0 : (double) (done + innerDone) / total;
    }
}
