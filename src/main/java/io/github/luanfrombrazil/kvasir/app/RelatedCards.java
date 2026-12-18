package io.github.luanfrombrazil.kvasir.app;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Relacionados each card gets on its own: the cards that share the most with it, scored by
 * signals cheap to compute and easy to explain, with no network (see docs/modelagem.md).
 *
 * <p>A link between the notes or a manual link weighs the most, then shared works, citations
 * and videos, then the words the title and the note have in common (simple TF-IDF). A shared
 * prerequisite, the type and the selections only add to a pair that something else already
 * joined: alone they would relate every card of a semester to all the others. The card itself,
 * its direct prerequisites and dependents (already arrows in the graph) and its manual links
 * (listed first, apart) never show among the automatic ones.
 */
final class RelatedCards {

    /** How many automatic ones each card shows. */
    static final int SHOWN = 3;

    static final double LINK = 5;
    static final double WORK = 3;
    static final double CITE = 2;
    static final double VIDEO = 3;
    static final double CHANNEL = 1;
    static final double TEXT = 4;
    static final double SIBLING = 1;
    static final double SELECTION = 0.75;
    static final double TYPE = 0.5;
    /** Below this a pair is a coincidence, not a relation. */
    static final double MIN_SCORE = 1;

    private static final Pattern CITE_COMMAND = Pattern.compile("\\\\[a-zA-Z]*cite[a-zA-Z]*\\*?(?:\\[[^]]*])*\\{([^}]*)}");
    private static final Pattern COMMAND = Pattern.compile("\\\\[a-zA-Z@]+\\*?");
    private static final Pattern WORD = Pattern.compile("[\\p{L}][\\p{L}\\p{N}]{2,}");
    private static final Set<String> STOP = Set.of(
            "que", "para", "com", "uma", "por", "dos", "das", "como", "mais", "mas", "foi", "ser", "sao", "seu", "sua",
            "nos", "nas", "pelo", "pela", "este", "esta", "isso", "esse", "essa", "entre", "sobre", "quando", "tem",
            "sem", "tambem", "pode", "cada", "the", "and", "for", "with", "from", "that", "this", "are", "not",
            "begin", "end", "document", "item", "label", "ref", "textbf", "textit", "emph", "section", "subsection");

    /**
     * What the score looks at in one card.
     *
     * @param neighbours its direct prerequisites and dependents
     * @param links      the cards it points to, by a manual link or a reference in the note
     * @param manual     those of the links made by hand, which are listed apart
     * @param works      the keys of its bibliography
     * @param cites      the keys its note cites
     * @param videos     the addresses of its videos
     * @param channels   the channels of its videos
     * @param type       its type, or null
     * @param selections "selection:option" of each selection it has
     */
    record Doc(String id, String title, String text, Set<String> neighbours, Set<String> links, Set<String> manual, Set<String> works,
               Set<String> cites, Set<String> videos, Set<String> channels, String type, Set<String> selections) {
    }

    /** One related card, with why, as "link na nota · 2 obras em comum". */
    record Match(String id, double score, String reason) {
    }

    private RelatedCards() {
    }

    /** The keys cited in a LaTeX note. */
    static Set<String> cites(String text) {
        Set<String> keys = new HashSet<>();
        Matcher m = CITE_COMMAND.matcher(text == null ? "" : text);
        while (m.find()) {
            for (String key : m.group(1).split(",")) {
                if (!key.isBlank()) {
                    keys.add(key.strip());
                }
            }
        }
        return keys;
    }

