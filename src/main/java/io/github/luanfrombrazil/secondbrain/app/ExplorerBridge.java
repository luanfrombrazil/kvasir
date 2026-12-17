package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.card.Card;
import io.github.luanfrombrazil.secondbrain.card.CardShape;
import io.github.luanfrombrazil.secondbrain.explorer.ExplorerView.Item;
import io.github.luanfrombrazil.secondbrain.track.Track;
import javafx.scene.paint.Color;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The rows of the Explorador (D-113), read from the folders of the vault: each track's folder,
 * with its notes shown as the cards they are, a card's inner graph inside it, the other folders
 * and the files, with when each changed and the size of the files. LaTeX's own leftovers stay out.
 */
final class ExplorerBridge {

    /** What a row stands for: a {@link Track}, a {@link Card} or a {@link Path}. */
    record Rows(List<Item> items, Map<String, Object> refs) {
    }

    private static final Set<String> LEFTOVERS = Set.of("aux", "log", "fls", "fdb_latexmk", "out", "toc", "gz",
            "bbl", "blg", "bcf", "xml", "nav", "snm", "vrb");
    private static final Set<String> PICTURES = Set.of("png", "jpg", "jpeg", "gif", "svg", "webp", "bmp");

    private ExplorerBridge() {
    }

    static Rows build(Path root, List<Track> tracks) {
        return build(root, tracks, null);
    }

    /** With the Biblioteca last, when there is one: its folders and books, as files. */
    static Rows build(Path root, List<Track> tracks, Path library) {
        Map<String, Object> refs = new HashMap<>();
        List<Item> items = new ArrayList<>();
        for (Track track : tracks) {
            Map<String, Card> notes = new HashMap<>();
            collect(track.cards(), notes);
            Path folder = root.resolve(track.folder());
            String id = "track:" + track.id();
            refs.put(id, track);
            items.add(new Item(id, track.name(), "layers", Color.web(track.color()), "Trilha", modified(folder), null,
                    list(root, folder, track, notes, refs)));
        }
        if (library != null && Files.isDirectory(library)) {
            refs.put("library", library);
            items.add(new Item("library", "Biblioteca", "book", null, "Biblioteca", modified(library), null,
                    list(library, library, null, Map.of(), refs)));
        }
        return new Rows(items, refs);
    }

    private static void collect(List<Card> cards, Map<String, Card> into) {
        for (Card card : cards) {
            if (card.notePath() != null) {
                into.put(slashes(card.notePath()), card);
            }
            collect(card.innerCards(), into);
        }
    }

    private static List<Item> list(Path root, Path folder, Track track, Map<String, Card> notes, Map<String, Object> refs) {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        List<Path> entries;
        try (Stream<Path> stream = Files.list(folder)) {
            entries = stream.filter(p -> !p.getFileName().toString().startsWith("."))
                    .sorted(Comparator.comparing((Path p) -> !Files.isDirectory(p))
                            .thenComparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)))
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
        // A card's inner graph lives in the folder named as its note: it shows inside the card.
        Set<Path> innerFolders = new java.util.HashSet<>();
        List<Item> items = new ArrayList<>();
        List<Item> folders = new ArrayList<>();
        List<Item> files = new ArrayList<>();
        for (Path entry : entries) {
            String name = entry.getFileName().toString();
            String relative = slashes(root.relativize(entry).toString());
            if (!Files.isDirectory(entry) && io.github.luanfrombrazil.secondbrain.note.NoteFormat.isNote(name) && notes.containsKey(relative)) {
                Card card = notes.get(relative);
                Path inner = entry.resolveSibling(io.github.luanfrombrazil.secondbrain.note.NoteFormat.stem(name));
                List<Item> children = Files.isDirectory(inner) ? list(root, inner, track, notes, refs) : List.of();
                if (Files.isDirectory(inner)) {
                    innerFolders.add(inner);
                }
                refs.put(card.id(), card);
                CardShape shape = TrackGraphBridge.shape(track, card);
                items.add(new Item(card.id(), card.title(), shape.icon(), TrackGraphBridge.color(track, card),
                        kind(track, card, shape), modified(entry), null, children));
            }
        }
        for (Path entry : entries) {
            String name = entry.getFileName().toString();
            String relative = slashes(root.relativize(entry).toString());
            if (Files.isDirectory(entry)) {
                if (!innerFolders.contains(entry)) {
                    String id = "dir:" + relative;
                    refs.put(id, entry);
                    folders.add(new Item(id, name, "folder", null, "Pasta", modified(entry), null,
                            list(root, entry, track, notes, refs)));
                }
            } else if (!(io.github.luanfrombrazil.secondbrain.note.NoteFormat.isNote(name) && notes.containsKey(relative)) && !LEFTOVERS.contains(extension(name))) {
                String id = "file:" + relative;
                refs.put(id, entry);
                files.add(new Item(id, name, PICTURES.contains(extension(name)) ? "image" : "file", null,
                        fileKind(name), modified(entry), size(entry), List.of()));
            }
        }
        List<Item> all = new ArrayList<>(folders);
        all.addAll(items);
        all.addAll(files);
        return all;
    }

    /** The type of the card (D-117). */
    private static String kind(Track track, Card card, CardShape shape) {
        return shape.title();
    }

    /** A path written with / on every system, as the vault writes the notes' paths. */
    private static String slashes(String path) {
        return path.replace(java.io.File.separatorChar, '/');
    }

    static String fileKind(String name) {
        String extension = extension(name);
        return extension.isEmpty() ? "Arquivo" : "Arquivo " + extension.toUpperCase(Locale.ROOT);
    }

    private static String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static Instant modified(Path path) {
        try {
            return Files.getLastModifiedTime(path).toInstant();
        } catch (IOException e) {
            return null;
        }
    }

    private static Long size(Path path) {
        try {
            return Files.size(path);
        } catch (IOException e) {
            return null;
        }
    }
}
