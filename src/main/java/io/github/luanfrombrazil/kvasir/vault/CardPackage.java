package io.github.luanfrombrazil.kvasir.vault;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.card.NoteColor;
import io.github.luanfrombrazil.kvasir.note.NoteDocument;
import io.github.luanfrombrazil.kvasir.note.NoteFormat;
import io.github.luanfrombrazil.kvasir.property.Properties;
import io.github.luanfrombrazil.kvasir.property.Property;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;
import org.snakeyaml.engine.v2.api.Dump;
import org.snakeyaml.engine.v2.api.DumpSettings;
import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.common.FlowStyle;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Exportar cards and Importar cards (G-6): some cards of a level go to a .zip that another person
 * brings into a track of theirs. Each card goes with its type, properties, links, the text of its
 * note and, for a Módulo, its whole inner graph; the connections between the cards exported stay.
 * The files of the Biblioteca stay out: the works only name them.
 */
public final class CardPackage {

    public static final String EXTENSION = ".zip";
    private static final String MANIFEST = "cards.yaml";
    private static final int VERSION = 1;

    private CardPackage() {
    }

    /** A card as it travels: what it is, and what it has inside. */
    public record Entry(String id, String title, String shape, String noteColor, List<Map<String, Object>> properties,
                        List<String> links, List<String> dependencies, String format, String note, List<Entry> inner) {
        public Entry {
            properties = List.copyOf(properties);
            links = List.copyOf(links);
            dependencies = List.copyOf(dependencies);
            inner = List.copyOf(inner);
        }

        /** This card and every card inside it. */
        public int count() {
            return 1 + inner.stream().mapToInt(Entry::count).sum();
        }
    }

    /** The cards as they travel, with the text of each note as the vault has it. */
    public static List<Entry> entries(Vault vault, List<Card> cards) throws IOException {
        Set<String> chosen = new HashSet<>();
        cards.forEach(card -> chosen.add(card.id()));
        List<Entry> entries = new ArrayList<>();
        for (Card card : cards) {
            entries.add(entry(vault, card, chosen));
        }
        return entries;
    }

    private static Entry entry(Vault vault, Card card, Set<String> level) throws IOException {
        Path note = vault.notePath(card);
        String text = note != null && Files.exists(note) ? Files.readString(note, StandardCharsets.UTF_8) : "";
        NoteFormat format = NoteFormat.of(card.notePath());
        Set<String> inside = new HashSet<>();
        card.innerCards().forEach(c -> inside.add(c.id()));
        List<Entry> inner = new ArrayList<>();
        for (Card child : card.innerCards()) {
            inner.add(entry(vault, child, inside));
        }
        List<Map<String, Object>> properties = new ArrayList<>();
        for (Property property : card.properties()) {
            Map<String, Object> data = new LinkedHashMap<>(property.toData());
            data.put("kind", property.kind());
            properties.add(data);
        }
        return new Entry(card.id(), card.title(), card.shape() == null ? null : card.shape().key(),
                card.noteColor() == null ? null : card.noteColor().key(), properties, List.copyOf(card.links()),
                card.dependencies().stream().filter(level::contains).toList(), format.name(),
                format == NoteFormat.TEX ? NoteDocument.source(text) : text, inner);
    }

    public static void export(Vault vault, List<Card> cards, Path zip) throws IOException {
        write(entries(vault, cards), zip);
    }

