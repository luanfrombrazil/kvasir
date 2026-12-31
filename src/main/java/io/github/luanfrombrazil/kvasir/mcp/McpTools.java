package io.github.luanfrombrazil.kvasir.mcp;

import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.card.NoteColor;
import io.github.luanfrombrazil.kvasir.json.Json;

import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The tools of the MCP server: reading the visible tracks, the notes, the study and the
 * Biblioteca, and proposing changes, all of which go into the draft (M-2 to M-11). A card is
 * proposed by the tool of its type, with only the fields the type shows (M-28). The descriptions
 * are those of McpTexts, which the user may change (M-37).
 */
public final class McpTools {

    /** What a tool gave: its content (text and images) and whether it is an error. */
    public record Result(List<Map<String, Object>> content, boolean error, Object structured) {

        static Result text(String text) {
            return new Result(List.of(textItem(text)), false, null);
        }

        static Result data(Object data) {
            return new Result(List.of(textItem(Json.write(data, true))), false, data instanceof Map ? data : Map.of("items", data));
        }

        static Result failure(String text) {
            return new Result(List.of(textItem(text)), true, null);
        }

        public Map<String, Object> toData() {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("content", content);
            if (structured != null) {
                data.put("structuredContent", structured);
            }
            data.put("isError", error);
            return data;
        }

    }

