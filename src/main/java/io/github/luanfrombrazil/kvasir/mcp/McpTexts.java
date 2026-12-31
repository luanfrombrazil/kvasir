package io.github.luanfrombrazil.kvasir.mcp;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the AI reads about the app: the general instructions, the description of each tool and
 * the recipes (M-37). Each has a default here; the user's own version, kept by the Store, takes
 * its place until it is restored. In a recipe, {name} is an argument the client asks for and
 * {name?} one it may leave out: the lines of an optional argument left out are dropped.
 */
public final class McpTexts {

    /** One recipe, offered to the client as an MCP prompt. */
    public record Recipe(String name, String title, String description, String text) {

        /** The arguments, in the order they first show in the text; true when required. */
        public Map<String, Boolean> arguments() {
            Map<String, Boolean> arguments = new LinkedHashMap<>();
            Matcher m = ARGUMENT.matcher(text);
            while (m.find()) {
                boolean required = m.group(2) == null;
                arguments.merge(m.group(1), required, Boolean::logicalOr);
            }
            return arguments;
        }

        Map<String, Object> toData() {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("name", name);
            data.put("title", title);
            data.put("description", description);
            data.put("text", text);
            return data;
        }

        static Recipe of(Object data) {
            if (data instanceof Map<?, ?> map && map.get("name") instanceof String name && !name.isBlank()) {
                return new Recipe(name.strip(), text(map.get("title"), name), text(map.get("description"), ""),
                        text(map.get("text"), ""));
            }
            return null;
        }

        private static String text(Object value, String fallback) {
            return value instanceof String s ? s : fallback;
        }
    }

    /** Where the user's versions live: a map of instructions, tools (name to text) and recipes. */
    public interface Store {
        Map<String, Object> read();

        void write(Map<String, Object> data);
    }

    static final Pattern ARGUMENT = Pattern.compile("\\{([a-zA-Z][a-zA-Z0-9_-]*)(\\?)?}");

    private static final String INSTRUCTIONS_KEY = "instructions";
    private static final String TOOLS_KEY = "tools";
    private static final String RECIPES_KEY = "recipes";

    private final Store store;

    public McpTexts(Store store) {
        this.store = store;
    }

    /** Only the defaults, kept nowhere: for tests. */
    public static McpTexts defaults() {
        Map<String, Object> kept = new LinkedHashMap<>();
        return new McpTexts(new Store() {
            @Override
            public Map<String, Object> read() {
                return kept;
            }

            @Override
            public void write(Map<String, Object> data) {
                kept.clear();
                kept.putAll(data);
            }
        });
    }

    // Instructions

    public String instructions() {
        return store.read().get(INSTRUCTIONS_KEY) instanceof String s && !s.isBlank() ? s : INSTRUCTIONS;
    }

    /** The user's instructions; null or the default restores the default. */
    public void setInstructions(String text) {
        Map<String, Object> data = new LinkedHashMap<>(store.read());
        if (text == null || text.isBlank() || text.strip().equals(INSTRUCTIONS.strip())) {
            data.remove(INSTRUCTIONS_KEY);
        } else {
            data.put(INSTRUCTIONS_KEY, text);
        }
        store.write(data);
    }

    public boolean instructionsChanged() {
        return store.read().containsKey(INSTRUCTIONS_KEY);
    }

    // Tools

    /** The description of a tool, the user's or the default. */
    public String tool(String name) {
        if (store.read().get(TOOLS_KEY) instanceof Map<?, ?> tools && tools.get(name) instanceof String s && !s.isBlank()) {
            return s;
        }
        return TOOLS.getOrDefault(name, "");
    }

    public boolean toolChanged(String name) {
        return store.read().get(TOOLS_KEY) instanceof Map<?, ?> tools && tools.containsKey(name);
    }

    /** The user's description of a tool; null or the default restores the default. */
    public void setTool(String name, String text) {
        Map<String, Object> data = new LinkedHashMap<>(store.read());
        Map<String, Object> tools = new LinkedHashMap<>();
        if (data.get(TOOLS_KEY) instanceof Map<?, ?> kept) {
            kept.forEach((k, v) -> tools.put(String.valueOf(k), v));
        }
        if (text == null || text.isBlank() || text.strip().equals(TOOLS.getOrDefault(name, "").strip())) {
            tools.remove(name);
        } else {
            tools.put(name, text);
        }
        if (tools.isEmpty()) {
            data.remove(TOOLS_KEY);
        } else {
            data.put(TOOLS_KEY, tools);
        }
        store.write(data);
    }

