package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.card.Card;
import io.github.luanfrombrazil.secondbrain.note.NoteLinks;
import io.github.luanfrombrazil.secondbrain.property.BibliographyProperty;
import io.github.luanfrombrazil.secondbrain.property.SelectionProperty;
import io.github.luanfrombrazil.secondbrain.property.VideosProperty;
import io.github.luanfrombrazil.secondbrain.track.Track;
import javafx.application.Platform;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Keeps the automatic Relacionados of every card of the vault, worked out away from the screen:
 * a change asks for a new count, which runs a moment later in the background, reads only the notes
 * that changed on disk, and reports back only when the result is different.
 */
final class RelatedIndex {

    private static final long DELAY_MS = 400;

    /** What the background needs of a card, copied on the screen's thread so the model is never read elsewhere. */
    record Snapshot(String id, String title, Path note, Set<String> neighbours, Set<String> manual,
                    Map<String, String> noteNames, Set<String> works, Set<String> videos, Set<String> channels,
                    String type, Set<String> selections) {
    }

    private record Read(long modified, String text) {
    }

    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "relacionados");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<Path, Read> notes = new ConcurrentHashMap<>();
    private final Consumer<Runnable> onScreen;
    private ScheduledFuture<?> pending;
    private volatile Map<String, List<RelatedCards.Match>> current = Map.of();
    private Object lastInput;

    RelatedIndex() {
        this(Platform::runLater);
    }

    /** @param onScreen how the result goes back to the screen's thread */
    RelatedIndex(Consumer<Runnable> onScreen) {
        this.onScreen = onScreen;
    }

    /** The last result: each card's automatic Relacionados, the strongest first. */
    Map<String, List<RelatedCards.Match>> current() {
        return current;
    }

    /**
     * Asks for a new count from these tracks; the last call within the delay wins.
     *
     * @param notePath where each card's note is
     * @param changed  told on the screen's thread when the result changed
     */
    synchronized void schedule(List<Track> tracks, Function<Card, Path> notePath, Runnable changed) {
        List<Snapshot> snapshots = snapshots(tracks, notePath);
        if (pending != null) {
            pending.cancel(false);
        }
        pending = worker.schedule(() -> run(snapshots, changed), DELAY_MS, TimeUnit.MILLISECONDS);
    }

    /** Counts now, on this thread: for the tests. */
    Map<String, List<RelatedCards.Match>> computeNow(List<Track> tracks, Function<Card, Path> notePath) {
        run(snapshots(tracks, notePath), () -> {
        });
        return current;
    }

    void close() {
        worker.shutdownNow();
    }

    private void run(List<Snapshot> snapshots, Runnable changed) {
        List<Object> input = new ArrayList<>(snapshots);
        Map<String, String> texts = new HashMap<>();
        for (Snapshot s : snapshots) {
            String text = text(s.note());
            texts.put(s.id(), text);
            input.add(text);
        }
        synchronized (this) {
            if (input.equals(lastInput)) {
                return;
            }
        }
        List<RelatedCards.Doc> docs = new ArrayList<>();
        for (Snapshot s : snapshots) {
            String text = texts.get(s.id());
            Set<String> links = new LinkedHashSet<>(s.manual());
            io.github.luanfrombrazil.secondbrain.note.NoteFormat format = s.note() == null
                    ? io.github.luanfrombrazil.secondbrain.note.NoteFormat.TEX
                    : io.github.luanfrombrazil.secondbrain.note.NoteFormat.of(s.note());
            format.links(text == null ? "" : text).stream().map(s.noteNames()::get).filter(Objects::nonNull)
                    .filter(target -> !target.equals(s.id())).forEach(links::add);
            Set<String> cites = new java.util.HashSet<>(RelatedCards.cites(text));
            if (format == io.github.luanfrombrazil.secondbrain.note.NoteFormat.MD && text != null) {
                cites.addAll(format.cited(text));
            }
            docs.add(new RelatedCards.Doc(s.id(), s.title(), text, s.neighbours(), links, s.manual(), s.works(),
                    cites, s.videos(), s.channels(), s.type(), s.selections()));
        }
        Map<String, List<RelatedCards.Match>> result = Map.copyOf(RelatedCards.compute(docs));
        boolean different;
        synchronized (this) {
            lastInput = input;
            different = !result.equals(current);
            current = result;
        }
        if (different) {
            onScreen.accept(changed);
        }
    }

    /** The note's text, read again only when the file changed. */
    private String text(Path note) {
        if (note == null) {
            return "";
        }
        try {
            long modified = Files.getLastModifiedTime(note).toMillis();
            Read known = notes.get(note);
            if (known != null && known.modified() == modified) {
                return known.text();
            }
            String text = Files.readString(note);
            notes.put(note, new Read(modified, text));
            return text;
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }

    static List<Snapshot> snapshots(List<Track> tracks, Function<Card, Path> notePath) {
        List<Snapshot> all = new ArrayList<>();
        for (Track track : tracks) {
            List<Card> cards = new ArrayList<>();
            collect(track.cards(), cards);
            Map<String, String> names = new HashMap<>();
            for (Card card : cards) {
                String path = io.github.luanfrombrazil.secondbrain.note.NoteFormat.stem(card.notePath());
                names.put(path, card.id());
                names.putIfAbsent(path.substring(path.lastIndexOf('/') + 1), card.id());
            }
            Map<String, Set<String>> neighbours = new HashMap<>();
            for (Card card : cards) {
                neighbours.computeIfAbsent(card.id(), k -> new HashSet<>()).addAll(card.dependencies());
                for (String dependency : card.dependencies()) {
                    neighbours.computeIfAbsent(dependency, k -> new HashSet<>()).add(card.id());
                }
            }
            Map<String, String> frozenNames = Map.copyOf(names);
            for (Card card : cards) {
                Set<String> works = new HashSet<>();
                Set<String> videos = new HashSet<>();
                Set<String> channels = new HashSet<>();
                Set<String> selections = new HashSet<>();
                card.property(BibliographyProperty.class).ifPresent(p -> p.works().forEach(w -> works.add(w.key())));
                card.property(VideosProperty.class).ifPresent(p -> p.videos().forEach(v -> {
                    videos.add(v.url());
                    if (v.channel() != null) {
                        channels.add(v.channel());
                    }
                }));
                card.properties().stream().filter(SelectionProperty.class::isInstance).map(SelectionProperty.class::cast)
                        .filter(s -> s.optionId() != null)
                        .forEach(s -> selections.add(s.selectionId() + ":" + s.optionId()));
                Path note;
                try {
                    note = notePath.apply(card);
                } catch (RuntimeException e) {
                    note = null;
                }
                all.add(new Snapshot(card.id(), card.title(), note,
                        Set.copyOf(neighbours.getOrDefault(card.id(), Set.of())), Set.copyOf(card.links()),
                        frozenNames, Set.copyOf(works), Set.copyOf(videos), Set.copyOf(channels),
                        null, Set.copyOf(selections)));
            }
        }
        return all;
    }

    private static void collect(List<Card> cards, List<Card> into) {
        for (Card card : cards) {
            into.add(card);
            collect(card.innerCards(), into);
        }
    }
}