    static void write(List<Entry> entries, Path zip) throws IOException {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("version", VERSION);
        data.put("cards", entries.stream().map(CardPackage::data).toList());
        String yaml = new Dump(DumpSettings.builder().setDefaultFlowStyle(FlowStyle.BLOCK).build()).dumpToString(data);
        Path temporary = zip.resolveSibling(zip.getFileName() + ".tmp");
        try (OutputStream out = Files.newOutputStream(temporary); ZipOutputStream files = new ZipOutputStream(out)) {
            files.putNextEntry(new ZipEntry(MANIFEST));
            files.write(yaml.getBytes(StandardCharsets.UTF_8));
            files.closeEntry();
        } catch (IOException e) {
            Files.deleteIfExists(temporary);
            throw e;
        }
        Files.move(temporary, zip, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    private static Map<String, Object> data(Entry entry) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", entry.id());
        data.put("title", entry.title());
        if (entry.shape() != null) {
            data.put("shape", entry.shape());
        }
        if (entry.noteColor() != null) {
            data.put("noteColor", entry.noteColor());
        }
        data.put("properties", entry.properties());
        data.put("links", entry.links());
        data.put("dependencies", entry.dependencies());
        data.put("format", entry.format());
        data.put("note", entry.note());
        data.put("inner", entry.inner().stream().map(CardPackage::data).toList());
        return data;
    }

    /** The cards of a .zip made by Exportar cards. */
    @SuppressWarnings("unchecked")
    public static List<Entry> read(Path zip) throws IOException {
        try (InputStream in = Files.newInputStream(zip); ZipInputStream files = new ZipInputStream(in)) {
            for (ZipEntry file; (file = files.getNextEntry()) != null; ) {
                if (file.getName().equals(MANIFEST)) {
                    Object loaded = new Load(LoadSettings.builder().build())
                            .loadFromString(new String(files.readAllBytes(), StandardCharsets.UTF_8));
                    if (!(loaded instanceof Map<?, ?> map) || !(map.get("cards") instanceof List<?> list)) {
                        break;
                    }
                    List<Entry> entries = new ArrayList<>();
                    for (Object card : list) {
                        entries.add(entry((Map<String, Object>) card));
                    }
                    return entries;
                }
            }
        }
        throw new IOException("Não é um arquivo de cards do Kvasir");
    }

    @SuppressWarnings("unchecked")
    private static Entry entry(Map<String, Object> data) {
        List<Entry> inner = new ArrayList<>();
        for (Object child : (List<Object>) data.getOrDefault("inner", List.of())) {
            inner.add(entry((Map<String, Object>) child));
        }
        List<Map<String, Object>> properties = new ArrayList<>();
        for (Object property : (List<Object>) data.getOrDefault("properties", List.of())) {
            properties.add((Map<String, Object>) property);
        }
        return new Entry(String.valueOf(data.get("id")), String.valueOf(data.getOrDefault("title", "Card")),
                (String) data.get("shape"), (String) data.get("noteColor"), properties,
                ((List<Object>) data.getOrDefault("links", List.of())).stream().map(String::valueOf).toList(),
                ((List<Object>) data.getOrDefault("dependencies", List.of())).stream().map(String::valueOf).toList(),
                (String) data.getOrDefault("format", "TEX"), (String) data.getOrDefault("note", ""), inner);
    }

    /**
     * Brings the cards into the level: each with a new id, its note in the track's preamble, its
     * inner graph, and the connections between them. A state the track does not have becomes the
     * track's first available state.
     *
     * @param parent the card whose inner graph receives them, or null for the track's root
     * @return the cards made in the level itself
     */
    public static List<Card> bring(Vault vault, Track track, Card parent, List<Entry> entries) throws IOException {
        Map<String, Card> made = new HashMap<>();
        List<Card> top = new ArrayList<>();
        for (Entry entry : entries) {
            top.add(make(vault, track, parent, entry, made));
        }
        connect(vault, track, parent, entries, made);
        return top;
    }

    private static Card make(Vault vault, Track track, Card parent, Entry entry, Map<String, Card> made) throws IOException {
        NoteFormat format = "MD".equals(entry.format()) ? NoteFormat.MD : NoteFormat.TEX;
        Card card = vault.createCard(track, parent, entry.title(), format);
        if (entry.shape() != null) {
            card.setShape(CardShape.fromKey(entry.shape()));
        }
        card.setNoteColor(NoteColor.fromKey(entry.noteColor()));
        for (Map<String, Object> data : entry.properties()) {
            Property property = Properties.fromData((String) data.get("kind"), data).orElse(null);
            if (property instanceof StateProperty state) {
                // A state of another track is not one of this track's: the new card keeps the first available.
                if (track.states().stream().map(StateOption::id).anyMatch(state.optionId()::equals)) {
                    card.properties().removeIf(p -> p instanceof StateProperty);
                    card.properties().add(property);
                }
            } else if (property != null) {
                card.properties().add(property);
            }
        }
        card.links().addAll(entry.links());
        String text = format == NoteFormat.TEX ? NoteDocument.compose(track.preamble(), entry.title(), entry.note()) : entry.note();
        if (!entry.note().isBlank()) {
            Files.writeString(vault.notePath(card), text, StandardCharsets.UTF_8);
        }
        vault.saveCard(track, card, parent);
        made.put(entry.id(), card);
        for (Entry child : entry.inner()) {
            make(vault, track, card, child, made);
        }
        if (!entry.inner().isEmpty()) {
            connect(vault, track, card, entry.inner(), made);
        }
        return card;
    }

    private static void connect(Vault vault, Track track, Card parent, List<Entry> entries, Map<String, Card> made)
            throws IOException {
        for (Entry entry : entries) {
            Card card = made.get(entry.id());
            boolean changed = false;
            for (String dependency : entry.dependencies()) {
                Card from = made.get(dependency);
                if (from != null && from != card) {
                    changed |= card.dependencies().add(from.id());
                }
            }
            if (changed) {
                vault.saveCard(track, card, parent);
            }
        }
    }

}