    /** The tools whose description may be changed, in the order the server lists them. */
    public static Set<String> toolNames() {
        return TOOLS.keySet();
    }

    // Recipes

    public List<Recipe> recipes() {
        if (store.read().get(RECIPES_KEY) instanceof List<?> kept) {
            List<Recipe> recipes = new ArrayList<>();
            Set<String> names = new LinkedHashSet<>();
            for (Object item : kept) {
                Recipe recipe = Recipe.of(item);
                if (recipe != null && names.add(recipe.name())) {
                    recipes.add(recipe);
                }
            }
            return recipes;
        }
        return RECIPES;
    }

    public boolean recipesChanged() {
        return store.read().containsKey(RECIPES_KEY);
    }

    /** The user's recipes, all of them; null restores the defaults. */
    public void setRecipes(List<Recipe> recipes) {
        Map<String, Object> data = new LinkedHashMap<>(store.read());
        if (recipes == null || recipes.equals(RECIPES)) {
            data.remove(RECIPES_KEY);
        } else {
            data.put(RECIPES_KEY, recipes.stream().map(Recipe::toData).toList());
        }
        store.write(data);
    }

    /** The default of a recipe of that name, or null for one the user made. */
    public static Recipe defaultRecipe(String name) {
        return RECIPES.stream().filter(r -> r.name().equals(name)).findFirst().orElse(null);
    }

    // The answers of prompts/list and prompts/get

