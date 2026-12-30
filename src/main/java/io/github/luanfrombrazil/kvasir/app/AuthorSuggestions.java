package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.Point;
import io.github.luanfrombrazil.kvasir.graph.Graph;
import io.github.luanfrombrazil.kvasir.graph.Edge;
import io.github.luanfrombrazil.kvasir.graph.view.Proposal;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import io.github.luanfrombrazil.kvasir.vault.YamlFiles;
import io.github.luanfrombrazil.kvasir.versions.VaultVersions;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The suggestions of the author of a track brought from another person (G-4): what the author
 * changed in cards the user changed too. They wait in .kvasir/author/&lt;track&gt;.yaml, out of git,
 * and are drawn in the graph as the proposals of the AI, but orange: ✓ puts the author's files in
 * the track, ✕ forgets them.
 */
final class AuthorSuggestions {

    private final Path folder;

    /** @param folder .kvasir/author of the vault */
    AuthorSuggestions(Path folder) {
        this.folder = folder;
    }

    private Path file(String trackId) {
        return folder.resolve(trackId + ".yaml");
    }

    @SuppressWarnings("unchecked")
    List<VaultVersions.Suggestion> of(String trackId) {
        Path file = file(trackId);
        if (!Files.exists(file)) {
            return List.of();
        }
        try {
            List<VaultVersions.Suggestion> found = new ArrayList<>();
            Map<String, Object> data = YamlFiles.read(file);
            for (Map<String, Object> entry : (List<Map<String, Object>>) data.getOrDefault("suggestions", List.of())) {
                Map<String, String> files = new LinkedHashMap<>();
                ((Map<String, Object>) entry.getOrDefault("files", Map.of()))
                        .forEach((path, text) -> files.put(path, text == null ? null : String.valueOf(text)));
                found.add(new VaultVersions.Suggestion((String) entry.get("key"), (String) entry.get("card"),
                        (String) entry.get("name"), files));
            }
            return found;
        } catch (IOException | RuntimeException e) {
            // Not quietly: the suggestions would vanish with nothing said.
            io.github.luanfrombrazil.kvasir.log.Log.error("Sugestões do autor não lidas", e);
            return List.of();
        }
    }

    /** The new suggestions take the place of older ones of the same card. */
    void add(String trackId, List<VaultVersions.Suggestion> suggestions) throws IOException {
        Map<String, VaultVersions.Suggestion> all = new LinkedHashMap<>();
        of(trackId).forEach(s -> all.put(s.key(), s));
        suggestions.forEach(s -> all.put(s.key(), s));
        write(trackId, List.copyOf(all.values()));
    }

    void remove(String trackId, String key) throws IOException {
        write(trackId, of(trackId).stream().filter(s -> !s.key().equals(key)).toList());
    }

    /** ✓: the author's files take the place of the user's in the track's folder. */
    void accept(String trackId, String key, Path trackFolder) throws IOException {
        VaultVersions.Suggestion suggestion = find(trackId, key);
        if (suggestion == null) {
            return;
        }
        for (Map.Entry<String, String> file : suggestion.files().entrySet()) {
            Path target = trackFolder.resolve(file.getKey()).normalize();
            if (!target.startsWith(trackFolder)) {
                continue;
            }
            if (file.getValue() == null) {
                Files.deleteIfExists(target);
            } else {
                Files.createDirectories(target.getParent());
                Files.writeString(target, file.getValue(), StandardCharsets.UTF_8);
            }
        }
        remove(trackId, key);
    }

    VaultVersions.Suggestion find(String trackId, String key) {
        return of(trackId).stream().filter(s -> s.key().equals(key)).findFirst().orElse(null);
    }

