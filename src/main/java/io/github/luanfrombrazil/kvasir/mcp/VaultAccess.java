package io.github.luanfrombrazil.kvasir.mcp;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.card.CardTree;
import io.github.luanfrombrazil.kvasir.card.NoteColor;
import io.github.luanfrombrazil.kvasir.dag.Dag;
import io.github.luanfrombrazil.kvasir.deck.Deck;
import io.github.luanfrombrazil.kvasir.deck.Flashcard;
import io.github.luanfrombrazil.kvasir.library.LibraryItem;
import io.github.luanfrombrazil.kvasir.log.Log;
import io.github.luanfrombrazil.kvasir.note.NoteDocument;
import io.github.luanfrombrazil.kvasir.note.NoteFormat;
import io.github.luanfrombrazil.kvasir.note.TectonicCompiler;
import io.github.luanfrombrazil.kvasir.project.GitHub;
import io.github.luanfrombrazil.kvasir.property.Property;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.reader.EpubBook;
import io.github.luanfrombrazil.kvasir.track.Selection;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.video.YouTube;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * The vault as the MCP server sees it. What the app keeps in memory is read on the app's own
 * thread (given as an executor), so a request never sees a card half changed. Reading only goes
 * into the tracks with "Disponível para agentes" on (M-3); the Biblioteca is read whole (M-6).
 */
public final class VaultAccess implements McpAccess {

    /** What the app gives besides the vault: its decks, its Biblioteca, and news of the draft. */
    public interface Host {
        List<Deck> decks();

        Path libraryFolder();

        List<LibraryItem> libraryItems();

        /** The reading data of the Biblioteca, by the document's path in it. */
        Map<String, Object> reading();

        /** The draft changed: the app shows it again. */
        void draftChanged();
    }

    public static final String DRAFT_DATA = "ai/draft";
    private static final int MAX_NOTE_IN_CARD = 20_000;

    private final Vault vault;
    private final Host host;
    private final Executor app;
    private Draft draft;

    public VaultAccess(Vault vault, Host host, Executor app) throws IOException {
        this.vault = vault;
        this.host = host;
        this.app = app;
        this.draft = Draft.of(vault.readData(DRAFT_DATA));
    }

    /** The draft as it is now; only to be used on the app's thread. */
    public Draft currentDraft() {
        return draft;
    }

    /** Keeps the draft after the app changed it (accepted, refused or edited a change). */
    public void saveDraft() throws IOException {
        vault.saveData(DRAFT_DATA, draft.toData());
    }

    // Reading

    @Override
    public List<Map<String, Object>> tracks() {
        return onApp(() -> visible().stream().map(track -> {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("id", track.id());
            data.put("name", track.name());
            data.put("cards", CardTree.count(track.cards()));
            return data;
        }).toList());
    }

    @Override
    public Map<String, Object> track(String trackId) {
        return onApp(() -> {
            Track track = visibleTrack(trackId);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("id", track.id());
            data.put("name", track.name());
            data.put("states", track.states().stream().map(VaultAccess::state).toList());
            List<Map<String, Object>> selections = new ArrayList<>();
            for (Selection selection : track.selections()) {
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("id", selection.id());
                entry.put("name", selection.name());
                entry.put("options", selection.options().stream().map(o -> o.name()).toList());
                selections.add(entry);
            }
            data.put("selections", selections);
            data.put("preamble", track.preamble());
            data.put("cards", tree(track, track.cards()));
            return data;
        });
    }

