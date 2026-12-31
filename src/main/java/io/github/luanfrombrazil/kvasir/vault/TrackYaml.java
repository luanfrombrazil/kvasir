package io.github.luanfrombrazil.kvasir.vault;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.card.NoteColor;
import io.github.luanfrombrazil.kvasir.card.NoteTape;
import io.github.luanfrombrazil.kvasir.log.Log;
import io.github.luanfrombrazil.kvasir.property.Properties;
import io.github.luanfrombrazil.kvasir.property.Property;
import io.github.luanfrombrazil.kvasir.track.Selection;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;

import java.io.IOException;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A track and a card as their YAML files hold them, and back: only the conversion, no disk. */
final class TrackYaml {

    private TrackYaml() {
    }

    /** The data of the track's file. */
    static Map<String, Object> track(Track track, int version) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("version", version);
        data.put("id", track.id());
        data.put("name", track.name());
        data.put("color", track.color());
        data.put("folder", track.folder());
        data.put("preamble", track.preamble());
        data.put("states", track.states().stream().map(TrackYaml::optionData).toList());
        data.put("selections", track.selections().stream().map(TrackYaml::selectionData).toList());
        Track.Display display = track.display();
        if (!display.equals(Track.Display.NONE)) {
            data.put("display", display.toData());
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
        return data;
    }

    /** The data of the card's file; "note" is the path as the file keeps it, from the track's folder. */
    static Map<String, Object> card(Card card, String trackId, String parentId, String note, int version) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("version", version);
        data.put("id", card.id());
        data.put("track", trackId);
        if (parentId != null) {
            data.put("parent", parentId);
        }
        data.put("title", card.title());
        data.put("note", note);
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
        return data;
    }

    /**
     * The track of its file. The shape each type of before D-117 gave its cards goes into
     * "legacyShapes", by "track/type", for the cards to take it once.
     */
    static Track track(Map<String, Object> data, Map<String, CardShape> legacyShapes) throws IOException {
        if (!(data.get("id") instanceof String)) {
            // An empty file is no track: it would be written back with no id.
            throw new IOException("A trilha não tem id");
        }
        try {
            return readTrack(data, legacyShapes);
        } catch (ClassCastException | IndexOutOfBoundsException | IllegalArgumentException | NullPointerException wrong) {
            // Cut in the middle by a sync, or written by hand: that track is left out, not the vault.
            throw new IOException("Trilha fora do formato: " + wrong.getMessage(), wrong);
        }
    }

    @SuppressWarnings("unchecked")
    private static Track readTrack(Map<String, Object> data, Map<String, CardShape> legacyShapes) {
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
            track.setDisplay(Track.Display.fromData(shown));
        }
        for (Map<String, Object> state : (List<Map<String, Object>>) data.getOrDefault("states", List.of())) {
            track.states().add(new StateOption((String) state.get("id"), (String) state.get("name"),
                    (String) state.get("color"), category(state.get("category"))));
        }
        // D-117: the types of the track are gone; only the shape each gave its cards still counts, below.
        for (Map<String, Object> type : (List<Map<String, Object>>) data.getOrDefault("types", List.of())) {
            if (type.get("id") instanceof String id && type.get("shape") != null) {
                legacyShapes.put(track.id() + "/" + id, CardShape.fromKey(type.get("shape")));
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

    /**
     * The card of its file; its inner cards and its place in the track come apart.
     *
     * @throws IOException when a value is not of the kind expected (a text for a list, a date that
     *                     is not one, a point without its two numbers)
     */
    static Card card(Map<String, Object> data) throws IOException {
        if (!(data.get("id") instanceof String)) {
            throw new IOException("Card sem id");
        }
        try {
            return readCard(data);
        } catch (ClassCastException | IndexOutOfBoundsException | IllegalArgumentException | DateTimeException
                 | NullPointerException wrong) {
            throw new IOException("Card fora do formato: " + wrong.getMessage(), wrong);
        }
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
            card.setCaptured(LocalDateTime.parse(captured));
        }
        for (Map<String, Object> entry : (List<Map<String, Object>>) data.getOrDefault("properties", List.of())) {
            Properties.fromData((String) entry.get("kind"), entry).ifPresent(card.properties()::add);
        }
        return card;
    }

    static Map<String, Object> optionData(StateOption option) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", option.id());
        data.put("name", option.name());
        data.put("color", option.color());
        data.put("category", option.category().name());
        return data;
    }

    static Map<String, Object> selectionData(Selection selection) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", selection.id());
        data.put("name", selection.name());
        data.put("options", selection.options().stream()
                .map(o -> Map.<String, Object>of("id", o.id(), "name", o.name())).toList());
        return data;
    }

    /** A category this version does not know (of another branch, written by hand) counts as Disponível. */
    private static StateOption.Category category(Object saved) {
        try {
            return StateOption.Category.valueOf(String.valueOf(saved).strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            Log.warn("Categoria de estado desconhecida: " + saved);
            return StateOption.Category.AVAILABLE;
        }
    }
}