    private void write(String trackId, List<VaultVersions.Suggestion> suggestions) throws IOException {
        if (suggestions.isEmpty()) {
            Files.deleteIfExists(file(trackId));
            return;
        }
        List<Map<String, Object>> list = new ArrayList<>();
        for (VaultVersions.Suggestion suggestion : suggestions) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("key", suggestion.key());
            entry.put("card", suggestion.cardId());
            entry.put("name", suggestion.name());
            entry.put("files", new LinkedHashMap<>(suggestion.files()));
            list.add(entry);
        }
        YamlFiles.write(file(trackId), Map.of("suggestions", list));
    }

    /** The node of a suggestion in the graph. */
    static String node(String key) {
        return Proposal.AUTHOR + key;
    }

    /**
     * Puts the suggestions of the cards of this level into the graph: the author's version as an
     * orange ghost beside the card, or the card itself hatched orange when the author deleted it.
     *
     * @param notePath the note of a card, as a path inside the track's folder
     */
    static Proposals.Overlay overlay(Proposals.Overlay base, Track track, List<Card> level,
                                     List<VaultVersions.Suggestion> suggestions,
                                     java.util.function.Function<Card, String> notePath,
                                     TrackGraphBridge.Context context) {
        return overlay(base, track, level, suggestions, notePath, context, id -> null);
    }

    /** @param placed where the graph has a card now, as {x, y}, or null: the ghost stands beside it */
    static Proposals.Overlay overlay(Proposals.Overlay base, Track track, List<Card> level,
                                     List<VaultVersions.Suggestion> suggestions,
                                     java.util.function.Function<Card, String> notePath,
                                     TrackGraphBridge.Context context,
                                     java.util.function.Function<String, double[]> placed) {
        if (suggestions.isEmpty()) {
            return base;
        }
        Map<String, Card> here = new LinkedHashMap<>();
        level.forEach(card -> here.put(card.id(), card));
        TrackGraphBridge.View data = base.view();
        List<Node> nodes = new ArrayList<>(data.graph().nodes());
        List<Edge> connections = new ArrayList<>(data.graph().connections());
        Map<String, CardData> cards = new LinkedHashMap<>(data.cards());
        Map<String, Proposal> marks = new LinkedHashMap<>(base.marks());
        for (VaultVersions.Suggestion suggestion : suggestions) {
            Card card = suggestion.cardId() == null ? null : here.get(suggestion.cardId());
            if (card == null) {
                continue;
            }
            String properties = ".properties/cards/" + card.id() + ".yaml";
            if (suggestion.files().containsKey(properties) && suggestion.files().get(properties) == null) {
                marks.put(card.id(), new Proposal(node(suggestion.key()), Proposal.Kind.DELETE, true));
                continue;
            }
            Card theirs = card;
            String yaml = suggestion.files().get(properties);
            if (yaml != null) {
                try {
                    theirs = Vault.cardOf(yaml);
                } catch (RuntimeException unreadable) {
                    io.github.luanfrombrazil.kvasir.log.Log.error("Sugestão do autor não lida: " + suggestion.key(), unreadable);
                    theirs = card;
                }
            }
            String path = notePath.apply(card);
            String note = path == null ? null : suggestion.files().get(path);
            String id = node(suggestion.key());
            double[] fixed = card.fixedPoint() != null ? card.fixedPoint() : placed.apply(card.id());
            nodes.add(new Node(id, null, fixed == null ? null
                    : new Point(fixed[0] + Node.WIDTH + 40, fixed[1]), card.column()));
            cards.put(id, TrackGraphBridge.ghost(id, track, theirs, note, level, context, Palette.AUTHOR));
            marks.put(id, new Proposal(id, Proposal.Kind.CHANGE, true));
            for (String dependency : theirs.dependencies()) {
                if (cards.containsKey(dependency) && !dependency.equals(card.id())) {
                    connections.add(new Edge(dependency, id));
                }
            }
        }
        return new Proposals.Overlay(new TrackGraphBridge.View(new Graph(nodes, connections, data.graph().links()), cards),
                marks, base.edges());
    }
}
