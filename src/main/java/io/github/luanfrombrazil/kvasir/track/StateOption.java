package io.github.luanfrombrazil.kvasir.track;

import java.util.Set;

/**
 * One of the states a card of a track can have. The automatic rules only look at the category.
 * The four base states (Bloqueado, Disponível, Em andamento e Concluído) keep their category even
 * when renamed or recolored, and never go; a state made by the user counts as in progress.
 */
public record StateOption(String id, String name, String color, Category category) {

    public enum Category {
        BLOCKED, AVAILABLE, IN_PROGRESS, DONE
    }

    /** The ids of the base states, the same in every track. */
    public static final Set<String> BASE = Set.of("blocked", "available", "in-progress", "done");

    /** One of the four base states, which are not deleted and keep their category. */
    public boolean base() {
        return BASE.contains(id);
    }
}
