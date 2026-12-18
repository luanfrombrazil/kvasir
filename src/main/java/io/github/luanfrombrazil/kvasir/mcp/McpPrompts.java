package io.github.luanfrombrazil.kvasir.mcp;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The fixed recipes the app offers the AI's client as MCP prompts (M-13): Mapear assunto em
 * trilha, Flashcards deste capítulo and Replanejar pelos meus erros. They cannot be edited.
 */
final class McpPrompts {

    /** One argument of a recipe. */
    record Argument(String name, String description, boolean required) {
    }

    /** One recipe: its text, with {name} where each argument goes. */
    record Prompt(String name, String title, String description, List<Argument> arguments, String text) {
    }

    static final List<Prompt> ALL = List.of(
            new Prompt("mapear-assunto", "Mapear assunto em trilha",
                    "Monta uma trilha de estudo de um assunto: cards, dependências e notas.",
                    List.of(new Argument("assunto", "O assunto a estudar", true),
                            new Argument("trilha", "Id ou nome da trilha que recebe os cards; sem ela, a primeira compartilhada", false),
                            new Argument("material", "Documentos da Biblioteca a usar como base", false)),
                    """
                    Mapeie o assunto "{assunto}" numa trilha do Kvasir{trilha}.
                    1. Use list_tracks e get_track para ver a trilha e os cards que já existem; não repita o que já está lá.
                    2. {material}
                    3. Divida o assunto em Módulos (container) e Assuntos (topic), do básico ao avançado, e ligue cada card aos que ele precisa antes (dependências, sem ciclos).
                    4. Proponha cada card com propose_card, usando draft:<id> para ligar os cards propostos entre si. Dê a cada Assunto uma nota curta com as ideias centrais.
                    5. Use compile_note nas notas .tex e corrija os erros antes de terminar.
                    Tudo fica como proposta no grafo; o usuário aceita ou recusa cada card no app."""),
            new Prompt("flashcards-capitulo", "Flashcards deste capítulo",
                    "Faz um baralho de flashcards a partir de um capítulo de um documento da Biblioteca.",
                    List.of(new Argument("documento", "Caminho do documento na Biblioteca", true),
                            new Argument("capitulo", "Capítulo, ou páginas (por exemplo 12-30)", true),
                            new Argument("card", "Id do card a ligar ao baralho", false)),
                    """
                    Faça flashcards do capítulo {capitulo} de "{documento}".
                    1. Leia o trecho com read_library_document e os grifos com get_highlights; os grifos dizem o que o usuário achou importante.
                    2. Escreva de 10 a 30 flashcards: uma ideia por cartão, pergunta curta, resposta curta. Use cloze para definições e fórmulas.
                    3. {card}
                    Tudo fica como proposta; o usuário aceita ou recusa no app."""),
            new Prompt("replanejar-erros", "Replanejar pelos meus erros",
                    "Lê o progresso de uma trilha e propõe mudanças onde o usuário mais erra.",
                    List.of(new Argument("trilha", "Id ou nome da trilha", true)),
                    """
                    Replaneje a trilha {trilha} pelos erros do usuário.
                    1. Use get_study_progress: veja os flashcards com mais respostas erradas, os cards atrasados e as sessões de foco.
                    2. Ache os assuntos fracos e o que falta antes deles (dependências que não foram estudadas).
                    3. Proponha: cards de revisão para os assuntos fracos (propose_card), mudanças de estado ou de datas nos cards atrasados (propose_card_change), e flashcards novos onde o usuário mais erra (propose_flashcards).
                    4. Não proponha excluir nada sem dizer o motivo.
                    Tudo fica como proposta no grafo; o usuário aceita ou recusa cada mudança no app."""));

    private McpPrompts() {
    }

    /** The answer of prompts/list. */
    static List<Map<String, Object>> list() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Prompt prompt : ALL) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("name", prompt.name());
            entry.put("title", prompt.title());
            entry.put("description", prompt.description());
            entry.put("arguments", prompt.arguments().stream().map(a -> {
                Map<String, Object> argument = new LinkedHashMap<>();
                argument.put("name", a.name());
                argument.put("description", a.description());
                argument.put("required", a.required());
                return argument;
            }).toList());
            list.add(entry);
        }
        return list;
    }

    /** The answer of prompts/get, or null for a name it does not know. */
    static Map<String, Object> get(String name, Map<?, ?> arguments) {
        Prompt prompt = ALL.stream().filter(p -> p.name().equals(name)).findFirst().orElse(null);
        if (prompt == null) {
            return null;
        }
        String text = prompt.text();
        for (Argument argument : prompt.arguments()) {
            Object value = arguments.get(argument.name());
            String given = value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value).strip();
            if (given == null && argument.required()) {
                throw new McpException("Falta o argumento " + argument.name());
            }
            text = text.replace("{" + argument.name() + "}", filled(argument.name(), given));
        }
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", "user");
        message.put("content", Map.of("type", "text", "text", text));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("description", prompt.description());
        result.put("messages", List.of(message));
        return result;
    }

    /** What goes in place of an argument; the optional ones change the step they are in. */
    private static String filled(String name, String given) {
        return switch (name) {
            case "trilha" -> given == null ? "" : " (" + given + ")";
            case "material" -> given == null
                    ? "Veja com list_library se há livros ou apostilas do assunto e leia o sumário dos que houver."
                    : "Use como base: " + given + ". Leia o sumário e os capítulos com read_library_document.";
            case "card" -> given == null
                    ? "Proponha o baralho com propose_deck, ligado ao card do capítulo se houver um; se já houver um baralho dele, use propose_flashcards."
                    : "Proponha o baralho com propose_deck ligado ao card " + given + "; se ele já tiver um baralho, use propose_flashcards.";
            default -> given;
        };
    }
}
