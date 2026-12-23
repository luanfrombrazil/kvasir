package io.github.luanfrombrazil.kvasir.vault;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.card.NoteColor;
import io.github.luanfrombrazil.kvasir.card.NoteTape;
import io.github.luanfrombrazil.kvasir.note.NoteDocument;
import io.github.luanfrombrazil.kvasir.note.NoteFormat;
import io.github.luanfrombrazil.kvasir.property.ProgressProperty;
import io.github.luanfrombrazil.kvasir.property.Properties;
import io.github.luanfrombrazil.kvasir.property.Property;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.property.TasksProperty;
import io.github.luanfrombrazil.kvasir.track.Selection;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * The folder with everything the user keeps. Notes stay as plain files; all the rest lives in
 * .kvasir/, one small YAML file per card, each with a version for future migrations.
 */
public final class Vault implements AutoCloseable {

    /** 2: each track keeps its own data in its folder, in .properties (16/12/2026). */
    private static final int VERSION = 2;
    private static final String APP_FOLDER = ".kvasir";
    /** The hidden folder in each track's folder with the track, its cards and its decks. */
    public static final String PROPERTIES = ".properties";
    private static final String TRACK_FILE = "track.yaml";
    private static final String BIB_FILE = "track.bib";
    /** Where the data from before version 2 is kept, copied once before it moves. */
    private static final String MIGRATED = "migrated-v1";
    private static final String SETTINGS_FILE = "settings.yaml";

    private final Path root;
    private final FileChannel lockChannel;
    private final FileLock lock;
    private final List<Track> tracks = new ArrayList<>();
    private final Map<String, FileElement> elements = new HashMap<>();
    /** Where each card's file is on disk, so that a card moved to another track leaves no copy. */
    private final Map<String, Path> cardFiles = new HashMap<>();
    /** Draws the tape of each new card (D-82). */
    private final Random tapes = new Random();

    private Vault(Path root, FileChannel lockChannel, FileLock lock) {
        this.root = root;
        this.lockChannel = lockChannel;
        this.lock = lock;
    }