    List<Map<String, Object>> promptList() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Recipe recipe : recipes()) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("name", recipe.name());
            entry.put("title", recipe.title());
            entry.put("description", recipe.description());
            List<Map<String, Object>> arguments = new ArrayList<>();
            recipe.arguments().forEach((name, required) -> {
                Map<String, Object> argument = new LinkedHashMap<>();
                argument.put("name", name);
                argument.put("required", required);
                arguments.add(argument);
            });
            entry.put("arguments", arguments);
            list.add(entry);
        }
        return list;
    }

    /** The answer of prompts/get, or null for a name it does not know. */
    Map<String, Object> prompt(String name, Map<?, ?> given) {
        Recipe recipe = recipes().stream().filter(r -> r.name().equals(name)).findFirst().orElse(null);
        if (recipe == null) {
            return null;
        }
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", "user");
        message.put("content", Map.of("type", "text", "text", fill(recipe, given)));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("description", recipe.description());
        result.put("messages", List.of(message));
        return result;
    }

    static String fill(Recipe recipe, Map<?, ?> given) {
        Map<String, String> values = new LinkedHashMap<>();
        recipe.arguments().forEach((argument, required) -> {
            Object value = given.get(argument);
            String text = value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value).strip();
            if (text == null && required) {
                throw new McpException("Falta o argumento " + argument);
            }
            values.put(argument, text);
        });
        List<String> lines = new ArrayList<>();
        for (String line : recipe.text().split("\n", -1)) {
            Matcher m = ARGUMENT.matcher(line);
            StringBuilder filled = new StringBuilder();
            boolean drop = false;
            while (m.find()) {
                String value = values.get(m.group(1));
                if (value == null) {
                    drop = true;
                    value = "";
                }
                m.appendReplacement(filled, Matcher.quoteReplacement(value));
            }
            m.appendTail(filled);
            if (!drop) {
                lines.add(filled.toString());
            }
        }
        return String.join("\n", lines);
    }

    // The defaults (M-25 to M-36)

    static final String INSTRUCTIONS = """
            Kvasir é um app de estudo. Cada trilha é o roteiro de estudo de um curso, disciplina ou assunto: \
            um grafo de cards ligados por dependências, do que se estuda antes ao que vem depois. Cada card é \
            um marco do roteiro, e as propriedades dele (estado, datas, tarefas, bibliografia, vídeos, texto) \
            são as ferramentas para cumprir esse marco.

            Os tipos de card:
            - Módulo: uma parte grande da trilha, como uma disciplina ou uma unidade. Tem um grafo próprio dentro dele, com os seus cards.
            - Vídeo: a aula principal de um assunto, com o link do vídeo. Fica na sequência, logo antes do Assunto que ensina.
            - Assunto: um tópico a estudar. Vem sem nota; escreva uma nota explicativa só se o usuário pedir. Vídeos complementares vão na propriedade Vídeos do próprio Assunto.
            - Atividade: exercícios ou uma prova. Use os exercícios do livro de referência (capítulo, seção, números) nas tarefas; escreva os enunciados na nota quando o usuário pedir ou quando não houver livro.
            - Nota: um lembrete solto no grafo, como um formulário ou um aviso, com cor.
            - Projeto: um repositório do GitHub que o usuário desenvolve, com o link do repositório e as tarefas do projeto.

            Como montar uma boa trilha:
            - A divisão segue a bibliografia do assunto. Use a divisão que o usuário der, ou o livro que ele indicar (da Biblioteca ou um arquivo do computador). Sem isso, pesquise como o assunto costuma ser dividido e quais são os livros-texto consagrados (em Cálculo, o Stewart, por exemplo), e siga os capítulos e as seções deles.
            - Se usar um livro da Biblioteca, diga ao usuário qual. Um livro de referência que não está na Biblioteca entra na Bibliografia do card mesmo assim: o app o mostra como um livro que falta, para o usuário conseguir e adicionar.
            - Tarefas são os passos de estudo do card (ler as seções 2.1 a 2.3, fazer os exercícios 1 a 20 da seção 2.4, revisar o baralho) e os subtópicos pequenos que não merecem um card próprio.
            - Nota só para texto explicativo relevante e enunciados de exercícios.
            - Não crie baralhos de flashcards ao montar uma trilha; só quando o usuário pedir.
            - Ao propor um card numa trilha que já existe, leia os vizinhos, os cards anteriores e os seguintes para entender o que ele deve ser e seguir o mesmo padrão.

            Um exemplo de trilha bem montada: Matemática em Módulos (Cálculo I, Álgebra Linear, Equações Diferenciais \
            Ordinárias…), cada um com o livro-texto no texto ou na bibliografia e o período nas datas. Dentro de cada \
            Módulo, para cada seção do livro, um Vídeo "Aula: <assunto>" seguido do Assunto; a cada três ou quatro \
            Assuntos, uma Atividade "Lista de exercícios" que depende deles; no fim, uma Atividade "Prova final"; e uma \
            Nota com o formulário.

            Nada do que você propõe muda a trilha na hora: cada proposta aparece no app com a aparência do card real, \
            e o usuário aceita, edita ou recusa. Comece por list_tracks e get_track para conhecer o que já existe.""";

    private static final String COMMON = " Também aceita um texto livre (text), dependências de cards que vêm antes e "
            + "o card pai, quando entra no grafo de um Módulo. Devolve uma referência draft:<id>, que serve de pai ou "
            + "de dependência para outros cards propostos.";

    static final Map<String, String> TOOLS = tools();

    private static Map<String, String> tools() {
        Map<String, String> tools = new LinkedHashMap<>();
        tools.put("list_tracks", "As trilhas do usuário, com id, nome e número de cards.");
        tools.put("get_track", "Uma trilha inteira: os estados, as seleções e a árvore dos cards, com tipo, estado, dependências e cards internos.");
        tools.put("get_card", "Um card: título, tipo, propriedades (estado, datas, tarefas, bibliografia, vídeos, texto), dependências, cards internos e a nota.");
        tools.put("read_note", "O texto inteiro da nota de um card.");
        tools.put("search", "Busca cards pelo título e pelo texto da nota.");
        tools.put("get_study_progress", "O estudo de uma trilha: estados dos cards, datas, revisões dos flashcards, sessões de foco e respostas do questionário de foco.");
        tools.put("list_library", "Os livros, PDFs, slides e artigos da Biblioteca do usuário.");
        tools.put("read_library_document", "O texto de um documento da Biblioteca: páginas de um PDF ou capítulos de um EPUB.");
        tools.put("get_highlights", "Os grifos e as anotações do usuário nos documentos da Biblioteca: mostram o que ele achou importante.");
        tools.put("propose_module", "Propõe um Módulo: uma parte grande da trilha, com um grafo próprio dentro dele. Pode ter estado, datas (o período), tarefas, bibliografia e vídeos." + COMMON);
        tools.put("propose_video", "Propõe um Vídeo: a aula principal de um assunto, logo antes do Assunto que ensina. Precisa do link do vídeo; sem título, fica o título do vídeo. Pode ter estado, datas, bibliografia e mais vídeos." + COMMON);
        tools.put("propose_topic", "Propõe um Assunto: um tópico a estudar. Pode ter estado, datas, tarefas (passos de estudo e subtópicos pequenos), bibliografia e vídeos complementares. Vem sem nota, a não ser que o usuário peça uma explicação." + COMMON);
        tools.put("propose_activity", "Propõe uma Atividade: exercícios ou uma prova. Pode ter estado, datas (a entrega), tarefas (os exercícios do livro), bibliografia e vídeos; a nota leva os enunciados quando o usuário pedir ou quando não houver livro." + COMMON);
        tools.put("propose_note_card", "Propõe uma Nota: um lembrete solto no grafo, com o texto e uma cor." + COMMON);
        tools.put("propose_project", "Propõe um Projeto: um repositório do GitHub que o usuário desenvolve. Precisa do link do repositório; sem título, fica o nome do repositório. Pode ter tarefas." + COMMON);
        tools.put("propose_card_change", "Propõe mudar um card: título, estado, dependências, e acrescentar datas, tarefas, bibliografia, vídeos ou texto, conforme o que o tipo do card tem.");
        tools.put("propose_note", "Propõe o texto inteiro da nota de um card ou de um card proposto. Use compile_note para ver se uma nota LaTeX compila.");
        tools.put("propose_delete_card", "Propõe excluir um card e a sua nota.");
        tools.put("propose_state", "Propõe um estado novo numa trilha.");
        tools.put("propose_deck", "Propõe um baralho de flashcards numa trilha, ligado a cards. Só quando o usuário pedir flashcards.");
        tools.put("propose_flashcards", "Propõe flashcards novos num baralho que já existe.");
        tools.put("propose_delete_deck", "Propõe excluir um baralho.");
        tools.put("get_draft", "As propostas que esperam o usuário aceitar ou recusar.");
        tools.put("withdraw_proposal", "Retira uma proposta (e as que dependem dela), ou todas com all: true.");
        tools.put("compile_note", "Compila uma nota LaTeX à parte: a proposta para o card, a nota do card ou um texto dado. Devolve os erros e as primeiras páginas como imagens.");
        return java.util.Collections.unmodifiableMap(tools);
    }

    static final List<Recipe> RECIPES = List.of(
            new Recipe("mapear-assunto", "Mapear assunto em trilha",
                    "Monta o roteiro de estudo de um assunto numa trilha.",
                    """
                    Monte o roteiro de estudo de "{assunto}" no Kvasir.
                    Trilha que recebe os cards: {trilha?}
                    Divisão ou livro de base: {base?}
                    1. Veja com list_tracks e get_track a trilha e os cards que já existem; não repita o que já está lá e siga o padrão dos vizinhos.
                    2. Ache a bibliografia: a divisão ou o livro dado acima; senão, veja com list_library se há livros do assunto; senão, pesquise como o assunto costuma ser dividido e os livros-texto consagrados. Diga qual livro usou.
                    3. Divida em Módulos pelas partes do livro; dentro de cada um, para cada seção, um Vídeo com a aula e o Assunto logo depois; Atividades com os exercícios do livro.
                    4. Ponha nas tarefas os passos de estudo (seções a ler, exercícios a fazer) e os subtópicos pequenos, e o livro na bibliografia.
                    5. Não escreva notas nos Assuntos nem crie baralhos."""),
            new Recipe("flashcards-capitulo", "Flashcards deste capítulo",
                    "Faz um baralho de flashcards a partir de um capítulo de um documento da Biblioteca.",
                    """
                    Faça flashcards do capítulo {capitulo} de "{documento}".
                    Card a ligar ao baralho: {card?}
                    1. Leia o trecho com read_library_document e os grifos com get_highlights; os grifos dizem o que o usuário achou importante.
                    2. Escreva de 10 a 30 flashcards: uma ideia por cartão, pergunta curta, resposta curta. Use cloze para definições e fórmulas.
                    3. Proponha o baralho com propose_deck, ligado ao card do capítulo; se ele já tiver um baralho, use propose_flashcards."""),
            new Recipe("replanejar-erros", "Replanejar pelos meus erros",
                    "Lê o progresso de uma trilha e propõe mudanças onde o usuário mais erra.",
                    """
                    Replaneje a trilha {trilha} pelos erros do usuário.
                    1. Use get_study_progress: veja os flashcards com mais respostas erradas, os cards atrasados e as sessões de foco.
                    2. Ache os assuntos fracos e o que falta antes deles.
                    3. Proponha: Atividades de revisão para os assuntos fracos, mudanças de estado ou de datas nos cards atrasados (propose_card_change), e flashcards novos onde o usuário mais erra (propose_flashcards).
                    4. Não proponha excluir nada sem dizer o motivo."""));
}
