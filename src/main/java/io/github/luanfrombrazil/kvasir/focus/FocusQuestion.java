package io.github.luanfrombrazil.kvasir.focus;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A question of the questionnaire at the end of a session.
 *
 * @param options only for {@link Type#OPTIONS}
 */
public record FocusQuestion(String text, Type type, List<String> options) {

    public enum Type {
        SCALE("Escala de 1 a 5"), OPTIONS("Opções"), TEXT("Texto");

        private final String label;

        Type(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public static final List<FocusQuestion> DEFAULTS = List.of(
            new FocusQuestion("Produtividade", Type.SCALE, List.of()),
            new FocusQuestion("Perdeu o foco?", Type.OPTIONS, List.of("Nenhuma vez", "Poucas vezes", "Muitas vezes")),
            new FocusQuestion("Energia", Type.SCALE, List.of()),
            new FocusQuestion("Comentário", Type.TEXT, List.of()));

    Map<String, Object> toData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("text", text);
        data.put("type", type.name());
        if (!options.isEmpty()) {
            data.put("options", options);
        }
        return data;
    }

    static List<FocusQuestion> listFrom(Object data) {
        if (!(data instanceof List<?> list)) {
            return DEFAULTS;
        }
        List<FocusQuestion> questions = new ArrayList<>();
        for (Object entry : list) {
            if (entry instanceof Map<?, ?> map && map.get("text") instanceof String text) {
                Type type = Type.TEXT;
                for (Type one : Type.values()) {
                    if (one.name().equals(map.get("type"))) {
                        type = one;
                    }
                }
                questions.add(new FocusQuestion(text, type, map.get("options") instanceof List<?> options
                        ? options.stream().map(String::valueOf).toList() : List.of()));
            }
        }
        return List.copyOf(questions);
    }
}