    private static Map<String, Object> textItem(String text) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("type", "text");
        item.put("text", text);
        return item;
    }

    /** The longest title or name a proposal may have. */
    static final int MAX_TITLE = 300;

    private record Tool(String name, String title, Map<String, Object> schema, boolean readOnly,
                        Function<Args, Result> run) {
    }

    private final McpAccess access;
    private final McpTexts texts;
    private final Map<String, Tool> tools = new LinkedHashMap<>();

    public McpTools(McpAccess access) {
        this(access, McpTexts.defaults());
    }

    public McpTools(McpAccess access, McpTexts texts) {
        this.access = access;
        this.texts = texts;
        define();
    }

    /** What the AI reads: the instructions, the descriptions and the recipes, as the user left them. */
    public McpTexts texts() {
        return texts;
    }

    /** The definitions for tools/list, always in the same order. */
    public List<Map<String, Object>> list() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Tool tool : tools.values()) {
            Map<String, Object> definition = new LinkedHashMap<>();
            definition.put("name", tool.name());
            definition.put("title", tool.title());
            definition.put("description", texts.tool(tool.name()));
            definition.put("inputSchema", tool.schema());
            Map<String, Object> annotations = new LinkedHashMap<>();
            annotations.put("readOnlyHint", tool.readOnly());
            annotations.put("destructiveHint", false);
            annotations.put("openWorldHint", false);
            definition.put("annotations", annotations);
            list.add(definition);
        }
        return list;
    }

    /** Runs a tool; null when there is none of the name. */
    public Result call(String name, Map<?, ?> arguments) {
        Tool tool = tools.get(name);
        if (tool == null) {
            return null;
        }
        try {
            // An argument the tool does not have is refused: read wrong, it would be ignored and the
            // call would do something else (a misspelled change_id once withdrew the whole draft).
            if (tool.schema().get("properties") instanceof Map<?, ?> known && arguments != null) {
                List<String> unknown = arguments.keySet().stream().map(String::valueOf)
                        .filter(key -> !known.containsKey(key)).sorted().toList();
                if (!unknown.isEmpty()) {
                    return Result.failure("Argumento desconhecido em " + name + ": " + String.join(", ", unknown)
                            + ". Os argumentos são: " + String.join(", ", known.keySet().stream().map(String::valueOf).toList()));
                }
            }
            Map<?, ?> given = arguments == null ? Map.of() : arguments;
            if (tool.schema().get("required") instanceof List<?> required) {
                for (Object key : required) {
                    Object value = given.get(key);
                    if (value == null || value instanceof String text && text.isBlank()) {
                        return Result.failure("Falta o argumento " + key);
                    }
                }
            }
            // A title or a name is a line, not a text: past this it would break the cards and the bars.
            String tooLong = tooLong(given);
            if (tooLong != null) {
                return Result.failure("O argumento " + tooLong + " passa de " + MAX_TITLE + " caracteres");
            }
            // A list given as one text (tasks: "a, b") would be dropped quietly.
            if (tool.schema().get("properties") instanceof Map<?, ?> known) {
                for (var entry : given.entrySet()) {
                    if (known.get(entry.getKey()) instanceof Map<?, ?> property && "array".equals(property.get("type"))
                            && entry.getValue() != null && !(entry.getValue() instanceof List<?>)) {
                        return Result.failure("O argumento " + entry.getKey() + " é uma lista: use [\"...\", \"...\"]");
                    }
                }
            }
            return tool.run().apply(new Args(given));
        } catch (McpException e) {
            return Result.failure(e.getMessage());
        } catch (RuntimeException e) {
            return Result.failure("Erro: " + e);
        }
    }

    /** The first title or name past the limit, at any depth (the name of a date, the title of a work), or null. */
    private static String tooLong(Object value) {
        if (value instanceof Map<?, ?> map) {
            for (var entry : map.entrySet()) {
                if (("title".equals(entry.getKey()) || "name".equals(entry.getKey()))
                        && entry.getValue() instanceof String line && line.strip().length() > MAX_TITLE) {
                    return String.valueOf(entry.getKey());
                }
                String inside = tooLong(entry.getValue());
                if (inside != null) {
                    return entry.getKey() + "." + inside;
                }
            }
        } else if (value instanceof List<?> list) {
            for (Object item : list) {
                String inside = tooLong(item);
                if (inside != null) {
                    return inside;
                }
            }
        }
        return null;
    }

    /** A yes of a call: true, or the text "true", as some clients send it. */
    static boolean isTrue(Object value) {
        return Boolean.TRUE.equals(value) || value instanceof String text && text.strip().equalsIgnoreCase("true");
    }

    /** The arguments of a call, checked as they are read. */
    static final class Args {
        private final Map<?, ?> values;

        Args(Map<?, ?> values) {
            this.values = values;
        }

        String text(String key) {
            Object value = values.get(key);
            if (!(value instanceof String s) || s.isBlank()) {
                throw new McpException("Falta o argumento " + key);
            }
            return s.strip();
        }

        String optional(String key) {
            return values.get(key) instanceof String s && !s.isBlank() ? s.strip() : null;
        }

        String raw(String key) {
            Object value = values.get(key);
            if (!(value instanceof String s)) {
                throw new McpException("Falta o argumento " + key);
            }
            return s;
        }

        int number(String key, int fallback, int min, int max) {
            Object value = values.get(key);
            int n = value instanceof Number number ? number.intValue() : fallback;
            return Math.clamp(n, min, max);
        }

        List<Object> list(String key) {
            Object value = values.get(key);
            if (value == null) {
                return List.of();
            }
            if (!(value instanceof List<?> list)) {
                throw new McpException(key + " deve ser uma lista");
            }
            return new ArrayList<>(list);
        }

        boolean has(String key) {
            return values.containsKey(key) && values.get(key) != null;
        }
    }

    // Schemas

    private static Map<String, Object> object(Map<String, Object> properties, String... required) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        if (required.length > 0) {
            schema.put("required", List.of(required));
        }
        schema.put("additionalProperties", false);
        return schema;
    }

    private static Map<String, Object> props(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], pairs[i + 1]);
        }
        return map;
    }

    private static Map<String, Object> string(String description) {
        return props("type", "string", "description", description);
    }

    private static Map<String, Object> integer(String description) {
        return props("type", "integer", "description", description);
    }

    private static Map<String, Object> strings(String description) {
        return props("type", "array", "items", Map.of("type", "string"), "description", description);
    }

    private static Map<String, Object> items(Map<String, Object> item, String description) {
        return props("type", "array", "items", item, "description", description);
    }

    private static final Map<String, Object> DATE = object(props(
            "name", string("Nome da data, como Prova ou Entrega"),
            "day", string("Dia, AAAA-MM-DD"),
            "time", string("Hora, HH:MM; sem ela, o dia todo"),
            "end", string("Hora do fim, HH:MM")), "name", "day");

    private static final Map<String, Object> FLASHCARD = object(props(
            "type", props("type", "string", "enum", List.of("basic", "cloze", "type-answer"),
                    "description", "basic: frente e verso; cloze: cada {trecho} da frente é uma lacuna; type-answer: resposta digitada"),
            "front", string("Frente (ou o texto com as lacunas)"),
            "back", string("Verso ou resposta")), "front");

    private static final Map<String, Object> WORK = object(props(
            "path", string("Caminho dado por list_library, quando o livro está na Biblioteca"),
            "title", string("Título do livro; obrigatório quando ele não está na Biblioteca"),
            "author", string("Autor"),
            "main", props("type", "boolean", "description", "Se é o livro principal do card")));

    /** The fields every type has, besides its own. */
    private static Map<String, Object> common(Object... own) {
        Map<String, Object> properties = props(
                "track_id", string("Id da trilha"),
                "title", string("Título"),
                "parent_card_id", string("Módulo cujo grafo recebe o card (ou draft:<id>); sem ele, a raiz da trilha"),
                "dependencies", strings("Ids dos cards (ou draft:<id>) que vêm antes deste"));
        properties.putAll(props(own));
        properties.put("text", string("Texto livre do card"));
        return properties;
    }

    private static Object[] study(boolean tasks) {
        List<Object> pairs = new ArrayList<>(List.of(
                "state", string("Id ou nome do estado"),
                "dates", items(DATE, "Datas, como o período ou a entrega")));
        if (tasks) {
            pairs.addAll(List.of("tasks", strings("Tarefas: passos de estudo e subtópicos pequenos")));
        }
        pairs.addAll(List.of(
                "bibliography", items(WORK, "Livros de referência"),
                "videos", strings("Links de vídeos do YouTube")));
        return pairs.toArray();
    }

    private static final Map<String, Object> NOTE = string(
            "Texto da nota: o corpo LaTeX (entre \\begin{document} e \\end{document}) ou o Markdown");
    private static final Map<String, Object> NOTE_FORMAT = props("type", "string", "enum", List.of("tex", "md"),
            "description", "Formato da nota; padrão o da trilha");

    private static final String[] CARD_KEYS = {"title", "parent_card_id", "dependencies", "text", "state", "dates",
            "tasks", "bibliography", "videos", "note", "note_format", "color", "repository_url"};

    private void define() {
        add("list_tracks", "Trilhas", object(props()), true, a -> Result.data(access.tracks()));
        add("get_track", "Trilha", object(props("track_id", string("Id da trilha")), "track_id"), true,
                a -> Result.data(access.track(a.text("track_id"))));
        add("get_card", "Card", object(props("card_id", string("Id do card")), "card_id"), true,
                a -> Result.data(access.card(a.text("card_id"))));
        add("read_note", "Nota", object(props("card_id", string("Id do card")), "card_id"), true,
                a -> Result.text(access.note(a.text("card_id"))));
        add("search", "Buscar", object(props("query", string("Palavras"), "track_id", string("Só nesta trilha")), "query"), true,
                a -> Result.data(access.search(a.text("query"), a.optional("track_id"))));
        add("get_study_progress", "Progresso de estudo", object(props("track_id", string("Id da trilha")), "track_id"), true,
                a -> Result.data(access.progress(a.text("track_id"))));
        add("list_library", "Biblioteca", object(props()), true, a -> Result.data(access.library()));
        add("read_library_document", "Ler documento",
                object(props("path", string("Caminho dado por list_library"), "first", integer("Primeira página ou capítulo, a partir de 1"),
                        "last", integer("Última página ou capítulo; no máximo 40 de uma vez")), "path"), true,
                a -> {
                    int first = a.number("first", 1, 1, Integer.MAX_VALUE);
                    int last = a.number("last", first + 9, first, first + 39);
                    return Result.text(access.libraryText(a.text("path"), first, last));
                });
        add("get_highlights", "Grifos", object(props("path", string("Só deste documento"))), true,
                a -> Result.data(access.highlights(a.optional("path"))));

        // One tool for each type (M-28)
        add("propose_module", "Propor Módulo", object(common(study(true)), "track_id", "title"), false,
                a -> proposeCard(CardShape.CONTAINER, a));
        add("propose_video", "Propor Vídeo", object(common(join(
                new Object[]{"video_url", string("Link do vídeo no YouTube")}, study(false))), "track_id", "video_url"), false,
                a -> proposeCard(CardShape.VIDEO, a));
        add("propose_topic", "Propor Assunto", object(common(join(study(true),
                new Object[]{"note", NOTE, "note_format", NOTE_FORMAT})), "track_id", "title"), false,
                a -> proposeCard(CardShape.TOPIC, a));
        add("propose_activity", "Propor Atividade", object(common(join(study(true),
                new Object[]{"note", NOTE, "note_format", NOTE_FORMAT})), "track_id", "title"), false,
                a -> proposeCard(CardShape.TASK, a));
        add("propose_note_card", "Propor Nota", object(common(
                "note", string("Texto da nota"),
                "color", props("type", "string", "enum", java.util.Arrays.stream(NoteColor.values()).map(NoteColor::key).toList(),
                        "description", "Cor")), "track_id", "title", "note"), false,
                a -> proposeCard(CardShape.NOTE, a));
        add("propose_project", "Propor Projeto", object(common(
                "repository_url", string("Link do repositório no GitHub"),
                "tasks", strings("Tarefas do projeto")), "track_id", "repository_url"), false,
                a -> proposeCard(CardShape.PROJECT, a));

        add("propose_card_change", "Propor mudança de card",
                object(props("card_id", string("Id do card"),
                        "title", string("Novo título"),
                        "state", string("Id ou nome do novo estado"),
                        "add_dependencies", strings("Dependências a acrescentar"),
                        "remove_dependencies", strings("Dependências a tirar"),
                        "add_dates", items(DATE, "Datas a acrescentar"),
                        "add_tasks", strings("Tarefas a acrescentar"),
                        "add_bibliography", items(WORK, "Livros a acrescentar à bibliografia"),
                        "add_videos", strings("Links de vídeos a acrescentar"),
                        "text", string("Um texto livre a acrescentar ao card")), "card_id"), false,
                a -> propose(Draft.Kind.UPDATE_CARD, null, a, "card_id", "title", "state", "add_dependencies",
                        "remove_dependencies", "add_dates", "add_tasks", "add_bibliography", "add_videos", "text"));
        add("propose_note", "Propor nota",
                object(props("card_id", string("Id do card ou draft:<id>"), "text", string("Texto inteiro da nota; num .tex, só o corpo do documento")), "card_id", "text"), false,
                a -> {
                    Map<String, Object> fields = new LinkedHashMap<>();
                    fields.put("card", a.text("card_id"));
                    fields.put("text", a.raw("text"));
                    return proposed(access.propose(Draft.Change.of(Draft.Kind.WRITE_NOTE, null, fields)));
                });
        add("propose_delete_card", "Propor exclusão de card",
                object(props("card_id", string("Id do card")), "card_id"), false,
                a -> propose(Draft.Kind.DELETE_CARD, null, a, "card_id"));
        add("propose_state", "Propor estado",
                object(props("track_id", string("Id da trilha"), "name", string("Nome"),
                        "color", string("Cor, #RRGGBB"),
                        "category", props("type", "string", "enum", List.of("blocked", "available", "in-progress", "done"),
                                "description", "Como o estado conta: blocked, available, in-progress (padrão) ou done")),
                        "track_id", "name"), false,
                a -> propose(Draft.Kind.CREATE_STATE, a.text("track_id"), a, "name", "color", "category"));
        add("propose_deck", "Propor baralho",
                object(props("track_id", string("Id da trilha"), "name", string("Nome do baralho"),
                        "card_ids", strings("Cards ligados ao baralho (ou draft:<id>)"),
                        "flashcards", items(FLASHCARD, "Os flashcards")), "track_id", "name", "flashcards"), false,
                a -> propose(Draft.Kind.CREATE_DECK, a.text("track_id"), a, "name", "card_ids", "flashcards"));
        add("propose_flashcards", "Propor flashcards",
                object(props("deck_id", string("Id do baralho"),
                        "flashcards", items(FLASHCARD, "Os flashcards")), "deck_id", "flashcards"), false,
                a -> propose(Draft.Kind.ADD_FLASHCARDS, null, a, "deck_id", "flashcards"));
        add("propose_delete_deck", "Propor exclusão de baralho",
                object(props("deck_id", string("Id do baralho")), "deck_id"), false,
                a -> propose(Draft.Kind.DELETE_DECK, null, a, "deck_id"));
        add("get_draft", "Rascunho", object(props()), true, a -> Result.data(access.draft()));
        add("withdraw_proposal", "Retirar proposta",
                object(props("change_id", string("Id da mudança a retirar"),
                        "all", props("type", "boolean", "description", "true para retirar todo o rascunho, sem change_id"))), false,
                a -> {
                    String change = a.optional("change_id");
                    boolean all = isTrue(a.values.get("all"));
                    if (change == null && !all) {
                        throw new McpException("Diga change_id, ou all: true para retirar todo o rascunho");
                    }
                    if (change != null && all) {
                        throw new McpException("Use change_id ou all, não os dois");
                    }
                    access.withdraw(change);
                    return Result.text(all ? "Rascunho retirado." : "Retirada.");
                });
        add("compile_note", "Compilar nota",
                object(props("card_id", string("Id do card ou draft:<id>"), "text", string("Corpo LaTeX a compilar em vez da nota"),
                        "max_pages", integer("Quantas páginas devolver como imagem (1 a 6; padrão 2)")), "card_id"), true,
                a -> compiled(access.compile(a.text("card_id"), a.has("text") ? a.raw("text") : null,
                        a.number("max_pages", 2, 1, 6))));
    }

    private static Object[] join(Object[] first, Object[] second) {
        Object[] all = java.util.Arrays.copyOf(first, first.length + second.length);
        System.arraycopy(second, 0, all, first.length, second.length);
        return all;
    }

    /** A new card of that type: the link of a Vídeo is its first video. */
    private Result proposeCard(CardShape shape, Args a) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("shape", shape.key());
        for (String key : CARD_KEYS) {
            if (a.has(key)) {
                fields.put(field(key), a.values.get(key));
            }
        }
        if (shape == CardShape.VIDEO) {
            List<Object> videos = new ArrayList<>();
            videos.add(a.text("video_url"));
            a.list("videos").stream().filter(v -> !String.valueOf(v).strip().equals(a.text("video_url"))).forEach(videos::add);
            fields.put("videos", videos);
        }
        return proposed(access.propose(Draft.Change.of(Draft.Kind.CREATE_CARD, a.text("track_id"), fields)));
    }

    private void add(String name, String title, Map<String, Object> schema, boolean readOnly,
                     Function<Args, Result> run) {
        tools.put(name, new Tool(name, title, schema, readOnly, run));
    }

    /** The arguments, under the names the draft keeps (without "_id"), as the change's fields. */
    private Result propose(Draft.Kind kind, String trackId, Args a, String... keys) {
        Map<String, Object> fields = new LinkedHashMap<>();
        for (String key : keys) {
            if (a.has(key)) {
                fields.put(field(key), a.values.get(key));
            }
        }
        if (kind == Draft.Kind.UPDATE_CARD && fields.size() <= 1) {
            throw new McpException("Nada a mudar");
        }
        return proposed(access.propose(Draft.Change.of(kind, trackId, fields)));
    }

    private static String field(String key) {
        return switch (key) {
            case "card_id" -> "card";
            case "deck_id" -> "deck";
            case "parent_card_id" -> "parent";
            case "note_format" -> "format";
            case "card_ids" -> "cards";
            case "add_dependencies" -> "addDependencies";
            case "remove_dependencies" -> "removeDependencies";
            case "add_dates" -> "addDates";
            case "add_tasks" -> "addTasks";
            case "add_videos" -> "addVideos";
            case "add_bibliography" -> "addBibliography";
            case "repository_url" -> "repository";
            default -> key;
        };
    }

    private static Result proposed(Map<String, Object> change) {
        Map<String, Object> data = new LinkedHashMap<>(change);
        data.put("reference", Draft.REFERENCE + change.get("id"));
        data.put("status", "Proposta, esperando o usuário aceitar ou recusar no app.");
        return Result.data(data);
    }

    private static Result compiled(McpAccess.Compiled compiled) {
        List<Map<String, Object>> content = new ArrayList<>();
        StringBuilder text = new StringBuilder(compiled.ok() ? "Compilou: " + compiled.pageCount() + " página(s)."
                : "Não compilou.");
        compiled.problems().forEach(problem -> text.append("\n").append(problem));
        content.add(textItem(text.toString()));
        for (byte[] page : compiled.pages()) {
            Map<String, Object> image = new LinkedHashMap<>();
            image.put("type", "image");
            image.put("data", Base64.getEncoder().encodeToString(page));
            image.put("mimeType", "image/png");
            content.add(image);
        }
        return new Result(content, !compiled.ok(), null);
    }
}
