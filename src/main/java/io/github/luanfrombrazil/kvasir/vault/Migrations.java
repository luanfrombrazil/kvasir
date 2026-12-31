package io.github.luanfrombrazil.kvasir.vault;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.card.CardTree;
import io.github.luanfrombrazil.kvasir.track.Track;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Everything the vault does once to bring old data up to date, in one place: when every vault has
 * been opened by this version, each one can go.
 */
final class Migrations {

    /** Where the data from before version 2 is kept, copied once before it moves. */
    private static final String MIGRATED = "migrated-v1";

    private Migrations() {
    }

    /** The folder of the app from before the name Kvasir (18/12/2026). */
    static final String OLD_APP_FOLDER = ".secondbrain";

    /**
     * A vault of the time the app was SecondBrain: its .secondbrain/ becomes .kvasir/, with all it
     * holds, the first time it is opened. Nothing is copied, so nothing is left behind twice.
     */
    static void name(Path root, String appFolder) throws IOException {
        Path old = root.resolve(OLD_APP_FOLDER);
        Path app = root.resolve(appFolder);
        if (Files.isDirectory(old) && !Files.exists(app)) {
            Path stale = old.resolve("lock");
            Files.deleteIfExists(stale);
            Files.move(old, app);
        }
    }

    /**
     * Version 1 to 2: each track's file, .bib and cards go from the root's .kvasir to the
     * .properties of its folder. A copy of the root's tracks, cards and decks stays in
     * .kvasir/migrated-v1 first.
     */
    static void toTrackFolders(Vault vault, List<Track> legacy, Path app) throws IOException {
        Path backup = app.resolve(MIGRATED);
        for (String folder : List.of("tracks", "cards", "decks")) {
            Path from = app.resolve(folder);
            if (Files.isDirectory(from)) {
                Vault.copyTree(from, backup.resolve(folder));
            }
        }
        for (Track track : legacy) {
            Files.createDirectories(vault.root().resolve(track.folder()));
            vault.saveTrack(track);
            Path oldBib = app.resolve("tracks").resolve(track.id() + ".bib");
            if (Files.exists(oldBib)) {
                Files.move(oldBib, vault.bibFile(track), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            Map<Card, Card> parents = new HashMap<>();
            CardTree.walk(track.cards(), (parent, card) -> parents.put(card, parent));
            for (Card card : CardTree.all(track.cards())) {
                vault.saveCard(track, card, parents.get(card));
            }
            Files.deleteIfExists(app.resolve("tracks").resolve(track.id() + ".yaml"));
        }
    }

    /**
     * D-105: the shape was the type's and is now the card's. A card from before gets the shape
     * its type had, written to its file once. The types themselves are gone (D-117).
     */
    static void typeShapes(Vault vault, Vault.CardsRead read, Map<String, Track> byId,
                           Map<String, CardShape> shapes) throws IOException {
        for (var entry : read.data.entrySet()) {
            Card card = read.cards.get(entry.getKey());
            Track track = byId.get((String) entry.getValue().get("track"));
            // One waiting for its broken parent is not written: it would lose the parent.
            if (card.shape() != null || track == null || read.waitsForParent(entry.getKey())) {
                continue;
            }
            Object type = entry.getValue().get("type");
            card.setShape(shapes.getOrDefault(track.id() + "/" + type, CardShape.TOPIC));
            vault.saveCard(track, card, read.cards.get((String) entry.getValue().get("parent")));
        }
    }

    /**
     * Documents found loose in a track. Images are not among them: they are the figures of the
     * notes (\includegraphics{fig}, ![](fig.png), \graphicspath), whose links a move would break.
     */
    private static final Set<String> LIBRARY_FILES = Set.of("pdf", "epub",
            "ppt", "pptx", "odp", "doc", "docx", "odt", "djvu", "mobi");

    /** D-96: the files still inside the tracks go to the Biblioteca (see Vault.moveFilesToLibrary). */
    static int filesToLibrary(Vault vault, Path library) throws IOException {
        Path root = vault.root();
        Map<Path, Path> moved = new LinkedHashMap<>();
        for (FileElement element : List.copyOf(vault.elements().values())) {
            Path file = vault.location(element).toAbsolutePath().normalize();
            if (!element.moved() || file.startsWith(library.toAbsolutePath().normalize()) || !Files.isRegularFile(file)) {
                continue;
            }
            Path target = intoLibrary(file, library);
            moved.put(file, target);
            boolean inside = target.toAbsolutePath().normalize().startsWith(root.toAbsolutePath().normalize());
            vault.saveElement(new FileElement(element.id(), target.getFileName().toString(),
                    inside ? root.relativize(target).toString().replace('\\', '/') : target.toString(), inside,
                    element.trackId(), element.parentId(), element.point()));
        }
        for (Track track : vault.tracks()) {
            Path folder = root.resolve(track.folder());
            if (!Files.isDirectory(folder)) {
                continue;
            }
            List<Path> loose;
            try (Stream<Path> walk = Files.walk(folder)) {
                // Not inside hidden folders (.git, .properties, …): those are not the user's files.
                loose = walk.filter(Files::isRegularFile).filter(file -> !hidden(folder, file))
                        .filter(Migrations::belongsInLibrary).toList();
            }
            for (Path file : loose) {
                moved.put(file.toAbsolutePath().normalize(), intoLibrary(file, library));
            }
        }
        // A book dropped loose in .kvasir/ itself, beside the Biblioteca folder, is not on the shelf.
        Path appFolder = root.resolve(Vault.APP_FOLDER);
        if (Files.isDirectory(appFolder) && !library.toAbsolutePath().normalize().equals(appFolder.toAbsolutePath().normalize())) {
            List<Path> beside;
            try (Stream<Path> list = Files.list(appFolder)) {
                beside = list.filter(Files::isRegularFile).filter(Migrations::belongsInLibrary).toList();
            }
            for (Path file : beside) {
                moved.put(file.toAbsolutePath().normalize(), intoLibrary(file, library));
            }
        }
        if (!moved.isEmpty()) {
            rewriteNotePaths(vault, moved);
        }
        return moved.size();
    }

    private static boolean hidden(Path folder, Path file) {
        for (Path part : folder.relativize(file)) {
            if (part.toString().startsWith(".")) {
                return true;
            }
        }
        return false;
    }

    private static boolean belongsInLibrary(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        if (dot < 0 || name.startsWith(".")) {
            return false;
        }
        String extension = name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
        if (!LIBRARY_FILES.contains(extension)) {
            return false;
        }
        Path base = file.resolveSibling(name.substring(0, dot));
        boolean exportedNote = extension.equals("pdf")
                && (Files.exists(Path.of(base + ".tex")) || Files.exists(Path.of(base + ".md")));
        return !exportedNote;
    }

    /** Moves the file to the Biblioteca under a free name, and gives its new place. */
    private static Path intoLibrary(Path file, Path library) throws IOException {
        String name = file.getFileName().toString();
        Path target = library.resolve(name);
        for (int i = 2; Files.exists(target); i++) {
            int dot = name.lastIndexOf('.');
            target = library.resolve(dot > 0 ? name.substring(0, dot) + "-" + i + name.substring(dot) : name + "-" + i);
        }
        return Files.move(file, target);
    }

    /** In every note, a path in braces to a moved file now points at its place in the Biblioteca. */
    private static void rewriteNotePaths(Vault vault, Map<Path, Path> moved) throws IOException {
        Path root = vault.root();
        List<Path> notes = new ArrayList<>();
        for (Track track : vault.tracks()) {
            CardTree.stream(track.cards()).map(vault::notePath).forEach(notes::add);
        }
        for (Path note : notes) {
            if (!Files.isRegularFile(note)) {
                continue;
            }
            Path folder = note.toAbsolutePath().normalize().getParent();
            String text = Files.readString(note);
            String changed = text;
            for (var entry : moved.entrySet()) {
                for (String old : List.of(relative(folder, entry.getKey()), relative(root.toAbsolutePath().normalize(), entry.getKey()))) {
                    String now = relative(folder, entry.getValue());
                    // LaTeX in braces, Markdown in parentheses or angle brackets.
                    changed = changed.replace("{" + old + "}", "{" + now + "}")
                            .replace("](" + old + ")", "](" + now + ")")
                            .replace("](<" + old + ">)", "](<" + now + ">)");
                }
            }
            if (!changed.equals(text)) {
                Files.writeString(note, changed);
            }
        }
    }

    private static String relative(Path from, Path to) {
        try {
            return from.relativize(to.toAbsolutePath().normalize()).toString().replace('\\', '/');
        } catch (IllegalArgumentException otherDrive) {
            return to.toAbsolutePath().toString().replace('\\', '/');
        }
    }
}
