package io.github.luanfrombrazil.kvasir.mcp;

import io.github.luanfrombrazil.kvasir.json.Json;

import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The tools of the MCP server: reading the visible tracks, the notes, the study and the
 * Biblioteca, and proposing changes, all of which go into the draft (M-2 to M-11). The prompts
 * (ready recipes) are left out until they are decided.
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

        public String firstText() {
            return content.isEmpty() ? "" : String.valueOf(content.getFirst().get("text"));
        }
    }

    private static Map<String, Object> textItem(String text) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("type", "text");
        item.put("text", text);
        return item;
    }

    private record Tool(String name, String title, String description, Map<String, Object> schema, boolean readOnly,
                        Function<Args, Result> run) {
    }

    private final McpAccess access;
    private final Map<String, Tool> tools = new LinkedHashMap<>();

    public McpTools(McpAccess access) {
        this.access = access;
        define();
    }

    /** The definitions for tools/list, always in the same order. */
    public List<Map<String, Object>> list() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Tool tool : tools.values()) {
            Map<String, Object> definition = new LinkedHashMap<>();
            definition.put("name", tool.name());
            definition.put("title", tool.title());
            definition.put("description", tool.description());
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
            return tool.run().apply(new Args(arguments));
        } catch (McpException e) {
            return Result.failure(e.getMessage());
        } catch (RuntimeException e) {
            return Result.failure("Erro: " + e);
        }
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

    private void define() {
        add("list_tracks", "Trilhas", "As trilhas que o usuário liberou para a IA (\"Disponível para agentes\"), com id, nome e número de cards.",
                object(props()), true, a -> Result.data(access.tracks()));
        add("get_track", "Trilha", "Uma trilha: estados, seleções e a árvore dos cards, com estado, forma, dependências e cards internos.",
                object(props("track_id", string("Id da trilha")), "track_id"), true,
                a -> Result.data(access.track(a.text("track_id"))));
        add("get_card", "Card", "Um card: título, propriedades (estado, datas, tarefas…), dependências, links, cards internos e o texto da nota.",
                object(props("card_id", string("Id do card")), "card_id"), true,
                a -> Result.data(access.card(a.text("card_id"))));
        add("read_note", "Nota", "O texto inteiro da nota de um card (.tex ou .md).",
                object(props("card_id", string("Id do card")), "card_id"), true,
                a -> Result.text(access.note(a.text("card_id"))));
        add("search", "Buscar", "Busca cards pelo título e pelo texto da nota nas trilhas visíveis.",
                object(props("query", string("Palavras"), "track_id", string("Só nesta trilha")), "query"), true,
                a -> Result.data(access.search(a.text("query"), a.optional("track_id"))));
        add("get_study_progress", "Progresso de estudo", "O estudo de uma trilha: estados dos cards, datas, histórico de revisão dos flashcards, sessões de foco (pomodoro) e respostas do questionário de foco.",
                object(props("track_id", string("Id da trilha")), "track_id"), true,
                a -> Result.data(access.progress(a.text("track_id"))));
        add("list_library", "Biblioteca", "Os livros, PDFs, slides e artigos da Biblioteca (somente leitura).",
                object(props()), true, a -> Result.data(access.library()));
        add("read_library_document", "Ler documento", "O texto de um documento da Biblioteca: páginas de um PDF ou capítulos de um EPUB, de first a last (começando em 1; no máximo 40 de uma vez).",
                object(props("path", string("Caminho dado por list_library"), "first", integer("Primeira página ou capítulo"),
                        "last", integer("Última página ou capítulo")), "path"), true,
                a -> {
                    int first = a.number("first", 1, 1, Integer.MAX_VALUE);
                    int last = a.number("last", first + 9, first, first + 39);
                    return Result.text(access.libraryText(a.text("path"), first, last));
                });
        add("get_highlights", "Grifos", "Os grifos e as anotações do usuário nos documentos da Biblioteca.",
                object(props("path", string("Só deste documento"))), true,
                a -> Result.data(access.highlights(a.optional("path"))));

        add("propose_card", "Propor card", "Propõe um card novo numa trilha, com nota, estado, forma, dependências, datas e tarefas. Aparece no grafo como card fantasma; o usuário aceita ou recusa no app. Devolve o id da mudança: use \"draft:<id>\" como pai ou dependência de outros cards propostos.",
                object(props("track_id", string("Id da trilha"),
                        "title", string("Título"),
                        "parent_card_id", string("Card cujo grafo interno recebe o novo (ou draft:<id>); sem ele, a raiz da trilha"),
                        "note_format", props("type", "string", "enum", List.of("tex", "md"), "description", "Formato da nota; padrão tex"),
                        "note", string("Texto da nota: o corpo LaTeX (entre \\begin{document} e \\end{document}) ou o Markdown"),
                        "state", string("Id ou nome do estado"),
                        "shape", props("type", "string", "enum", List.of("container", "topic", "task", "note", "video", "project"),
                                "description", "Tipo do card: container (Módulo), topic (Assunto), task (Atividade), note (Nota), video, project"),
                        "dependencies", strings("Ids dos cards (ou draft:<id>) de que este depende"),
                        "dates", items(DATE, "Datas"),
                        "tasks", strings("Tarefas")), "track_id", "title"), false,
                a -> propose(Draft.Kind.CREATE_CARD, a.text("track_id"), a, "title", "parent_card_id", "note_format",
                        "note", "state", "shape", "dependencies", "dates", "tasks"));
        add("propose_card_change", "Propor mudança de card", "Propõe mudar o título, o estado, as dependências, as datas ou as tarefas de um card. Aparece como uma cópia fantasma ao lado do card.",
                object(props("card_id", string("Id do card"),
                        "title", string("Novo título"),
                        "state", string("Id ou nome do novo estado"),
                        "add_dependencies", strings("Dependências a acrescentar"),
                        "remove_dependencies", strings("Dependências a tirar"),
                        "add_dates", items(DATE, "Datas a acrescentar"),
                        "add_tasks", strings("Tarefas a acrescentar")), "card_id"), false,
                a -> propose(Draft.Kind.UPDATE_CARD, null, a, "card_id", "title", "state", "add_dependencies",
                        "remove_dependencies", "add_dates", "add_tasks"));
        add("propose_note", "Propor nota", "Propõe o texto inteiro da nota de um card (ou de um card proposto, draft:<id>). Num .tex, só o corpo do documento. Fica como proposta até o usuário aceitar; use compile_note para ver se compila.",
                object(props("card_id", string("Id do card ou draft:<id>"), "text", string("Texto inteiro da nota")), "card_id", "text"), false,
                a -> {
                    Map<String, Object> fields = new LinkedHashMap<>();
                    fields.put("card", a.text("card_id"));
                    fields.put("text", a.raw("text"));
                    return proposed(access.propose(Draft.Change.of(Draft.Kind.WRITE_NOTE, null, fields)));
                });
        add("propose_delete_card", "Propor exclusão de card", "Propõe excluir um card e a sua nota. O card aparece hachurado até o usuário aceitar ou recusar.",
                object(props("card_id", string("Id do card")), "card_id"), false,
                a -> propose(Draft.Kind.DELETE_CARD, null, a, "card_id"));
        add("propose_state", "Propor estado", "Propõe um estado novo numa trilha. Como os estados feitos pelo usuário, conta como em andamento.",
                object(props("track_id", string("Id da trilha"), "name", string("Nome"),
                        "color", string("Cor, #RRGGBB")), "track_id", "name"), false,
                a -> propose(Draft.Kind.CREATE_STATE, a.text("track_id"), a, "name", "color"));
        add("propose_deck", "Propor baralho", "Propõe um baralho de flashcards numa trilha, ligado a cards. Aceitar o baralho aceita todos os seus flashcards.",
                object(props("track_id", string("Id da trilha"), "name", string("Nome do baralho"),
                        "card_ids", strings("Cards ligados ao baralho (ou draft:<id>)"),
                        "flashcards", items(FLASHCARD, "Os flashcards")), "track_id", "name", "flashcards"), false,
                a -> propose(Draft.Kind.CREATE_DECK, a.text("track_id"), a, "name", "card_ids", "flashcards"));
        add("propose_flashcards", "Propor flashcards", "Propõe flashcards novos num baralho que já existe. Cada um aparece na página do baralho para aceitar ou recusar.",
                object(props("deck_id", string("Id do baralho"),
                        "flashcards", items(FLASHCARD, "Os flashcards")), "deck_id", "flashcards"), false,
                a -> propose(Draft.Kind.ADD_FLASHCARDS, null, a, "deck_id", "flashcards"));
        add("propose_delete_deck", "Propor exclusão de baralho", "Propõe excluir um baralho. Fica como proposta até o usuário aceitar ou recusar.",
                object(props("deck_id", string("Id do baralho")), "deck_id"), false,
                a -> propose(Draft.Kind.DELETE_DECK, null, a, "deck_id"));
        add("get_draft", "Rascunho", "As propostas que esperam o usuário aceitar ou recusar.",
                object(props()), true, a -> Result.data(access.draft()));
        add("withdraw_proposal", "Retirar proposta", "Retira uma proposta (e as que dependem dela), ou todas sem change_id.",
                object(props("change_id", string("Id da mudança"))), false,
                a -> {
                    access.withdraw(a.optional("change_id"));
                    return Result.text("Retirada.");
                });
        add("compile_note", "Compilar nota", "Compila um .tex à parte dos arquivos reais: a nota proposta para o card, ou a nota do card, ou o text dado. Devolve os erros e as primeiras páginas do PDF como imagens.",
                object(props("card_id", string("Id do card ou draft:<id>"), "text", string("Corpo LaTeX a compilar em vez da nota"),
                        "max_pages", integer("Quantas páginas devolver como imagem (1 a 6; padrão 2)")), "card_id"), true,
                a -> compiled(access.compile(a.text("card_id"), a.has("text") ? a.raw("text") : null,
                        a.number("max_pages", 2, 1, 6))));
    }

    private void add(String name, String title, String description, Map<String, Object> schema, boolean readOnly,
                     Function<Args, Result> run) {
        tools.put(name, new Tool(name, title, description, schema, readOnly, run));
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