    /** The automatic Relacionados of every card, up to {@link #SHOWN} each, the strongest first. */
    static Map<String, List<Match>> compute(List<Doc> docs) {
        Map<String, Doc> byId = new LinkedHashMap<>();
        docs.forEach(doc -> byId.put(doc.id(), doc));
        Map<String, Map<String, Pair>> pairs = new HashMap<>();

        for (Doc doc : docs) {
            for (String target : doc.links()) {
                if (byId.containsKey(target)) {
                    pair(pairs, doc.id(), target).add(LINK, "link entre as notas");
                }
            }
        }
        shared(pairs, docs, Doc::works, WORK, "obra em comum", "obras em comum");
        shared(pairs, docs, Doc::cites, CITE, "citação em comum", "citações em comum");
        shared(pairs, docs, Doc::videos, VIDEO, "mesmo vídeo", "mesmos vídeos");
        shared(pairs, docs, Doc::channels, CHANNEL, "mesmo canal", "mesmos canais");
        words(pairs, docs);

        // Boosts only: these never create a pair by themselves.
        for (Map.Entry<String, Map<String, Pair>> row : pairs.entrySet()) {
            Doc a = byId.get(row.getKey());
            for (Map.Entry<String, Pair> cell : row.getValue().entrySet()) {
                Doc b = byId.get(cell.getKey());
                if (a.id().compareTo(b.id()) > 0) {
                    continue;
                }
                Pair p = cell.getValue();
                Pair mirror = pairs.get(b.id()).get(a.id());
                int siblings = Math.min(2, intersection(a.neighbours(), b.neighbours()));
                int selections = intersection(a.selections(), b.selections());
                boolean type = a.type() != null && a.type().equals(b.type());
                for (Pair q : List.of(p, mirror)) {
                    if (siblings > 0) {
                        q.add(SIBLING * siblings, "mesmo pré-requisito");
                    }
                    if (selections > 0) {
                        q.add(SELECTION * selections, "mesma seleção");
                    }
                    if (type) {
                        q.add(TYPE, "mesmo tipo");
                    }
                }
            }
        }

        Map<String, List<Match>> related = new HashMap<>();
        for (Doc doc : docs) {
            Map<String, Pair> row = pairs.getOrDefault(doc.id(), Map.of());
            List<Match> matches = new ArrayList<>();
            row.forEach((other, p) -> {
                if (p.score >= MIN_SCORE && !doc.neighbours().contains(other) && !doc.manual().contains(other)) {
                    matches.add(new Match(other, p.score, p.reason()));
                }
            });
            matches.sort(Comparator.comparingDouble(Match::score).reversed()
                    .thenComparing(m -> byId.get(m.id()).title(), String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(Match::id));
            related.put(doc.id(), List.copyOf(matches.subList(0, Math.min(SHOWN, matches.size()))));
        }
        return related;
    }

    private static void shared(Map<String, Map<String, Pair>> pairs, List<Doc> docs,
                               java.util.function.Function<Doc, Set<String>> values, double weight, String one,
                               String many) {
        Map<String, List<String>> holders = new HashMap<>();
        for (Doc doc : docs) {
            for (String value : values.apply(doc)) {
                holders.computeIfAbsent(value, k -> new ArrayList<>()).add(doc.id());
            }
        }
        Map<String, Map<String, Integer>> counts = new HashMap<>();
        for (List<String> ids : holders.values()) {
            // A value every card shares tells nothing and would cost a pair for each two of them.
            if (ids.size() < 2 || ids.size() > Math.max(12, docs.size() / 5)) {
                continue;
            }
            for (String a : ids) {
                for (String b : ids) {
                    if (a.compareTo(b) < 0) {
                        counts.computeIfAbsent(a, k -> new HashMap<>()).merge(b, 1, Integer::sum);
                    }
                }
            }
        }
        counts.forEach((a, row) -> row.forEach((b, n) ->
                pair(pairs, a, b).add(weight * n, n == 1 ? one : n + " " + many)));
    }

    /** The words the title (twice) and the note have in common, weighed by how rare each is. */
    private static void words(Map<String, Map<String, Pair>> pairs, List<Doc> docs) {
        int n = docs.size();
        List<Map<String, Double>> vectors = new ArrayList<>();
        Map<String, Integer> df = new HashMap<>();
        for (Doc doc : docs) {
            Map<String, Integer> tf = new HashMap<>();
            terms(doc.title(), tf, 2);
            terms(doc.text(), tf, 1);
            Map<String, Double> vector = new HashMap<>();
            tf.forEach((term, count) -> vector.put(term, 1 + Math.log(count)));
            vector.keySet().forEach(term -> df.merge(term, 1, Integer::sum));
            vectors.add(vector);
        }
        int common = Math.max(6, n / 5);
        Map<String, List<int[]>> postings = new HashMap<>();
        List<Map<String, Double>> weighted = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Map<String, Double> vector = new HashMap<>();
            double norm = 0;
            for (Map.Entry<String, Double> e : vectors.get(i).entrySet()) {
                int d = df.get(e.getKey());
                if (d < 2 || d > common) {
                    continue;
                }
                double w = e.getValue() * Math.log((double) n / d);
                vector.put(e.getKey(), w);
                norm += w * w;
            }
            double length = Math.sqrt(norm);
            if (length > 0) {
                vector.replaceAll((term, w) -> w / length);
            }
            weighted.add(vector);
            for (String term : vector.keySet()) {
                postings.computeIfAbsent(term, k -> new ArrayList<>()).add(new int[]{i});
            }
        }
        for (int i = 0; i < n; i++) {
            Map<Integer, Double> dots = new HashMap<>();
            Map<Integer, TreeMap<Double, String>> best = new HashMap<>();
            for (Map.Entry<String, Double> e : weighted.get(i).entrySet()) {
                for (int[] other : postings.get(e.getKey())) {
                    int j = other[0];
                    if (j <= i) {
                        continue;
                    }
                    double product = e.getValue() * weighted.get(j).get(e.getKey());
                    dots.merge(j, product, Double::sum);
                    best.computeIfAbsent(j, k -> new TreeMap<>(Comparator.reverseOrder())).put(product, e.getKey());
                }
            }
            for (Map.Entry<Integer, Double> dot : dots.entrySet()) {
                double score = TEXT * dot.getValue();
                if (score < 0.25) {
                    continue;
                }
                List<String> top = best.get(dot.getKey()).values().stream().limit(2).toList();
                pair(pairs, docs.get(i).id(), docs.get(dot.getKey()).id())
                        .add(score, "termos em comum: " + String.join(", ", top));
            }
        }
    }

