package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.card.CardShape;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Configurações › Ações (D-118): what the double click and Enter do on each type of card, on a
 * file and on a deck. Every card opens its note unless the user picks otherwise.
 */
final class CardActions {

    enum Action {
        OPEN_NOTE("Abrir nota"), OPEN_INNER("Abrir grafo interno"), EXPAND("Expandir"),
        MARK_DONE("Marcar como feita"), PLAY_VIDEO("Tocar vídeo"), OPEN_REPOSITORY("Abrir repositório"),
        OPEN_IN_APP("Abrir no app"), OPEN_OUTSIDE("Abrir com o programa padrão"),
        OPEN_DECK("Abrir baralho"), STUDY("Estudar");

        private final String title;

        Action(String title) {
            this.title = title;
        }

        String title() {
            return title;
        }

        String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** What is double clicked, in the order of the page; the first option is the default. */
    enum Target {
        CONTAINER("Módulo", Action.OPEN_NOTE, Action.OPEN_INNER, Action.EXPAND),
        TOPIC("Assunto", Action.OPEN_NOTE, Action.EXPAND),
        TASK("Atividade", Action.OPEN_NOTE, Action.EXPAND, Action.MARK_DONE),
        NOTE("Nota", Action.OPEN_NOTE, Action.EXPAND),
        VIDEO("Vídeo", Action.OPEN_NOTE, Action.PLAY_VIDEO, Action.EXPAND),
        PROJECT("Projeto", Action.OPEN_NOTE, Action.OPEN_REPOSITORY, Action.EXPAND),
        FILE("Arquivo", Action.OPEN_IN_APP, Action.OPEN_OUTSIDE),
        DECK("Baralho", Action.OPEN_DECK, Action.STUDY);

        private final String title;
        private final List<Action> options;

        Target(String title, Action... options) {
            this.title = title;
            this.options = List.of(options);
        }

        String title() {
            return title;
        }

        List<Action> options() {
            return options;
        }

        String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        static Target of(CardShape shape) {
            return switch (shape == null ? CardShape.TOPIC : shape) {
                case CONTAINER -> CONTAINER;
                case TASK -> TASK;
                case NOTE -> NOTE;
                case VIDEO -> VIDEO;
                case PROJECT -> PROJECT;
                default -> TOPIC;
            };
        }
    }

    private static final Map<Target, Action> chosen = new EnumMap<>(Target.class);

    private CardActions() {
    }

    static Action of(Target target) {
        return chosen.getOrDefault(target, target.options().getFirst());
    }

    static void set(Target target, Action action) {
        if (target.options().contains(action)) {
            chosen.put(target, action);
        }
    }

    /** Only what differs from the default is written. */
    static Map<String, String> toData() {
        Map<String, String> data = new LinkedHashMap<>();
        for (Target target : Target.values()) {
            if (of(target) != target.options().getFirst()) {
                data.put(target.key(), of(target).key());
            }
        }
        return data;
    }

    /** Reads what {@link #toData} wrote; anything unknown, or not offered for that target, is the default. */
    static void load(Object data) {
        chosen.clear();
        if (!(data instanceof Map<?, ?> map)) {
            return;
        }
        for (Target target : Target.values()) {
            if (map.get(target.key()) instanceof String key) {
                for (Action action : target.options()) {
                    if (action.key().equals(key)) {
                        chosen.put(target, action);
                    }
                }
            }
        }
    }
}
