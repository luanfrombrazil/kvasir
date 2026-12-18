package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.note.NoteDocument;
import io.github.luanfrombrazil.kvasir.search.SearchPanel;
import io.github.luanfrombrazil.kvasir.track.Track;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/** Finds cards by title and by the text of their notes, in every track, for the Busca module. */
final class SearchBridge {

    static final int LIMIT = 60;
    private static final int AROUND = 30;

    private SearchBridge() {
    }

    /** Titles first, then passages of notes; accents and case do not matter. */
    static List<SearchPanel.Result> find(List<Track> tracks, String query, Function<Card, String> noteText) {
        return find(tracks, query, noteText, java.util.Set.of());
    }

    /** The words "origem:ia" in the query keep only the cards the AI made (M-14). */
    static final String FROM_AI = "origem:ia";

    /** @param fromAi the cards the AI made and the user accepted */
    static List<SearchPanel.Result> find(List<Track> tracks, String query, Function<Card, String> noteText,
                                         java.util.Set<String> fromAi) {
        String wanted = plain(query);
        java.util.Set<String> only = null;
        if (wanted.contains(FROM_AI)) {
            only = fromAi;
            wanted = wanted.replace(FROM_AI, " ").strip().replaceAll("\\s+", " ");
        }
        List<SearchPanel.Result> titles = new ArrayList<>();
        List<SearchPanel.Result> passages = new ArrayList<>();
        for (Track track : tracks) {
            collect(track, track.cards(), wanted, noteText, titles, passages);
        }
        if (only != null) {
            java.util.Set<String> kept = only;
            titles.removeIf(result -> !kept.contains(result.id()));
            passages.removeIf(result -> !kept.contains(result.id()));
        }
        titles.addAll(passages);
        return titles.size() > LIMIT ? titles.subList(0, LIMIT) : titles;
    }

    private static void collect(Track track, List<Card> cards, String wanted, Function<Card, String> noteText,
                                List<SearchPanel.Result> titles, List<SearchPanel.Result> passages) {
        for (Card card : cards) {
            if (plain(card.title()).contains(wanted)) {
                titles.add(new SearchPanel.Result(card.id(), card.title(), track.name(), TrackGraphBridge.color(track, card)));
            } else {
                String text = noteText.apply(card);
                if (text != null) {
                    String body = NoteDocument.source(text).replaceAll("\\s+", " ");
                    int at = plain(body).indexOf(wanted);
                    if (at >= 0) {
                        int from = Math.max(0, at - AROUND);
                        int to = Math.min(body.length(), at + wanted.length() + AROUND);
                        String passage = (from > 0 ? "…" : "") + body.substring(from, to).strip() + (to < body.length() ? "…" : "");
                        passages.add(new SearchPanel.Result(card.id(), card.title(), passage, TrackGraphBridge.color(track, card)));
                    }
                }
            }
            collect(track, card.innerCards(), wanted, noteText, titles, passages);
        }
    }

    /** Lower case without accents, keeping one character per character so positions still match. */
    static String plain(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            String base = Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
            out.append(base.isEmpty() ? c : base.charAt(0));
        }
        return out.toString().toLowerCase(Locale.ROOT);
    }
}