    private static void terms(String text, Map<String, Integer> tf, int weight) {
        if (text == null || text.isBlank()) {
            return;
        }
        String plain = Normalizer.normalize(COMMAND.matcher(text).replaceAll(" "), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(java.util.Locale.ROOT);
        Matcher m = WORD.matcher(plain);
        while (m.find()) {
            String word = m.group();
            if (!STOP.contains(word)) {
                tf.merge(word, weight, Integer::sum);
            }
        }
    }

    private static int intersection(Set<String> a, Set<String> b) {
        int count = 0;
        for (String value : a) {
            if (b.contains(value)) {
                count++;
            }
        }
        return count;
    }

    private static Pair pair(Map<String, Map<String, Pair>> pairs, String a, String b) {
        Pair p = pairs.computeIfAbsent(a, k -> new HashMap<>()).computeIfAbsent(b, k -> new Pair());
        // Every signal goes both ways; the mirror is made at once so the boosts find it.
        pairs.computeIfAbsent(b, k -> new HashMap<>()).computeIfAbsent(a, k -> new Pair());
        return new Both(p, pairs.get(b).get(a));
    }

    /** The score of one card for another, and what made it. */
    private static class Pair {
        double score;
        final Map<String, Double> reasons = new LinkedHashMap<>();

        void add(double points, String reason) {
            score += points;
            reasons.merge(reason, points, Double::sum);
        }

        /** The two signals that gave the most. */
        String reason() {
            return reasons.entrySet().stream().sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                    .limit(2).map(Map.Entry::getKey).reduce((x, y) -> x + " · " + y).orElse("");
        }
    }

    /** Adds to a pair and to its mirror alike. */
    private static final class Both extends Pair {
        private final Pair a;
        private final Pair b;

        Both(Pair a, Pair b) {
            this.a = a;
            this.b = b;
        }

        @Override
        void add(double points, String reason) {
            a.add(points, reason);
            if (b != a) {
                b.add(points, reason);
            }
        }
    }
}