    /** Opens a folder as a vault, creating .kvasir/ if needed. Only one window per vault (D-63). */
    public static Vault open(Path root) throws IOException {
        Path app = root.resolve(APP_FOLDER);
        migrateName(root);
        Files.createDirectories(app);
        FileChannel channel = FileChannel.open(app.resolve("lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        FileLock lock;
        try {
            lock = channel.tryLock();
        } catch (OverlappingFileLockException e) {
            lock = null;
        }
        if (lock == null) {
            channel.close();
            throw new VaultInUseException(root);
        }
        Vault vault = new Vault(root, channel, lock);
        vault.load();
        return vault;
    }

    /** The folder of the app from before the name Kvasir (18/12/2026). */
    static final String OLD_APP_FOLDER = ".secondbrain";

    /**
     * A vault of the time the app was SecondBrain: its .secondbrain/ becomes .kvasir/, with all it
     * holds, the first time it is opened. Nothing is copied, so nothing is left behind twice.
     */
    static void migrateName(Path root) throws IOException {
        Path old = root.resolve(OLD_APP_FOLDER);
        Path app = root.resolve(APP_FOLDER);
        if (Files.isDirectory(old) && !Files.exists(app)) {
            Path stale = old.resolve("lock");
            Files.deleteIfExists(stale);
            Files.move(old, app);
        }
    }

    public Path root() {
        return root;
    }

    public List<Track> tracks() {
        return tracks;
    }

    /** The colors new tracks take in turn; the columns of a selection take the first ones. */
    public static final List<String> TRACK_COLORS = List.of("#4f8fea", "#e7b53c", "#47b26b", "#8f7fd1",
            "#e0524d", "#5cc7bd", "#e8a25c", "#d66ba0");

    /** The id of the inbox in the cards' files, and of the Diário among the tracks. */
    private static final String INBOX = "inbox";
    private static final String DIARY = "diary";
    private static final int CAPTURED_TITLE = 60;
    private final Track inbox = new Track(INBOX, "Caixa de entrada", "#9da0a8", "Caixa de entrada");

    /** The cards with no track yet (D-89): it has no states, and is not in {@link #tracks}. */
    public Track inbox() {
        return inbox;
    }

    /** A card in the inbox with that text: its first line is the title, and all of it goes to the note. */
    public Card capture(String text, java.time.LocalDateTime when) throws IOException {
        String whole = text.strip();
        String title = whole.lines().findFirst().orElse("").replaceAll("[\\\\{}]", "").strip();
        if (title.length() > CAPTURED_TITLE) {
            int space = title.lastIndexOf(' ', CAPTURED_TITLE);
            title = title.substring(0, space > CAPTURED_TITLE / 2 ? space : CAPTURED_TITLE) + "…";
        }
        Card card = createCard(inbox, null, title);
        card.setCaptured(when.truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
        saveCard(inbox, card, null);
        Files.writeString(notePath(card), NoteDocument.compose(inbox.preamble(), title,
                "\\begin{document}\n\\maketitle\n\n" + TexText.escape(whole) + "\n\n\\end{document}"), StandardCharsets.UTF_8);
        return card;
    }

    /** The note of that day in the Diário (D-90), made now when the day has none. */
    public Card diaryNote(java.time.LocalDate day) throws IOException {
        Track diary = tracks.stream().filter(track -> DIARY.equals(track.id())).findFirst().orElse(null);
        if (diary == null) {
            diary = createTrack(DIARY, "Diário");
        }
        for (Card card : diary.cards()) {
            if (baseName(card).equals(day.toString()) || card.properties().stream().anyMatch(property ->
                    property instanceof io.github.luanfrombrazil.kvasir.property.DateProperty date
                            && date.allDay() && date.name().isEmpty() && date.day().equals(day))) {
                return card;
            }
        }
        Card card = createCard(diary, null, day.format(java.time.format.DateTimeFormatter.ofPattern(
                "d 'de' MMMM 'de' yyyy", java.util.Locale.of("pt", "BR"))), day.toString());
        card.properties().add(io.github.luanfrombrazil.kvasir.property.DateProperty.onDay("", day));
        saveCard(diary, card, null);
        return card;
    }

    /** Creates a track with the default states, and its folder. */
    public Track createTrack(String name) throws IOException {
        return createTrack(UUID.randomUUID().toString(), name);
    }

    private Track createTrack(String id, String name) throws IOException {
        String folder = Slug.unique(name, slug -> Files.exists(root.resolve(slug)));
        Files.createDirectories(root.resolve(folder));
        // Each track is a calendar with its own color, as the Google "Meus calendários" (5.7).
        String color = TRACK_COLORS.get(tracks.size() % TRACK_COLORS.size());
        Track track = new Track(id, name, color, folder);
        track.states().add(new StateOption("blocked", "Bloqueado", "#e5484d", StateOption.Category.BLOCKED));
        track.states().add(new StateOption("available", "Disponível", "#b07d12", StateOption.Category.AVAILABLE));
        track.states().add(new StateOption("in-progress", "Em andamento", "#3574f0", StateOption.Category.IN_PROGRESS));
        track.states().add(new StateOption("done", "Concluído", "#3a8f5c", StateOption.Category.DONE));
        tracks.add(track);
        saveTrack(track);
        return track;
    }

    /**
     * Creates a card and its empty note.
     *
     * @param parent the card whose inner graph receives the new one, or null for the track's root
     */
    public Card createCard(Track track, Card parent, String title) throws IOException {
        return createCard(track, parent, title, title);
    }

    private Card createCard(Track track, Card parent, String title, String fileName) throws IOException {
        return createCard(track, parent, title, fileName, noteFormat(track));
    }

    /** The format of a new card's note: the track's own (Configurações › Trilha › Nota), else the app's default. */
    public static NoteFormat noteFormat(Track track) {
        return track.noteFormat() != null ? NoteFormat.byId(track.noteFormat()) : NoteFormat.preferred();
    }

    /** A card whose note is of this format, whatever the track's default. */
    public Card createCard(Track track, Card parent, String title, NoteFormat format) throws IOException {
        return createCard(track, parent, title, title, format);
    }

    private Card createCard(Track track, Card parent, String title, String fileName, NoteFormat format) throws IOException {
        Path folder = parent == null
                ? root.resolve(track.folder())
                : root.resolve(withoutExtension(parent.notePath()));
        Files.createDirectories(folder);
        String slug = Slug.unique(fileName, s -> noteTaken(folder, s));
        Path note = folder.resolve(slug + format.extension());
        Files.writeString(note, noteTemplate(track, title, format), StandardCharsets.UTF_8);

        Card card = new Card(UUID.randomUUID().toString(), title, root.relativize(note).toString().replace('\\', '/'));
        // Drawn once, so a card that becomes a note keeps the same tape for good.
        card.setTape(NoteTape.draw(tapes), NoteTape.drawAngle(tapes));
        track.firstOption(StateOption.Category.AVAILABLE)
                .ifPresent(option -> card.properties().add(new StateProperty(option.id())));
        // Only the state: tasks, dates, a type and the rest come when the user adds them.
        (parent == null ? track.cards() : parent.innerCards()).add(card);
        saveCard(track, card, parent);
        return card;
    }

    public void saveTrack(Track track) throws IOException {
        if (track == inbox) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("version", VERSION);
        data.put("id", track.id());
        data.put("name", track.name());
        data.put("color", track.color());
        data.put("folder", track.folder());
        data.put("preamble", track.preamble());
        data.put("states", track.states().stream().map(Vault::optionData).toList());
        data.put("selections", track.selections().stream().map(Vault::selectionData).toList());
        Track.Display display = track.display();
        if (!display.equals(Track.Display.NONE)) {
            Map<String, Object> shown = new LinkedHashMap<>();
            if (display.layout() != null) {
                shown.put("layout", display.layout());
            }
            if (display.backdrop() != null) {
                shown.put("backdrop", display.backdrop());
            }
            if (display.connections() != null) {
                shown.put("connections", display.connections());
            }
            if (display.links() != null) {
                shown.put("links", display.links());
            }
            data.put("display", shown);
        }
        if (!track.views().isEmpty()) {
            data.put("views", track.views());
        }
        if (track.noteFormat() != null) {
            data.put("noteFormat", track.noteFormat());
        }
        if (track.aiVisible()) {
            data.put("aiVisible", true);
        }
        YamlFiles.write(trackFile(track), data);
    }

    public void saveCard(Track track, Card card, Card parent) throws IOException {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("version", VERSION);
        data.put("id", card.id());
        data.put("track", track.id());
        if (parent != null) {
            data.put("parent", parent.id());
        }
        data.put("title", card.title());
        data.put("note", storedNote(track, card.notePath()));
        data.put("dependencies", new ArrayList<>(card.dependencies()));
        data.put("links", new ArrayList<>(card.links()));
        if (!card.refusedSections().isEmpty()) {
            data.put("refusedSections", new ArrayList<>(card.refusedSections()));
        }
        if (card.fixedPoint() != null) {
            data.put("fixed", List.of(card.fixedPoint()[0], card.fixedPoint()[1]));
        }
        if (card.shape() != null) {
            data.put("shape", card.shape().key());
        }
        if (card.noteColor() != null) {
            data.put("noteColor", card.noteColor().key());
        }
        if (card.hasStoredTape()) {
            data.put("tape", card.tape().key());
            data.put("tapeAngle", card.tapeAngle());
        }
        if (card.column() != null) {
            data.put("column", card.column());
        }
        if (card.captured() != null) {
            data.put("captured", card.captured().toString());
        }
        List<Map<String, Object>> properties = new ArrayList<>();
        for (Property property : card.properties()) {
            Map<String, Object> entry = new LinkedHashMap<>(property.toData());
            entry.put("kind", property.kind());
            properties.add(entry);
        }
        data.put("properties", properties);
        Path file = cardFile(track, card.id());
        YamlFiles.write(file, data);
        Path before = cardFiles.put(card.id(), file);
        if (before != null && !before.equals(file)) {
            Files.deleteIfExists(before);
        }
    }

    /** The note's path as a card's file keeps it: from the track's folder, so the folder can travel. */
    private String storedNote(Track track, String note) {
        if (note == null || track == inbox) {
            return note;
        }
        return root.resolve(track.folder()).relativize(root.resolve(note)).toString().replace('\\', '/');
    }

    /** The other way: from the track's folder to the vault's root. */
    private String vaultNote(Path trackFolder, String note) {
        return note == null ? null : root.relativize(trackFolder.resolve(note).normalize()).toString().replace('\\', '/');
    }

    /**
     * Removes a card with no inner graph: the note goes to the system trash (D-34).
     *
     * @return the note's content, for undoing
     */
    public byte[] deleteCard(Track track, Card parent, Card card) throws IOException {
        if (!card.innerCards().isEmpty()) {
            throw new IOException("Card has an inner graph: " + card.id());
        }
        Path note = root.resolve(card.notePath());
        byte[] content = Files.exists(note) ? Files.readAllBytes(note) : new byte[0];
        boolean untouched = new String(content, StandardCharsets.UTF_8).equals(noteTemplate(track, card.title(), NoteFormat.of(card.notePath())));
        moveToTrash(note, untouched ? 0 : content.length);
        level(track, parent).remove(card);
        Path file = cardFiles.remove(card.id());
        Files.deleteIfExists(file != null ? file : cardFile(track, card.id()));
        return content;
    }

    /**
     * Takes a whole track out of the vault: its folder, with the notes of all its cards, goes to
     * the system trash (as a card's note does, D-34), and its records and its cards' records go.
     * The files of the Biblioteca stay; only their places in the track are forgotten.
     */
    public void deleteTrack(Track track) throws IOException {
        Path folder = root.resolve(track.folder());
        if (Files.exists(folder)) {
            Trash.move(folder);
        }
        List<Card> all = new ArrayList<>();
        collect(track.cards(), all);
        for (Card card : all) {
            Path file = cardFiles.remove(card.id());
            if (file != null) {
                Files.deleteIfExists(file);
            }
        }
        for (FileElement element : List.copyOf(elements.values())) {
            if (track.id().equals(element.trackId())) {
                forgetFile(element);
            }
        }
        Files.deleteIfExists(trackFile(track));
        tracks.remove(track);
    }

    private static void collect(List<Card> cards, List<Card> into) {
        for (Card card : cards) {
            into.add(card);
            collect(card.innerCards(), into);
        }
    }

    private static String noteTemplate(Track track, String title, NoteFormat format) {
        return format.template(track.preamble(), title);
    }

    /** Whether a note of either format already has this name in the folder. */
    private static boolean noteTaken(Path folder, String slug) {
        return NoteFormat.names(slug).stream().anyMatch(name -> Files.exists(folder.resolve(name)));
    }

    /** Gives an empty note the track's starting text, so that it can compile. */
    public void fillIfEmpty(Track track, Card card) throws IOException {
        Path note = notePath(card);
        if (Files.exists(note) && Files.size(note) == 0) {
            Files.writeString(note, noteTemplate(track, card.title(), NoteFormat.of(card.notePath())), StandardCharsets.UTF_8);
        }
    }

    public Map<String, FileElement> elements() {
        return elements;
    }

    /** Where the file is now, which may not exist any more. */
    public Path location(FileElement element) {
        return element.moved() ? root.resolve(element.path()) : Path.of(element.path());
    }

    /**
     * Adds a file to the vault, linked by the caller to a card.
     *
     * @param move true to move it into the Biblioteca (D-96), false to keep only its path
     */
    public FileElement addFile(Card card, Path file, boolean move) throws IOException {
        // Files never spread through the tracks: a moved file goes to the Biblioteca (D-96).
        return store(file, move, move ? libraryFolder() : null, null, null, null);
    }

    /**
     * Places a file on its own in a graph, where it was dropped.
     *
     * @param parent the card whose inner graph is open, or null for the track's root
     */
    public FileElement placeFile(Track track, Card parent, Path file, boolean move, double[] point) throws IOException {
        return store(file, move, move ? libraryFolder() : null, track.id(), parent == null ? null : parent.id(), point);
    }

    /** The files placed on their own in this graph. */
    public List<FileElement> placedFiles(Track track, Card parent) {
        String parentId = parent == null ? null : parent.id();
        return elements.values().stream()
                .filter(e -> track.id().equals(e.trackId()) && java.util.Objects.equals(parentId, e.parentId()))
                .sorted(java.util.Comparator.comparing(FileElement::name))
                .toList();
    }

    private FileElement store(Path file, boolean move, Path folder, String trackId, String parentId, double[] point)
            throws IOException {
        String name = file.getFileName().toString();
        String path;
        if (move) {
            Files.createDirectories(folder);
            Path target = folder.resolve(name);
            for (int i = 2; Files.exists(target); i++) {
                int dot = name.lastIndexOf('.');
                target = folder.resolve(dot > 0 ? name.substring(0, dot) + "-" + i + name.substring(dot) : name + "-" + i);
            }
            Files.move(file, target);
            name = target.getFileName().toString();
            file = target;
        }
        // Inside the vault the path is kept relative; an external Biblioteca keeps the whole path.
        boolean inside = file.toAbsolutePath().normalize().startsWith(root.toAbsolutePath().normalize());
        path = move && inside ? root.relativize(file).toString().replace('\\', '/') : file.toAbsolutePath().toString();
        FileElement element = new FileElement(UUID.randomUUID().toString(), name, path, move && inside, trackId, parentId, point);
        saveElement(element);
        return element;
    }

    /** Writes a file's record; also brings back one that was forgotten. */
    public void saveElement(FileElement element) throws IOException {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("version", VERSION);
        data.put("id", element.id());
        data.put("name", element.name());
        data.put("path", element.path());
        data.put("moved", element.moved());
        if (element.placed()) {
            data.put("track", element.trackId());
            if (element.parentId() != null) {
                data.put("parent", element.parentId());
            }
            if (element.point() != null) {
                data.put("point", List.of(element.point()[0], element.point()[1]));
            }
        }
        YamlFiles.write(elementFile(element.id()), data);
        elements.put(element.id(), element);
    }

    /** Stops showing a file; the file itself stays where it is. */
    public void forgetFile(FileElement element) throws IOException {
        Files.deleteIfExists(elementFile(element.id()));
        elements.remove(element.id());
    }

    /** Forgets a file; a moved one goes back to where it came from. */
    public void removeFile(FileElement element, Path originalLocation) throws IOException {
        if (element.moved() && Files.exists(location(element))) {
            Files.move(location(element), originalLocation);
        }
        Files.deleteIfExists(elementFile(element.id()));
        elements.remove(element.id());
    }

    private Path elementFile(String id) {
        return root.resolve(APP_FOLDER).resolve("elements").resolve(id + ".yaml");
    }

    /** A free file name for the note under a new title; the note's own current name counts as free. */
    public String freeNoteName(Card card, String title) {
        Path folder = notePath(card).getParent();
        String current = baseName(card);
        return Slug.unique(title, slug -> !slug.equals(current) && noteTaken(folder, slug));
    }

    /** The note's file name without ".tex" or ".md". */
    public static String baseName(Card card) {
        String path = withoutExtension(card.notePath());
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /**
     * Renames the note's file and, with it, the folder of its inner graph, the inner notes,
     * the files moved there and the cached PDF (D-49).
     */
    public void renameNote(Track track, Card card, String newBase) throws IOException {
        String oldRelative = card.notePath();
        int slash = oldRelative.lastIndexOf('/');
        String newRelative = (slash < 0 ? "" : oldRelative.substring(0, slash + 1)) + newBase + NoteFormat.of(oldRelative).extension();
        if (newRelative.equals(oldRelative)) {
            return;
        }
        String oldBase = baseName(card);
        Files.move(root.resolve(oldRelative), root.resolve(newRelative));
        card.setNotePath(newRelative);

        List<Card> changed = new ArrayList<>(List.of(card));
        String oldFolder = withoutExtension(oldRelative);
        String newFolder = withoutExtension(newRelative);
        if (Files.isDirectory(root.resolve(oldFolder))) {
            Files.move(root.resolve(oldFolder), root.resolve(newFolder));
            renameInside(card.innerCards(), oldFolder + "/", newFolder + "/", changed);
            for (FileElement element : List.copyOf(elements.values())) {
                if (element.moved() && element.path().startsWith(oldFolder + "/")) {
                    saveElement(new FileElement(element.id(), element.name(),
                            newFolder + element.path().substring(oldFolder.length()), true,
                            element.trackId(), element.parentId(), element.point()));
                }
            }
        }
        Path oldPdf = cacheFolder(card).resolve(oldBase + ".pdf");
        if (Files.exists(oldPdf)) {
            Files.move(oldPdf, cacheFolder(card).resolve(newBase + ".pdf"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        saveCards(track, changed);
    }

    private static void renameInside(List<Card> cards, String oldPrefix, String newPrefix, List<Card> changed) {
        for (Card inner : cards) {
            if (inner.notePath().startsWith(oldPrefix)) {
                inner.setNotePath(newPrefix + inner.notePath().substring(oldPrefix.length()));
                changed.add(inner);
            }
            renameInside(inner.innerCards(), oldPrefix, newPrefix, changed);
        }
    }

    /**
     * Rewrites \\nota{from} as \\nota{to} in the notes of the track, so links survive a rename.
     *
     * @param only the notes to look at, or null for all of the track
     * @return the notes that changed
     */
    public List<Path> replaceLinks(Track track, Map<String, String> renames, List<Path> only) throws IOException {
        List<Path> notes = new ArrayList<>();
        if (only == null) {
            collectNotes(track.cards(), notes);
        } else {
            notes.addAll(only);
        }
        List<Path> changed = new ArrayList<>();
        for (Path note : notes) {
            if (!Files.exists(note)) {
                continue;
            }
            String text = Files.readString(note, StandardCharsets.UTF_8);
            String updated = text;
            for (var rename : renames.entrySet()) {
                updated = updated.replace("\\nota{" + rename.getKey() + "}", "\\nota{" + rename.getValue() + "}");
            }
            if (!updated.equals(text)) {
                Files.writeString(note, updated, StandardCharsets.UTF_8);
                changed.add(note);
            }
        }
        return changed;
    }

    private void collectNotes(List<Card> cards, List<Path> notes) {
        for (Card card : cards) {
            notes.add(notePath(card));
            collectNotes(card.innerCards(), notes);
        }
    }

    public Path notePath(Card card) {
        return root.resolve(card.notePath());
    }

    /**
     * The Biblioteca (D-96): one fixed folder inside .kvasir/, never inside a track, so
     * books never spread through the tracks. A .gitignore beside it keeps it out of git.
     */
    public Path libraryFolder() throws IOException {
        Path external = externalLibrary();
        if (external != null) {
            Files.createDirectories(external);
            return external;
        }
        Path app = root.resolve(APP_FOLDER);
        Path library = app.resolve(LIBRARY_FOLDER);
        Files.createDirectories(library);
        Path ignore = app.resolve(".gitignore");
        List<String> lines = Files.exists(ignore) ? Files.readAllLines(ignore) : List.of();
        if (lines.stream().map(String::strip).noneMatch(line -> line.equals(LIBRARY_FOLDER + "/") || line.equals(LIBRARY_FOLDER))) {
            List<String> kept = new ArrayList<>(lines);
            kept.add(LIBRARY_FOLDER + "/");
            Files.write(ignore, kept);
        }
        return library;
    }

    private static final String LIBRARY_FOLDER = "library";
    private static final java.util.Set<String> LIBRARY_FILES = java.util.Set.of("pdf", "epub", "png", "jpg", "jpeg",
            "gif", "svg", "webp", "bmp", "ppt", "pptx", "odp", "doc", "docx", "odt", "djvu", "mobi");

    /**
     * Brings the files that still live inside the tracks into the Biblioteca (D-96): the files
     * moved into the vault before, and the documents and pictures put in a track's folders by
     * hand. A PDF beside a note of the same name (an exported note) stays. The records of the
     * files follow them, so the cards' links keep working, and a path to the file written in a
     * note ({@code \includegraphics{...}}, {@code \href{...}}) is rewritten to the new place.
     *
     * @return how many files were moved
     */
    public int moveFilesToLibrary() throws IOException {
        Path library = libraryFolder();
        Map<Path, Path> moved = new LinkedHashMap<>();
        for (FileElement element : List.copyOf(elements.values())) {
            Path file = location(element).toAbsolutePath().normalize();
            if (!element.moved() || file.startsWith(library.toAbsolutePath().normalize()) || !Files.isRegularFile(file)) {
                continue;
            }
            Path target = intoLibrary(file, library);
            moved.put(file, target);
            boolean inside = target.toAbsolutePath().normalize().startsWith(root.toAbsolutePath().normalize());
            saveElement(new FileElement(element.id(), target.getFileName().toString(),
                    inside ? root.relativize(target).toString().replace('\\', '/') : target.toString(), inside,
                    element.trackId(), element.parentId(), element.point()));
        }
        for (Track track : tracks) {
            Path folder = root.resolve(track.folder());
            if (!Files.isDirectory(folder)) {
                continue;
            }
            List<Path> loose;
            try (Stream<Path> walk = Files.walk(folder)) {
                loose = walk.filter(Files::isRegularFile).filter(this::belongsInLibrary).toList();
            }
            for (Path file : loose) {
                moved.put(file.toAbsolutePath().normalize(), intoLibrary(file, library));
            }
        }
        if (!moved.isEmpty()) {
            rewriteNotePaths(moved);
        }
        return moved.size();
    }

    private boolean belongsInLibrary(Path file) {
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
    private void rewriteNotePaths(Map<Path, Path> moved) throws IOException {
        List<Path> notes = new ArrayList<>();
        for (Track track : tracks) {
            collectNotes(track.cards(), notes);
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
                    changed = changed.replace("{" + old + "}", "{" + relative(folder, entry.getValue()) + "}");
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
    /** The settings key of an external Biblioteca, chosen in the settings; absent for the default one. */
    public static final String EXTERNAL_LIBRARY = "externalLibrary";

    /** The folder outside the vault the user pointed the Biblioteca at, or null for the default. */
    public Path externalLibrary() throws IOException {
        Object value = readSettings().get(EXTERNAL_LIBRARY);
        return value instanceof String text && !text.isBlank() ? Path.of(text) : null;
    }

    /**
     * The last change to the card, in its note or in its properties (start page, 5.1); null
     * when neither file is on disk yet.
     */
    public java.time.Instant lastChanged(Card card) {
        java.time.Instant last = null;
        for (Path file : java.util.stream.Stream.of(cardFiles.get(card.id()), notePath(card)).filter(java.util.Objects::nonNull).toList()) {
            try {
                java.time.Instant time = Files.getLastModifiedTime(file).toInstant();
                if (last == null || time.isAfter(last)) {
                    last = time;
                }
            } catch (IOException missing) {
                // a card whose note or file was not written yet
            }
        }
        return last;
    }

    /** The .bib of a track (D-56), beside the track's own file; it may not exist yet. */
    public Path bibFile(Track track) {
        return dataFolder(track).resolve(BIB_FILE);
    }

    /** Where this card's compiled PDF lives. It only leaves the cache on export (D-53). */
    public Path cacheFolder(Card card) {
        return root.resolve(APP_FOLDER).resolve("cache").resolve(card.id());
    }

    /** A folder of the app's cache in .kvasir/cache/, such as "covers"; it can be deleted at any time. */
    public Path cacheFolder(String name) {
        if (!name.matches("[a-z][a-z0-9-]*")) {
            throw new IllegalArgumentException("Not a cache name: " + name);
        }
        return root.resolve(APP_FOLDER).resolve("cache").resolve(name);
    }

    public Path pdfPath(Card card) {
        String name = NoteFormat.stem(Path.of(card.notePath()).getFileName().toString()) + ".pdf";
        return cacheFolder(card).resolve(name);
    }

    /**
     * Moves a card without an inner graph to the root of another track: the note goes to that
     * track's folder, keeping its name when it is free.
     *
     * @param noteName the file name to use without ".tex" or ".md", or null for the card's own
     */
    public void moveCard(Track from, Card parent, Card card, Track to, String noteName) throws IOException {
        if (!card.innerCards().isEmpty()) {
            throw new IOException("Card has an inner graph: " + card.id());
        }
        Path folder = root.resolve(to.folder());
        Files.createDirectories(folder);
        String wanted = noteName != null ? noteName : baseName(card);
        String slug = Slug.unique(wanted, s -> noteTaken(folder, s));
        Path target = folder.resolve(slug + NoteFormat.of(card.notePath()).extension());
        Path note = root.resolve(card.notePath());
        if (Files.exists(note)) {
            Files.move(note, target);
        }
        level(from, parent).remove(card);
        card.setNotePath(root.relativize(target).toString().replace('\\', '/'));
        to.cards().add(card);
        saveCard(to, card, null);
    }

    /**
     * Moves a card to another level of the same track, such as into the inner graph of another
     * card: its note goes to that level's folder.
     *
     * @param from the card whose inner graph has it now, or null for the root
     * @param to   the card whose inner graph receives it, or null for the root
     */
    public void moveCardWithin(Track track, Card from, Card card, Card to) throws IOException {
        if (!card.innerCards().isEmpty() || card == to) {
            throw new IOException("Card cannot move there: " + card.id());
        }
        Path folder = to == null ? root.resolve(track.folder()) : root.resolve(withoutExtension(to.notePath()));
        Files.createDirectories(folder);
        Path note = root.resolve(card.notePath());
        if (!note.getParent().toAbsolutePath().normalize().equals(folder.toAbsolutePath().normalize())) {
            String slug = Slug.unique(baseName(card), s -> noteTaken(folder, s));
            Path target = folder.resolve(slug + NoteFormat.of(card.notePath()).extension());
            if (Files.exists(note)) {
                Files.move(note, target);
            }
            card.setNotePath(root.relativize(target).toString().replace('\\', '/'));
        }
        level(track, from).remove(card);
        level(track, to).add(card);
        saveCard(track, card, to);
    }

    /** Puts a deleted card back, with its note. */
    public void restoreCard(Track track, Card parent, Card card, byte[] noteContent) throws IOException {
        Path note = root.resolve(card.notePath());
        Files.createDirectories(note.getParent());
        Files.write(note, noteContent);
        level(track, parent).add(card);
        saveCard(track, card, parent);
    }

    /** Saves these cards, wherever they are in the track. */
    public void saveCards(Track track, Collection<Card> cards) throws IOException {
        Map<Card, Card> parents = new HashMap<>();
        collectParents(track.cards(), null, parents);
        for (Card card : cards) {
            saveCard(track, card, parents.get(card));
        }
    }

    public Map<String, Object> readSettings() throws IOException {
        Path file = root.resolve(APP_FOLDER).resolve(SETTINGS_FILE);
        return Files.exists(file) ? YamlFiles.read(file) : Map.of();
    }

    /**
     * A small data file of the app in .kvasir/ (the reading positions, the cache of the
     * Biblioteca...), empty when it does not exist yet.
     *
     * @param name a plain name, such as "reading"; the file is name.yaml
     */
    public Map<String, Object> readData(String name) throws IOException {
        Path file = dataFile(name);
        if (!Files.exists(file)) {
            return Map.of();
        }
        Map<String, Object> data = YamlFiles.read(file);
        return data == null ? Map.of() : data;
    }

    public void saveData(String name, Map<String, Object> data) throws IOException {
        YamlFiles.write(dataFile(name), new LinkedHashMap<>(data));
    }

    private Path dataFile(String name) {
        if (!name.matches("[a-z][a-z0-9-]*(/[a-z0-9][a-z0-9-]*)*")) {
            throw new IllegalArgumentException("Not a data file name: " + name);
        }
        return root.resolve(APP_FOLDER).resolve(name + ".yaml");
    }

    public void saveSettings(Map<String, Object> settings) throws IOException {
        Map<String, Object> data = new LinkedHashMap<>(settings);
        data.put("version", VERSION);
        YamlFiles.write(root.resolve(APP_FOLDER).resolve(SETTINGS_FILE), data);
    }

    private static void collectParents(List<Card> level, Card parent, Map<Card, Card> parents) {
        for (Card card : level) {
            parents.put(card, parent);
            collectParents(card.innerCards(), card, parents);
        }
    }

    private static List<Card> level(Track track, Card parent) {
        return parent == null ? track.cards() : parent.innerCards();
    }

    /** An empty note holds nothing to recover, so it can simply go. */
    private static void moveToTrash(Path note, long size) throws IOException {
        if (!Files.exists(note)) {
            return;
        }
        if (size == 0) {
            Files.delete(note);
            return;
        }
        Trash.move(note);
    }

    /** Asks the app that has this vault open to show its window; it deletes the file when it does. */
    public static Path callOther(Path root) throws IOException {
        Path call = callFile(root);
        Files.createDirectories(call.getParent());
        Files.writeString(call, "");
        return call;
    }

    public boolean calledByOther() {
        try {
            return Files.deleteIfExists(callFile(root));
        } catch (IOException e) {
            return false;
        }
    }

    private static Path callFile(Path root) {
        return root.resolve(APP_FOLDER).resolve("cache").resolve("show-window");
    }

    @Override
    public void close() throws IOException {
        lock.release();
        lockChannel.close();
    }

    /** While loading: the shape of each type of before D-117, by "track/type". */
    private static final ThreadLocal<Map<String, CardShape>> LEGACY_TYPE_SHAPES = ThreadLocal.withInitial(HashMap::new);

    private void load() throws IOException {
        LEGACY_TYPE_SHAPES.get().clear();
        for (Path file : yamlFiles("elements")) {
            Map<String, Object> data = YamlFiles.read(file);
            List<?> point = (List<?>) data.get("point");
            FileElement element = new FileElement((String) data.get("id"), (String) data.get("name"),
                    (String) data.get("path"), Boolean.TRUE.equals(data.get("moved")),
                    (String) data.get("track"), (String) data.get("parent"),
                    point == null ? null : new double[]{((Number) point.get(0)).doubleValue(), ((Number) point.get(1)).doubleValue()});
            elements.put(element.id(), element);
        }
        Map<String, Track> byId = new HashMap<>(Map.of(INBOX, inbox));
        Map<String, Card> cards = new HashMap<>();
        Map<String, Map<String, Object>> cardData = new LinkedHashMap<>();
        // Each track's folder with its .properties.
        try (Stream<Path> folders = Files.list(root)) {
            for (Path folder : folders.filter(Files::isDirectory).sorted().toList()) {
                if (Files.isRegularFile(folder.resolve(PROPERTIES).resolve(TRACK_FILE))) {
                    Track track = readTrackFolder(folder, cards, cardData);
                    tracks.add(track);
                    byId.put(track.id(), track);
                }
            }
        }
        // Before version 2, every track and card was in the root's .kvasir; and the inbox still is.
        List<Track> legacy = new ArrayList<>();
        for (Path file : yamlFiles(root.resolve(APP_FOLDER).resolve("tracks"))) {
            Track track = readTrack(YamlFiles.read(file));
            if (byId.containsKey(track.id())) {
                continue;
            }
            tracks.add(track);
            byId.put(track.id(), track);
            legacy.add(track);
        }
        for (Path file : yamlFiles(root.resolve(APP_FOLDER).resolve("cards"))) {
            Map<String, Object> data = YamlFiles.read(file);
            if (!cards.containsKey((String) data.get("id"))) {
                readInto(data, file, cards, cardData);
            }
        }
        cardData.forEach((id, data) -> {
            Card parent = cards.get((String) data.get("parent"));
            Track track = byId.get((String) data.get("track"));
            if (parent != null) {
                parent.innerCards().add(cards.get(id));
            } else if (track != null) {
                track.cards().add(cards.get(id));
            }
        });
        if (!legacy.isEmpty()) {
            migrate(legacy);
        }
        // D-105: the shape was the type's and is now the card's. A card from before gets the shape
        // its type had, written to its file once. The types themselves are gone (D-117).
        for (var entry : cardData.entrySet()) {
            Card card = cards.get(entry.getKey());
            Track track = byId.get((String) entry.getValue().get("track"));
            if (card.shape() != null || track == null) {
                continue;
            }
            Object type = entry.getValue().get("type");
            card.setShape(LEGACY_TYPE_SHAPES.get().getOrDefault(track.id() + "/" + type, CardShape.TOPIC));
            saveCard(track, card, cards.get((String) entry.getValue().get("parent")));
        }
    }

    /** A track's folder: its file and its cards. The folder is the track's, whatever the file says. */
    private Track readTrackFolder(Path folder, Map<String, Card> cards, Map<String, Map<String, Object>> cardData)
            throws IOException {
        Map<String, Object> data = new LinkedHashMap<>(YamlFiles.read(folder.resolve(PROPERTIES).resolve(TRACK_FILE)));
        data.put("folder", folder.getFileName().toString());
        Track track = readTrack(data);
        for (Path cardFile : yamlFiles(folder.resolve(PROPERTIES).resolve("cards"))) {
            Map<String, Object> card = new LinkedHashMap<>(YamlFiles.read(cardFile));
            card.put("track", track.id());
            card.put("note", vaultNote(folder, (String) card.get("note")));
            readInto(card, cardFile, cards, cardData);
        }
        return track;
    }

    /**
     * The id of the track in a folder with .properties, such as one taken out of a .zip or cloned
     * with git; null when it has none.
     */
    public static String trackId(Path folder) {
        try {
            Object id = YamlFiles.read(folder.resolve(PROPERTIES).resolve(TRACK_FILE)).get("id");
            return id instanceof String text ? text : null;
        } catch (IOException | RuntimeException none) {
            return null;
        }
    }

    /**
     * Brings in a track whose folder, with its .properties, is outside the vault: the folder is
     * moved to the vault's root under a free name. Refused when the vault already has that track or
     * one of its cards.
     */
    public Track importTrack(Path folder) throws IOException {
        String id = trackId(folder);
        if (id == null) {
            throw new IOException("Não é uma trilha do Kvasir");
        }
        if (id.equals(INBOX) || tracks.stream().anyMatch(t -> t.id().equals(id))) {
            throw new IOException("Essa trilha já está no acervo");
        }
        Map<String, Object> data = YamlFiles.read(folder.resolve(PROPERTIES).resolve(TRACK_FILE));
        String name = data.get("name") instanceof String text ? text : folder.getFileName().toString();
        try (Stream<Path> files = Files.list(folder.resolve(PROPERTIES).resolve("cards"))) {
            for (Path file : files.toList()) {
                String cardId = file.getFileName().toString().replaceFirst("\\.yaml$", "");
                if (cardFiles.containsKey(cardId)) {
                    throw new IOException("Essa trilha já está no acervo");
                }
            }
        } catch (java.nio.file.NoSuchFileException noCards) {
            // a track with no card yet
        }
        String free = Slug.unique(name, slug -> Files.exists(root.resolve(slug)));
        Path target = root.resolve(free);
        try {
            Files.move(folder, target);
        } catch (IOException otherDisk) {
            copyTree(folder, target);
        }
        Map<String, Card> cards = new HashMap<>();
        Map<String, Map<String, Object>> cardData = new LinkedHashMap<>();
        Track track = readTrackFolder(target, cards, cardData);
        cardData.forEach((cardId, card) -> {
            Card parent = cards.get((String) card.get("parent"));
            (parent != null ? parent.innerCards() : track.cards()).add(cards.get(cardId));
        });
        tracks.add(track);
        return track;
    }

    /**
     * Reads a track again from its folder, after its files changed outside the app, as when
     * Versões › Baixar brings the versions of another computer. The track takes the place of the
     * one it was; the cards of before are forgotten.
     */
    public Track reloadTrack(Track old) throws IOException {
        int at = tracks.indexOf(old);
        if (at < 0 || old == inbox) {
            throw new IOException("Track not in the vault: " + old.id());
        }
        Path folder = root.resolve(old.folder());
        if (!Files.isRegularFile(folder.resolve(PROPERTIES).resolve(TRACK_FILE))) {
            throw new IOException("A trilha não está mais na pasta: " + folder);
        }
        forgetCards(old.cards());
        Map<String, Card> cards = new HashMap<>();
        Map<String, Map<String, Object>> cardData = new LinkedHashMap<>();
        Track track = readTrackFolder(folder, cards, cardData);
        cardData.forEach((cardId, card) -> {
            Card parent = cards.get((String) card.get("parent"));
            (parent != null ? parent.innerCards() : track.cards()).add(cards.get(cardId));
        });
        tracks.set(at, track);
        return track;
    }

    /** Tracks whose folders appeared in the vault, as those Baixar brings: read and added. */
    public List<Track> readNewTracks() throws IOException {
        List<Track> added = new ArrayList<>();
        try (Stream<Path> folders = Files.list(root)) {
            for (Path folder : folders.filter(Files::isDirectory).sorted().toList()) {
                String id = trackId(folder);
                if (id == null || id.equals(INBOX) || tracks.stream().anyMatch(t -> t.id().equals(id))) {
                    continue;
                }
                Map<String, Card> cards = new HashMap<>();
                Map<String, Map<String, Object>> cardData = new LinkedHashMap<>();
                Track track = readTrackFolder(folder, cards, cardData);
                cardData.forEach((cardId, card) -> {
                    Card parent = cards.get((String) card.get("parent"));
                    (parent != null ? parent.innerCards() : track.cards()).add(cards.get(cardId));
                });
                tracks.add(track);
                added.add(track);
            }
        }
        return added;
    }

    private void forgetCards(List<Card> cards) {
        for (Card card : cards) {
            cardFiles.remove(card.id());
            forgetCards(card.innerCards());
        }
    }

    private void readInto(Map<String, Object> data, Path file, Map<String, Card> cards,
                          Map<String, Map<String, Object>> cardData) {
        Card card = readCard(data);
        cards.put(card.id(), card);
        cardData.put(card.id(), data);
        cardFiles.put(card.id(), file);
    }

    /**
     * Version 1 to 2: each track's file, .bib and cards go from the root's .kvasir to the
     * .properties of its folder. A copy of the root's tracks, cards and decks stays in
     * .kvasir/migrated-v1 first.
     */
    private void migrate(List<Track> legacy) throws IOException {
        Path app = root.resolve(APP_FOLDER);
        Path backup = app.resolve(MIGRATED);
        for (String folder : List.of("tracks", "cards", "decks")) {
            Path from = app.resolve(folder);
            if (Files.isDirectory(from)) {
                copyTree(from, backup.resolve(folder));
            }
        }
        for (Track track : legacy) {
            Files.createDirectories(root.resolve(track.folder()));
            saveTrack(track);
            Path oldBib = app.resolve("tracks").resolve(track.id() + ".bib");
            if (Files.exists(oldBib)) {
                Files.move(oldBib, bibFile(track), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            List<Card> all = new ArrayList<>();
            collect(track.cards(), all);
            Map<Card, Card> parents = new HashMap<>();
            collectParents(track.cards(), null, parents);
            for (Card card : all) {
                saveCard(track, card, parents.get(card));
            }
            Files.deleteIfExists(app.resolve("tracks").resolve(track.id() + ".yaml"));
        }
    }

    private static void copyTree(Path from, Path to) throws IOException {
        try (Stream<Path> files = Files.walk(from)) {
            for (Path file : files.toList()) {
                Path target = to.resolve(from.relativize(file).toString());
                if (Files.isDirectory(file)) {
                    Files.createDirectories(target);
                } else if (!Files.exists(target)) {
                    Files.copy(file, target);
                }
            }
        }
    }

    private List<Path> yamlFiles(String folder) throws IOException {
        return yamlFiles(root.resolve(APP_FOLDER).resolve(folder));
    }

    private static List<Path> yamlFiles(Path directory) throws IOException {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(f -> f.toString().endsWith(".yaml")).sorted().toList();
        }
    }

    @SuppressWarnings("unchecked")
    private static Track readTrack(Map<String, Object> data) {
        Track track = new Track((String) data.get("id"), (String) data.get("name"),
                (String) data.get("color"), (String) data.get("folder"));
        if (data.get("preamble") instanceof String preamble) {
            track.setPreamble(preamble);
        }
        track.setAiVisible(Boolean.TRUE.equals(data.get("aiVisible")));
        track.setNoteFormat(data.get("noteFormat") instanceof String format ? format : null);
        if (data.get("views") instanceof Map<?, ?> views) {
            views.forEach((key, value) -> track.views().put(String.valueOf(key), value));
        }
        if (data.get("display") instanceof Map<?, ?> shown) {
            track.setDisplay(new Track.Display(shown.get("layout") instanceof String layout ? layout : null,
                    shown.get("backdrop") instanceof String backdrop ? backdrop : null,
                    shown.get("connections") instanceof Boolean connections ? connections : null,
                    shown.get("links") instanceof Boolean links ? links : null));
        }
        for (Map<String, Object> state : (List<Map<String, Object>>) data.getOrDefault("states", List.of())) {
            track.states().add(new StateOption((String) state.get("id"), (String) state.get("name"),
                    (String) state.get("color"), StateOption.Category.valueOf((String) state.get("category"))));
        }
        // D-117: the types of the track are gone; only the shape each gave its cards still counts, below.
        for (Map<String, Object> type : (List<Map<String, Object>>) data.getOrDefault("types", List.of())) {
            if (type.get("id") instanceof String id && type.get("shape") != null) {
                LEGACY_TYPE_SHAPES.get().put(track.id() + "/" + id, CardShape.fromKey(type.get("shape")));
            }
        }
        for (Map<String, Object> selection : (List<Map<String, Object>>) data.getOrDefault("selections", List.of())) {
            List<Selection.Option> options = new ArrayList<>();
            for (Map<String, Object> option : (List<Map<String, Object>>) selection.get("options")) {
                options.add(new Selection.Option((String) option.get("id"), (String) option.get("name")));
            }
            track.selections().add(new Selection((String) selection.get("id"), (String) selection.get("name"), options));
        }
        return track;
    }

    @SuppressWarnings("unchecked")
    private static Card readCard(Map<String, Object> data) {
        Card card = new Card((String) data.get("id"), (String) data.get("title"), (String) data.get("note"));
        card.dependencies().addAll((List<String>) data.getOrDefault("dependencies", List.of()));
        card.links().addAll((List<String>) data.getOrDefault("links", List.of()));
        card.refusedSections().addAll((List<String>) data.getOrDefault("refusedSections", List.of()));
        if (data.get("shape") != null) {
            card.setShape(CardShape.fromKey(data.get("shape")));
        }
        card.setNoteColor(NoteColor.fromKey(data.get("noteColor")));
        NoteTape tape = NoteTape.fromKey(data.get("tape"));
        if (tape != null) {
            card.setTape(tape, data.get("tapeAngle") instanceof Number angle ? angle.doubleValue() : 0);
        }
        List<Number> fixed = (List<Number>) data.get("fixed");
        if (fixed != null) {
            card.setFixedPoint(new double[]{fixed.get(0).doubleValue(), fixed.get(1).doubleValue()});
        }
        if (data.get("column") instanceof Number column) {
            card.setColumn(column.intValue());
        }
        if (data.get("captured") instanceof String captured) {
            card.setCaptured(java.time.LocalDateTime.parse(captured));
        }
        for (Map<String, Object> entry : (List<Map<String, Object>>) data.getOrDefault("properties", List.of())) {
            Properties.fromData((String) entry.get("kind"), entry).ifPresent(card.properties()::add);
        }
        return card;
    }

    private static Map<String, Object> optionData(StateOption option) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", option.id());
        data.put("name", option.name());
        data.put("color", option.color());
        data.put("category", option.category().name());
        return data;
    }

    private static Map<String, Object> selectionData(Selection selection) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", selection.id());
        data.put("name", selection.name());
        data.put("options", selection.options().stream()
                .map(o -> Map.<String, Object>of("id", o.id(), "name", o.name())).toList());
        return data;
    }

    private static String withoutExtension(String path) {
        int dot = path.lastIndexOf('.');
        return dot < 0 ? path : path.substring(0, dot);
    }

    /** The folder with a track's own data: .properties in its folder; the root's for the inbox. */
    public Path dataFolder(Track track) {
        return track == inbox ? root.resolve(APP_FOLDER) : root.resolve(track.folder()).resolve(PROPERTIES);
    }

    /** The same by the track's id, as a deck knows its track; the root's for none. */
    public static Path dataFolder(Path root, String trackId) {
        if (trackId != null) {
            try (Stream<Path> folders = Files.list(root)) {
                for (Path folder : folders.filter(Files::isDirectory).sorted().toList()) {
                    Path file = folder.resolve(PROPERTIES).resolve(TRACK_FILE);
                    if (Files.isRegularFile(file) && trackId.equals(YamlFiles.read(file).get("id"))) {
                        return file.getParent();
                    }
                }
            } catch (IOException | RuntimeException unreadable) {
                // the root's folder, below
            }
        }
        return root.resolve(APP_FOLDER);
    }

    /** Every folder with data: the root's, then each track's. */
    public static List<Path> dataFolders(Path root) throws IOException {
        List<Path> found = new ArrayList<>(List.of(root.resolve(APP_FOLDER)));
        try (Stream<Path> folders = Files.list(root)) {
            folders.filter(f -> Files.isRegularFile(f.resolve(PROPERTIES).resolve(TRACK_FILE))).sorted()
                    .forEach(f -> found.add(f.resolve(PROPERTIES)));
        }
        return found;
    }

    private Path trackFile(Track track) {
        return dataFolder(track).resolve(TRACK_FILE);
    }

    /** When the card or its note last changed, whichever is later; the start of time when neither is on disk. */
    public java.time.Instant modified(Card card) {
        java.time.Instant latest = java.time.Instant.EPOCH;
        for (Path file : new Path[]{cardFiles.get(card.id()), card.notePath() == null ? null : notePath(card)}) {
            try {
                if (file != null && Files.exists(file)) {
                    java.time.Instant when = Files.getLastModifiedTime(file).toInstant();
                    latest = when.isAfter(latest) ? when : latest;
                }
            } catch (IOException unreadable) {
                // a file that cannot be read counts as never changed
            }
        }
        return latest;
    }

    private Path cardFile(Track track, String id) {
        return dataFolder(track).resolve("cards").resolve(id + ".yaml");
    }
}
