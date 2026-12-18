package io.github.luanfrombrazil.kvasir.mcp;

import io.github.luanfrombrazil.kvasir.vault.Vault;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What came from the AI and was accepted (M-14): the ids of the cards, decks and flashcards, kept
 * in .kvasir/ai/origin.yaml and nowhere on screen. The search filters by it (Origem: IA).
 */
public final class AiOrigin {

    static final String DATA = "ai/origin";
    public static final String CARDS = "cards";
    public static final String DECKS = "decks";
    public static final String FLASHCARDS = "flashcards";

    private AiOrigin() {
    }

    /** The ids kept under one of {@link #CARDS}, {@link #DECKS} or {@link #FLASHCARDS}. */
    public static Set<String> of(Vault vault, String kind) {
        try {
            Object ids = vault.readData(DATA).get(kind);
            Set<String> found = new LinkedHashSet<>();
            if (ids instanceof Collection<?> list) {
                list.forEach(id -> found.add(String.valueOf(id)));
            }
            return found;
        } catch (IOException | RuntimeException e) {
            return Set.of();
        }
    }

    static void add(Vault vault, String kind, Collection<String> ids) throws IOException {
        if (ids.isEmpty()) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>(vault.readData(DATA));
        Set<String> kept = of(vault, kind);
        kept.addAll(ids);
        data.put(kind, new ArrayList<>(kept));
        vault.saveData(DATA, data);
    }

    static void add(Vault vault, String kind, String id) throws IOException {
        add(vault, kind, List.of(id));
    }
}