    private List<Map<String, Object>> tree(Track track, List<Card> level) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Card card : level) {
            Map<String, Object> entry = summary(track, card);
            if (!card.innerCards().isEmpty()) {
                entry.put("innerCards", tree(track, card.innerCards()));
            }
            list.add(entry);
        }
        return list;
    }

    private Map<String, Object> summary(Track track, Card card) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("id", card.id());
        entry.put("title", card.title());
        entry.put("type", card.shape() == null ? "topic" : card.shape().key());
        card.property(StateProperty.class).flatMap(s -> track.option(s.optionId()))
                .ifPresent(option -> entry.put("state", option.name()));
        if (!card.dependencies().isEmpty()) {
            entry.put("dependencies", List.copyOf(card.dependencies()));
        }
        entry.put("noteFormat", card.notePath() == null ? null : NoteFormat.of(card.notePath()).name().toLowerCase(Locale.ROOT));
        return entry;
    }

    @Override
    public Map<String, Object> card(String cardId) {
        return onApp(() -> {
            Found found = visibleCard(cardId);
            Map<String, Object> data = summary(found.track(), found.card());
            data.put("track", found.track().id());
            if (found.parent() != null) {
                data.put("parent", found.parent().id());
            }
            List<Map<String, Object>> properties = new ArrayList<>();
            for (Property property : found.card().properties()) {
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("kind", property.kind());
                entry.putAll(property.toData());
                properties.add(entry);
            }
            data.put("properties", properties);
            data.put("links", List.copyOf(found.card().links()));
            data.put("innerCards", found.card().innerCards().stream().map(c -> summary(found.track(), c)).toList());
            String note = noteText(found.card());
            data.put("note", note.length() > MAX_NOTE_IN_CARD
                    ? note.substring(0, MAX_NOTE_IN_CARD) + "\n… (continua: read_note)" : note);
            return data;
        });
    }

    @Override
    public String note(String cardId) {
        return onApp(() -> noteText(visibleCard(cardId).card()));
    }

    /** What the user edits: the body of a .tex, the whole of a .md. */
    private String noteText(Card card) {
        if (card.notePath() == null) {
            return "";
        }
        Path file = vault.root().resolve(card.notePath());
        try {
            if (!Files.exists(file)) {
                return "";
            }
            String text = Files.readString(file, StandardCharsets.UTF_8);
            return NoteFormat.of(card.notePath()) == NoteFormat.MD ? text : NoteDocument.source(text);
        } catch (IOException e) {
            throw new McpException("Não deu para ler a nota: " + e.getMessage());
        }
    }

    @Override
    public List<Map<String, Object>> search(String query, String trackId) {
        return onApp(() -> {
            List<String> words = List.of(query.toLowerCase(Locale.ROOT).split("\\s+"));
            List<Track> tracks = trackId == null ? visible() : List.of(visibleTrack(trackId));
            List<Map<String, Object>> found = new ArrayList<>();
            for (Track track : tracks) {
                CardTree.walk(track.cards(), (parent, card) -> {
                    if (found.size() >= 50) {
                        return;
                    }
                    String title = card.title().toLowerCase(Locale.ROOT);
                    String note = noteText(card).toLowerCase(Locale.ROOT);
                    if (words.stream().allMatch(w -> title.contains(w) || note.contains(w))) {
                        Map<String, Object> entry = summary(track, card);
                        entry.put("track", track.id());
                        String first = words.getFirst();
                        int at = note.indexOf(first);
                        if (at >= 0) {
                            String original = noteText(card);
                            entry.put("excerpt", original.substring(Math.max(0, at - 80), Math.min(original.length(), at + 160))
                                    .replaceAll("\\s+", " "));
                        }
                        found.add(entry);
                    }
                });
            }
            return found;
        });
    }

    @Override
    public Map<String, Object> progress(String trackId) {
        return onApp(() -> {
            Track track = visibleTrack(trackId);
            Map<String, Object> data = new LinkedHashMap<>();
            Map<String, Integer> byState = new LinkedHashMap<>();
            track.states().forEach(s -> byState.put(s.name(), 0));
            List<Map<String, Object>> dates = new ArrayList<>();
            CardTree.walk(track.cards(), (parent, card) -> {
                card.property(StateProperty.class).flatMap(s -> track.option(s.optionId()))
                        .ifPresent(option -> byState.merge(option.name(), 1, Integer::sum));
                for (Property property : card.properties()) {
                    if (property instanceof io.github.luanfrombrazil.kvasir.property.DateProperty date) {
                        Map<String, Object> entry = new LinkedHashMap<>();
                        entry.put("card", card.id());
                        entry.put("cardTitle", card.title());
                        entry.put("name", date.name());
                        entry.put("start", String.valueOf(date.start()));
                        if (date.end() != null) {
                            entry.put("end", String.valueOf(date.end()));
                        }
                        dates.add(entry);
                    }
                }
            });
            data.put("cardsByState", byState);
            dates.sort(Comparator.comparing(d -> String.valueOf(d.get("start"))));
            data.put("dates", dates);
            List<Map<String, Object>> decks = new ArrayList<>();
            for (Deck deck : host.decks()) {
                if (!track.id().equals(deck.track())) {
                    continue;
                }
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("id", deck.id());
                entry.put("name", deck.name());
                entry.put("cards", List.copyOf(deck.cards()));
                List<Map<String, Object>> flashcards = new ArrayList<>();
                for (Flashcard flashcard : deck.flashcards()) {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", flashcard.id());
                    item.put("type", flashcard.type().key());
                    item.put("front", flashcard.front());
                    item.put("back", flashcard.back());
                    item.put("studied", flashcard.studied());
                    item.put("reviews", flashcard.history().stream().map(review -> {
                        Map<String, Object> r = new LinkedHashMap<>();
                        r.put("at", review.at().toString());
                        r.put("answer", String.valueOf(review.answer()).toLowerCase(Locale.ROOT));
                        r.put("intervalDays", review.interval());
                        return r;
                    }).toList());
                    flashcards.add(item);
                }
                entry.put("flashcards", flashcards);
                decks.add(entry);
            }
            data.put("decks", decks);
            data.put("focusSessions", focusSessions());
            data.put("focusNote", "As sessões de foco são do app inteiro, não de uma trilha.");
            return data;
        });
    }

    /** The focus sessions of the last twelve months, with the questionnaire's answers. */
    private List<Object> focusSessions() {
        List<Object> sessions = new ArrayList<>();
        java.time.YearMonth month = java.time.YearMonth.now();
        for (int i = 0; i < 12; i++, month = month.minusMonths(1)) {
            try {
                Map<String, Object> data = vault.readData("focus/sessions/%d-%02d".formatted(month.getYear(), month.getMonthValue()));
                if (data.get("sessions") instanceof List<?> list) {
                    sessions.addAll(list);
                }
            } catch (IOException e) {
                // A month that cannot be read is left out.
                Log.error("Focus month not read: " + month, e);
            }
        }
        return sessions;
    }

    @Override
    public List<Map<String, Object>> library() {
        return onApp(() -> {
            Path folder = host.libraryFolder();
            List<Map<String, Object>> list = new ArrayList<>();
            for (LibraryItem item : host.libraryItems()) {
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("path", folder == null ? item.file().getFileName().toString() : item.key(folder));
                entry.put("kind", item.kind().name().toLowerCase(Locale.ROOT));
                entry.put("format", item.format() == null ? null : item.format().name().toLowerCase(Locale.ROOT));
                entry.put("title", item.title());
                putIf(entry, "author", item.author());
                putIf(entry, "year", item.year());
                if (item.pages() > 0) {
                    entry.put("pages", item.pages());
                }
                list.add(entry);
            }
            return list;
        });
    }

    private static void putIf(Map<String, Object> map, String key, String value) {
        if (value != null && !value.isBlank()) {
            map.put(key, value);
        }
    }

    @Override
    public String libraryText(String path, int first, int last) {
        LibraryItem item = onApp(() -> libraryItem(path));
        if (!item.format().readHere()) {
            throw new McpException("O app não lê o texto de um DjVu");
        }
        try {
            if (item.format() == LibraryItem.Format.EPUB) {
                List<EpubBook.Chapter> chapters = EpubBook.read(item.file());
                StringBuilder text = new StringBuilder("(" + chapters.size() + " capítulos)\n");
                for (int i = first; i <= Math.min(last, chapters.size()); i++) {
                    EpubBook.Chapter chapter = chapters.get(i - 1);
                    text.append("\n## Capítulo ").append(i);
                    if (chapter.title() != null && !chapter.title().isBlank()) {
                        text.append(": ").append(chapter.title());
                    }
                    text.append("\n\n");
                    chapter.blocks().forEach(block -> text.append(block.text()).append("\n\n"));
                }
                return text.toString();
            }
            try (PDDocument document = Loader.loadPDF(item.file().toFile())) {
                int pages = document.getNumberOfPages();
                if (first > pages) {
                    throw new McpException("O documento tem " + pages + " páginas");
                }
                PDFTextStripper stripper = new PDFTextStripper();
                StringBuilder text = new StringBuilder("(" + pages + " páginas)\n");
                for (int page = first; page <= Math.min(last, pages); page++) {
                    stripper.setStartPage(page);
                    stripper.setEndPage(page);
                    text.append("\n## Página ").append(page).append("\n\n").append(stripper.getText(document).strip()).append("\n");
                }
                return text.toString();
            }
        } catch (IOException e) {
            throw new McpException("Não deu para ler o documento: " + e.getMessage());
        }
    }

    private LibraryItem libraryItem(String path) {
        Path folder = host.libraryFolder();
        return host.libraryItems().stream()
                .filter(item -> folder != null && item.key(folder).equals(path))
                .findFirst().orElseThrow(() -> new McpException("Não há documento " + path + " na Biblioteca"));
    }

    @Override
    public List<Map<String, Object>> highlights(String path) {
        return onApp(() -> {
            List<Map<String, Object>> list = new ArrayList<>();
            for (Map.Entry<String, Object> entry : host.reading().entrySet()) {
                if (path != null && !path.equals(entry.getKey()) || !(entry.getValue() instanceof Map<?, ?> reading)) {
                    continue;
                }
                if (!(reading.get("marks") instanceof List<?> marks)) {
                    continue;
                }
                for (Object mark : marks) {
                    if (mark instanceof Map<?, ?> m) {
                        Map<String, Object> item = new LinkedHashMap<>();
                        item.put("document", entry.getKey());
                        item.put("chapterOrPage", m.get("chapter") instanceof Number n ? n.intValue() + 1 : null);
                        item.put("text", m.get("text"));
                        if (m.get("note") instanceof String note && !note.isBlank()) {
                            item.put("note", note);
                        }
                        item.put("color", m.get("color"));
                        list.add(item);
                    }
                }
            }
            return list;
        });
    }

    // Writing: only into the draft

    @Override
    public Map<String, Object> propose(Draft.Change change) {
        return onApp(() -> {
            Draft.Change checked = check(change);
            draft.add(checked);
            save();
            return checked.toData();
        });
    }

    /** Checks a change against the vault, and adds the names the bar of the draft shows. */
    private Draft.Change check(Draft.Change change) {
        Draft.Change checked = change;
        switch (change.kind()) {
            case CREATE_CARD -> {
                Track track = visibleTrack(change.trackId());
                String parent = change.text("parent");
                if (parent != null) {
                    String parentTrack = trackOf(parent);
                    if (!track.id().equals(parentTrack)) {
                        throw new McpException("O card pai não é da trilha " + track.id());
                    }
                    if (shapeOf(parent) != CardShape.CONTAINER) {
                        throw new McpException("Só um Módulo tem cards dentro dele");
                    }
                }
                if (change.text("state") != null) {
                    checked = checked.with("state", stateOf(track, change.text("state")).id());
                }
                String format = change.text("format");
                if (format != null && !format.equals("tex") && !format.equals("md")) {
                    throw new McpException("Formato de nota desconhecido: " + format);
                }
                for (Object dependency : change.list("dependencies")) {
                    known(String.valueOf(dependency));
                }
                // A proposed card edited by the user (M-8) may now be depended on by other proposals.
                refuseCycles(change, track.id(), Draft.REFERENCE + change.id(), change.list("dependencies"), List.of());
                checked = typed(checked, ProposedCard.shape(change), true);
            }
            case UPDATE_CARD, WRITE_NOTE, DELETE_CARD -> {
                String card = change.text("card");
                if (card == null) {
                    throw new McpException("Falta o card");
                }
                String trackId = trackOf(card);
                checked = new Draft.Change(change.id(), change.kind(), trackId, change.fields());
                checked = checked.with("cardTitle", titleOf(card));
                if (change.kind() == Draft.Kind.UPDATE_CARD && change.text("state") != null) {
                    checked = checked.with("state", stateOf(visibleTrack(trackId), change.text("state")).id());
                }
                if (change.kind() == Draft.Kind.UPDATE_CARD) {
                    checked = typed(checked, shapeOf(card), false);
                    refuseCycles(change, trackId, card, change.list("addDependencies"), change.list("removeDependencies"));
                }
                if (change.kind() == Draft.Kind.DELETE_CARD) {
                    if (card.startsWith(Draft.REFERENCE)) {
                        throw new McpException("Para tirar um card proposto, use withdraw_proposal");
                    }
                    if (!visibleCard(card).card().innerCards().isEmpty()) {
                        throw new McpException("O card tem cards internos; proponha excluir esses antes");
                    }
                }
                if (change.kind() == Draft.Kind.WRITE_NOTE && !card.startsWith(Draft.REFERENCE)
                        && visibleCard(card).card().notePath() == null) {
                    throw new McpException("Esse card não tem nota");
                }
            }
            case CREATE_STATE -> {
                Track track = visibleTrack(change.trackId());
                String name = change.text("name");
                if (track.states().stream().anyMatch(s -> s.name().equalsIgnoreCase(name))) {
                    throw new McpException("A trilha já tem o estado " + name);
                }
                String category = change.text("category");
                if (category != null && !List.of("blocked", "available", "in-progress", "done").contains(category)) {
                    throw new McpException("Categoria desconhecida: " + category + " (blocked, available, in-progress ou done)");
                }
            }
            case CREATE_DECK -> {
                Track track = visibleTrack(change.trackId());
                for (Object card : change.list("cards")) {
                    if (!track.id().equals(trackOf(String.valueOf(card)))) {
                        throw new McpException("O card " + card + " não é da trilha " + track.id());
                    }
                }
                if (change.list("flashcards").isEmpty()) {
                    throw new McpException("O baralho precisa de flashcards");
                }
            }
            case ADD_FLASHCARDS -> {
                Deck deck = deck(change.text("deck"));
                visibleTrack(deck.track());
                if (change.list("flashcards").isEmpty()) {
                    throw new McpException("Faltam os flashcards");
                }
                checked = new Draft.Change(change.id(), change.kind(), deck.track(), change.fields()).with("deckName", deck.name());
            }
            case DELETE_DECK -> {
                Deck deck = deck(change.text("deck"));
                visibleTrack(deck.track());
                checked = new Draft.Change(change.id(), change.kind(), deck.track(), change.fields()).with("deckName", deck.name());
            }
        }
        return checked;
    }

    /**
     * The fields of a card of that type (M-28): only those the type shows, links that are of a
     * video or a repository, and works of the Biblioteca by their path, or by title for a book
     * the user does not have yet (M-33).
     */
    private Draft.Change typed(Draft.Change change, CardShape shape, boolean creating) {
        Draft.Change checked = change;
        for (String key : change.fields().keySet()) {
            ProposedCard.Field field = ProposedCard.field(key);
            if (field != null && !ProposedCard.fields(shape).contains(field)) {
                throw new McpException("Um card " + ProposedCard.name(shape) + " não tem " + key
                        + "; use a ferramenta do tipo certo");
            }
        }
        if (creating && shape != CardShape.VIDEO && shape != CardShape.PROJECT && change.text("title") == null) {
            throw new McpException("Falta o título");
        }
        for (String key : List.of("videos", "addVideos")) {
            for (Object url : change.list(key)) {
                if (!YouTube.isVideo(String.valueOf(url))) {
                    throw new McpException("Não é um vídeo do YouTube: " + url);
                }
            }
        }
        if (creating && shape == CardShape.VIDEO) {
            if (change.list("videos").isEmpty()) {
                throw new McpException("Falta o link do vídeo");
            }
            if (change.text("title") == null) {
                // The title of the video comes once its data arrives, as for a Vídeo made from a link.
                checked = checked.with("title", "Vídeo").with("videoTitle", true);
            }
        }
        if (creating && shape == CardShape.PROJECT) {
            String repository = change.text("repository");
            if (repository == null || !GitHub.isRepository(repository)) {
                throw new McpException("Falta o link de um repositório do GitHub");
            }
            checked = checked.with("repository", GitHub.canonical(repository));
            if (change.text("title") == null) {
                checked = checked.with("title", GitHub.repository(repository).orElseThrow()[1]);
            }
        }
        if (change.text("color") != null && NoteColor.fromKey(change.text("color")) == null) {
            throw new McpException("Cor desconhecida: " + change.text("color"));
        }
        for (String key : List.of("bibliography", "addBibliography")) {
            if (change.fields().containsKey(key)) {
                checked = checked.with(key, works(change.list(key)));
            }
        }
        return checked;
    }

    /** The works as the card keeps them: the key is the path in the Biblioteca, or a ghost's. */
    private List<Object> works(List<Object> items) {
        List<Object> works = new ArrayList<>();
        for (Object item : items) {
            if (!(item instanceof Map<?, ?> map)) {
                throw new McpException("Cada livro da bibliografia é um objeto com path ou title");
            }
            String path = map.get("path") instanceof String p && !p.isBlank() ? p.strip() : null;
            String title = map.get("title") instanceof String t && !t.isBlank() ? t.strip() : null;
            String author = map.get("author") instanceof String a && !a.isBlank() ? a.strip() : null;
            Map<String, Object> work = new LinkedHashMap<>();
            if (path != null) {
                LibraryItem book = libraryItem(path);
                work.put("key", path);
                work.put("title", title != null ? title : book.title() != null ? book.title() : path);
                author = author != null ? author : book.author();
            } else if (title != null) {
                work.put("key", ProposedCard.OUTSIDE + title);
                work.put("title", title);
            } else {
                throw new McpException("Um livro da bibliografia precisa de path (da Biblioteca) ou de title");
            }
            if (author != null && !author.isBlank()) {
                work.put("author", author);
            }
            if (Boolean.TRUE.equals(map.get("main"))) {
                work.put("main", true);
            }
            works.add(work);
        }
        return works;
    }

    /** The type of a card, real or proposed. */
    private CardShape shapeOf(String cardId) {
        if (cardId.startsWith(Draft.REFERENCE)) {
            return ProposedCard.shape(draft.find(cardId.substring(Draft.REFERENCE.length())));
        }
        CardShape shape = visibleCard(cardId).card().shape();
        return shape == null ? CardShape.TOPIC : shape;
    }

    /** A state of the track by its id or name, or one the draft will create. */
    private StateOption stateOf(Track track, String idOrName) {
        for (StateOption option : track.states()) {
            if (option.id().equals(idOrName) || option.name().equalsIgnoreCase(idOrName)) {
                return option;
            }
        }
        for (Draft.Change change : draft.changes()) {
            if (change.kind() == Draft.Kind.CREATE_STATE && track.id().equals(change.trackId())
                    && (change.text("name").equalsIgnoreCase(idOrName) || (Draft.REFERENCE + change.id()).equals(idOrName))) {
                return new StateOption(Draft.REFERENCE + change.id(), change.text("name"), null, StateOption.Category.IN_PROGRESS);
            }
        }
        throw new McpException("A trilha não tem o estado " + idOrName);
    }

    /** The track of a card, real and visible or in the draft. */
    private String trackOf(String cardId) {
        if (cardId.startsWith(Draft.REFERENCE)) {
            Draft.Change change = draft.find(cardId.substring(Draft.REFERENCE.length()));
            if (change == null || change.kind() != Draft.Kind.CREATE_CARD) {
                throw new McpException("Não há card proposto " + cardId);
            }
            return change.trackId();
        }
        return visibleCard(cardId).track().id();
    }

    private String titleOf(String cardId) {
        if (cardId.startsWith(Draft.REFERENCE)) {
            return draft.find(cardId.substring(Draft.REFERENCE.length())).text("title");
        }
        return visibleCard(cardId).card().title();
    }

    private void known(String cardId) {
        trackOf(cardId);
    }

    private Deck deck(String deckId) {
        return host.decks().stream().filter(d -> d.id().equals(deckId)).findFirst()
                .orElseThrow(() -> new McpException("Não há baralho " + deckId));
    }

    @Override
    public List<Map<String, Object>> draft() {
        return onApp(() -> draft.changes().stream().map(change -> {
            Map<String, Object> data = change.toData();
            data.put("description", change.describe());
            return data;
        }).toList());
    }

    @Override
    public void withdraw(String changeId) {
        onApp(() -> {
            if (changeId == null) {
                draft.clear();
            } else if (draft.remove(changeId).isEmpty()) {
                throw new McpException("Não há mudança " + changeId + " no rascunho");
            }
            save();
            return null;
        });
    }

    private void save() throws IOException {
        saveDraft();
        host.draftChanged();
    }

    // Compiling apart (M-10)

    @Override
    public Compiled compile(String cardId, String text, int maxPages) {
        record Source(String preamble, String title, String body) {
        }
        Source source = onApp(() -> {
            String trackId = trackOf(cardId);
            Track track = visibleTrack(trackId);
            String title = titleOf(cardId);
            String body = text;
            if (body == null) {
                body = draft.changes().stream()
                        .filter(c -> c.kind() == Draft.Kind.WRITE_NOTE && cardId.equals(c.text("card")))
                        .reduce((a, b) -> b).map(c -> (String) c.fields().get("text"))
                        .or(() -> cardId.startsWith(Draft.REFERENCE)
                                ? Optional.ofNullable((String) draft.find(cardId.substring(Draft.REFERENCE.length())).fields().get("note"))
                                : Optional.empty())
                        .orElse(null);
            }
            if (body == null) {
                if (cardId.startsWith(Draft.REFERENCE)) {
                    throw new McpException("O card proposto não tem nota");
                }
                Card card = visibleCard(cardId).card();
                if (card.notePath() != null && NoteFormat.of(card.notePath()) == NoteFormat.MD) {
                    throw new McpException("Notas .md não se compilam: o app as mostra direto");
                }
                body = noteText(card);
            }
            return new Source(track.preamble(), title, NoteDocument.source(body));
        });
        TectonicCompiler compiler = TectonicCompiler.find()
                .orElseThrow(() -> new McpException("Não há compilador LaTeX neste computador (Configurações › LaTeX)"));
        Path folder = null;
        try {
            folder = Files.createTempDirectory("kvasir-ia-");
            Path tex = folder.resolve("rascunho.tex");
            String content = NoteDocument.compose(source.preamble(), source.title(), source.body());
            Files.writeString(tex, content, StandardCharsets.UTF_8);
            int header = NoteDocument.headerLines(content);
            TectonicCompiler.Result result = compiler.compile(tex, folder);
            List<String> problems = result.problems().stream()
                    .map(p -> p.line() > header ? "Linha " + (p.line() - header) + ": " + p.message() : p.message())
                    .toList();
            if (!result.succeeded() || result.pdf() == null || !Files.exists(result.pdf())) {
                return new Compiled(false, problems.isEmpty() ? List.of(tail(result.log())) : problems, List.of(), 0);
            }
            return new Compiled(true, problems, pages(result.pdf(), maxPages), count(result.pdf()));
        } catch (IOException e) {
            throw new McpException("Não deu para compilar: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new McpException("A compilação foi interrompida");
        } finally {
            delete(folder);
        }
    }

    private static String tail(String log) {
        if (log == null) {
            return "Não compilou.";
        }
        String[] lines = log.strip().split("\n");
        return String.join("\n", List.of(lines).subList(Math.max(0, lines.length - 15), lines.length));
    }

    static List<byte[]> pages(Path pdf, int max) throws IOException {
        List<byte[]> pages = new ArrayList<>();
        try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
            PDFRenderer renderer = new PDFRenderer(document);
            for (int i = 0; i < Math.min(max, document.getNumberOfPages()); i++) {
                BufferedImage image = renderer.renderImageWithDPI(i, 110);
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                ImageIO.write(image, "png", bytes);
                pages.add(bytes.toByteArray());
            }
        }
        return pages;
    }

    private static int count(Path pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
            return document.getNumberOfPages();
        }
    }

    private static void delete(Path folder) {
        if (folder == null) {
            return;
        }
        try (var walk = Files.walk(folder)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException e) {
                    // Left for the system to clean.
                }
            });
        } catch (IOException e) {
            // Left for the system to clean.
        }
    }

    // The vault, seen by the AI

    private List<Track> visible() {
        return vault.tracks().stream().filter(Track::aiVisible).toList();
    }

    private Track visibleTrack(String trackId) {
        if (trackId == null) {
            throw new McpException("Falta a trilha");
        }
        return visible().stream().filter(t -> t.id().equals(trackId)).findFirst()
                .orElseThrow(() -> new McpException("Não há trilha " + trackId + " que a IA possa ver"));
    }

    record Found(Track track, Card parent, Card card) {
    }

    /**
     * A dependency that would close a cycle is refused now, as the docs say, not only when the
     * draft is accepted: the AI hears it and the user never sees a proposal that cannot be applied.
     * The cards and dependencies already proposed in the draft count too.
     */
    private void refuseCycles(Draft.Change change, String trackId, String cardId, List<Object> added, List<Object> removed) {
        if (added.isEmpty()) {
            return;
        }
        Map<String, Set<String>> needs = dependenciesWithDraft(trackId, change);
        Set<String> own = needs.computeIfAbsent(cardId, id -> new HashSet<>());
        removed.forEach(id -> own.remove(String.valueOf(id)));
        for (Object dependency : added) {
            String prerequisite = String.valueOf(dependency);
            if (prerequisite.equals(cardId)) {
                throw new McpException("Um card não pode depender de si mesmo");
            }
            if (Dag.reaches(prerequisite, cardId, id -> needs.getOrDefault(id, Set.of()))) {
                String before = titleOf(prerequisite);
                String after = cardId.equals(Draft.REFERENCE + change.id()) ? change.text("title") : titleOf(cardId);
                throw new McpException("Depender de " + before + " faria um ciclo: " + before
                        + " já depende, direta ou indiretamente, de " + after);
            }
            own.add(prerequisite);
        }
    }

    /**
     * What each card of the track depends on as the draft would leave it: its cards, the cards
     * proposed in it (by their draft: names) and the dependencies proposed for both. The change
     * being checked is left out, since it may be an edit of one already in the draft (M-8).
     */
    private Map<String, Set<String>> dependenciesWithDraft(String trackId, Draft.Change checked) {
        Map<String, Set<String>> needs = new HashMap<>();
        for (Card card : CardTree.all(visibleTrack(trackId).cards())) {
            needs.put(card.id(), new HashSet<>(card.dependencies()));
        }
        List<Draft.Change> others = draft.changes().stream().filter(c -> !c.id().equals(checked.id())).toList();
        for (Draft.Change proposed : others) {
            if (proposed.kind() == Draft.Kind.CREATE_CARD && trackId.equals(proposed.trackId())) {
                Set<String> of = needs.computeIfAbsent(Draft.REFERENCE + proposed.id(), id -> new HashSet<>());
                proposed.list("dependencies").forEach(id -> of.add(String.valueOf(id)));
            }
        }
        for (Draft.Change pending : others) {
            Set<String> of = pending.kind() == Draft.Kind.UPDATE_CARD ? needs.get(pending.text("card")) : null;
            if (of != null) {
                pending.list("removeDependencies").forEach(id -> of.remove(String.valueOf(id)));
                pending.list("addDependencies").forEach(id -> of.add(String.valueOf(id)));
            }
        }
        return needs;
    }

    private Found visibleCard(String cardId) {
        Found found = find(visible(), cardId);
        if (found == null) {
            throw new McpException("Não há card " + cardId + " numa trilha que a IA possa ver");
        }
        return found;
    }

    static Found find(List<Track> tracks, String cardId) {
        for (Track track : tracks) {
            var found = CardTree.find(track.cards(), cardId);
            if (found.isPresent()) {
                return new Found(track, found.get().parent(), found.get().card());
            }
        }
        return null;
    }

    private static Map<String, Object> state(StateOption option) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", option.id());
        data.put("name", option.name());
        data.put("category", option.category().name().toLowerCase(Locale.ROOT).replace('_', '-'));
        return data;
    }

    /** Runs on the app's thread and waits for it; an MCP error passes as it is. */
    private <T> T onApp(Callable<T> work) {
        CompletableFuture<T> future = new CompletableFuture<>();
        app.execute(() -> {
            try {
                future.complete(work.call());
            } catch (Throwable e) {
                future.completeExceptionally(e);
            }
        });
        try {
            return future.get(30, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof McpException mcp) {
                throw mcp;
            }
            if (cause instanceof UncheckedIOException io) {
                throw new McpException(io.getCause().getMessage());
            }
            throw new McpException("Erro no app: " + cause);
        } catch (TimeoutException e) {
            throw new McpException("O app demorou demais para responder");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new McpException("Interrompido");
        }
    }
}
