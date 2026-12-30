# Estado atual do Kvasir (17/12/2026, branch `tools`)

Retrato do que **está implementado** no código, para validar a estrutura e a arquitetura. O que foi decidido mas ainda não existe está marcado como pendente. A modelagem (o que o app deve ser) continua em [modelagem.md](modelagem.md); este arquivo descreve o que o app **é** hoje.

Números: cerca de 61 mil linhas de Java em 31 pacotes, 150 arquivos de teste, 473 testes (0 falhas; 68 são de captura de tela e só rodam com `-Dcapture=true`).

---

## 1. Stack

| Peça | O que usa |
|---|---|
| Linguagem e build | Java 25, Maven, `module-info` (módulo `io.github.luanfrombrazil.kvasir`) |
| Interface | JavaFX 27 (controls e web), RichTextFX (editor de código) |
| Dados | YAML (snakeyaml-engine), um arquivo por card |
| Notas `.tex` | Tectonic embutido ou o TeX do sistema, PDF mostrado com PDFBox, SyncTeX |
| Notas `.md` | commonmark-java (tabelas, tachado, tarefas), KaTeX 0.16 offline num WebView |
| Leitor | PDFBox (PDF) e leitor próprio de EPUB |
| Versões | git do sistema, por `ProcessBuilder` |
| IA | servidor MCP próprio sobre `com.sun.net.httpserver` (JDK), JSON próprio |
| Pacote | jpackage (`packaging/empacotar.ps1`), Windows e Linux |

---

## 2. Arquitetura em camadas

O app é uma janela única (`MainView`) que monta as telas. Cada tela fala com o domínio por uma **ponte** (`*Bridge`), que traduz o modelo para o que a tela desenha. O domínio não conhece o JavaFX, com exceção das telas que moram no próprio pacote (por exemplo `deck/StudyView`).

```mermaid
flowchart TB
    subgraph UI["Interface (JavaFX)"]
        App["KvasirApp<br/>MainView"]
        Shell["shell: ModuleBar, DocumentTabs, Shortcuts"]
        Views["Telas: graph/view, kanban, list, calendar,<br/>explorer, home, shelf, reader, deck, versions"]
        Editors["Editores: LevelEditor, CardEditorPane,<br/>NoteEditorPane, FlashcardEditor"]
        Bars["Proposals (propostas da IA no grafo)"]
    end
    subgraph Bridges["Pontes (app/*Bridge)"]
        TGB["TrackGraphBridge"]
        KB["KanbanBridge / ListBridge"]
        CB["CalendarBridge / DayBridge"]
        EB["ExplorerBridge / HomeBridge / ShelfBridge"]
        BB["BibliographyBridge / SearchBridge / FilterBridge"]
        AI["AiBridge"]
    end
    subgraph Domain["Domínio"]
        Core["vault, track, card, property"]
        Notes["note (TeX e Markdown)"]
        Study["deck, flashcard, focus"]
        Lib["library, reader, bibliography"]
        Other["reminder, desk, video, project"]
        Ver["versions"]
        Mcp["mcp"]
    end
    subgraph Disk["Disco e programas externos"]
        Yaml[("YAML em .properties/ e .kvasir/")]
        NoteFiles[(".tex / .md")]
        Library[(".kvasir/library/")]
        Git(["git"])
        Tex(["Tectonic / TeX"])
        Clients(["Claude Code / Claude Desktop"])
    end
    App --> Shell & Views & Editors & Bars
    Views --> Bridges
    Editors --> Core & Notes
    Bridges --> Domain
    Core --> Yaml & NoteFiles
    Notes --> NoteFiles & Tex
    Lib --> Library
    Ver --> Git
    Clients -- "HTTP 127.0.0.1 + token" --> Mcp
    Mcp --> Core & Notes & Study & Lib
    AI --> Mcp
    Bars --> AI
```

**Pontos para validar**

- `MainView` tem 6,9 mil linhas: é quem segura o estado aberto (trilha, decks, Biblioteca, leitura) e liga tudo. Funciona, mas é o maior ponto de acoplamento do app. As peças novas (Versões, IA) entraram como classes à parte com uma interface `Host`, que é o caminho para ir esvaziando o `MainView`.
- O modelo (`Card`, `Track`) é mutável e vive no thread do JavaFX. Quem chega de fora (o servidor MCP, o git) passa sempre por esse thread.

---

## 3. Pacotes

```mermaid
flowchart LR
    app --> vault & track & card & property & note & deck & flashcard & focus & library & reader & bibliography & versions & mcp & graph & kanban & list & calendar & explorer & home & shelf & shell & ui & reminder & desk & video & project & filter & search
    vault --> track & card & property & note
    track --> card & property
    card --> property
    deck --> flashcard & vault
    note --> vault
    mcp --> vault & track & card & property & note & deck & flashcard & library & reader
    versions --> ui
    reader --> ui
    graph --> ui
```

| Pacote | O que tem |
|---|---|
| `vault` | `Vault` (abre o acervo, lê e grava trilhas, cards, dados), `VaultWatcher` (mudanças por fora), `Trash`, `TrackPackage` (exportar e importar trilha), `YamlFiles`, `Slug`, `FileElement` |
| `track` | `Track`, `StateOption`, `Selection`, `Connections` (dependências sem ciclo), `StateRules` (mudanças automáticas de estado) |
| `card` | `Card`, `CardShape` (Módulo, Assunto, Atividade, Nota, Vídeo, Projeto), `NoteColor`, `NoteTape` |
| `property` | `Property` e os tipos: estado, data (com recorrência e alarmes), tarefas, texto, seleção, progresso, bibliografia, vídeos, repositório |
| `note` | editor (`NoteEditorPane`), formato (`NoteFormat`), LaTeX (`NoteDocument`, `TectonicCompiler`, `SyncTex`, `TexHighlighter`, `TexCompleter`, `Vim`), Markdown (`MarkdownRenderer`, `MarkdownPaper`, `MarkdownEdits`), papel (`NotePaper`, `PdfView`), compor (`ComposedDocument`) |
| `deck`, `flashcard` | baralhos e flashcards, estudo (`Study`, `StudySession`), agendadores (`Fsrs`, `Sm2`) |
| `focus` | pomodoro (`FocusSession`, `FocusClock`), questionário (`FocusQuestionnaire`), `FocusStore` |
| `library`, `reader`, `shelf` | Biblioteca (`LibraryScanner`, `LibraryItem`, `Covers`), leitor de PDF e EPUB com marcações, Estante |
| `bibliography` | `.bib` da trilha, busca de livros online |
| `graph` | modelo do grafo, disposições (dependência em colunas, força, radial), câmera, desenho; `graph/lab` é o laboratório |
| `kanban`, `list`, `calendar`, `explorer`, `home` | as visualizações |
| `reminder`, `desk` | lembretes, caixa de captura e bandeja do sistema |
| `video`, `project` | vídeos do YouTube e repositórios do GitHub nos cards |
| `versions` | Versões (git): `Git`, `VaultVersions`, `VersionsView`, `GitHubRepositories` |
| `mcp` | servidor MCP: `McpServer`, `McpTools`, `McpPrompts`, `VaultAccess`, `Draft`, `DraftApplier`, `AiOrigin`, `McpConnect`, `Json` |
| `config` | `UserConfig`: o que é do usuário e não do acervo (tokens, servidor MCP) em `~/.config/Kvasir/user.yaml` |
| `shell`, `ui`, `system`, `search`, `filter` | barra de módulos, abas, atalhos, diálogos, ícones, busca e filtros |

---

## 4. Diagramas de classes

### 4.1 Núcleo: acervo, trilha, card e propriedades

```mermaid
classDiagram
    direction LR
    class Vault {
        root: Path
        tracks() List~Track~
        inbox() Track
        createTrack(name)
        createCard(track, parent, title, format)
        saveTrack(track) / saveCard(...)
        deleteCard(...) / moveCard(...)
        readData(name) / saveData(name, data)
        libraryFolder()
        reloadTrack(old) / readNewTracks()
    }
    class Track {
        id, name, color, folder
        preamble
        aiVisible
        noteFormat
        display: Display
        views: Map
    }
    class StateOption {
        <<record>>
        id, name, color
        category: BLOCKED|AVAILABLE|IN_PROGRESS|DONE
    }
    class Selection {
        <<record>>
        id, name
        options: List~Option~
    }
    class Card {
        id, title, notePath
        dependencies: Set~id~
        links: Set~id~
        fixedPoint, column
        shape: CardShape
        noteColor, tape, captured
        refusedSections
    }
    class Property {
        <<interface>>
        kind()
        toData()
    }
    class StateProperty {
        optionId, previousOptionId
    }
    class DateProperty {
        <<record>>
        uid, name, start, end, recurrence, alarms
    }
    class TasksProperty {
        tasks: List~Task~
    }
    class SelectionProperty {
        <<record>>
        selectionId, optionId
    }
    class TextProperty {
        <<record>>
        name, value
    }
    class ProgressProperty
    class BibliographyProperty {
        works: List~Work~
    }
    class VideosProperty {
        videos: List~Video~
    }
    class RepositoryProperty {
        repositories
    }
    class FileElement {
        <<record>>
        id, name, path, moved, trackId, parentId, point
    }
    class Connections {
        <<utility>>
        canConnect() connect() removeKeepingChain()
    }
    class StateRules {
        <<utility>>
        mudanças automáticas D-40..D-46
    }

    Vault "1" *-- "*" Track
    Vault "1" --> "1" Track : inbox
    Vault "1" *-- "*" FileElement
    Track "1" *-- "*" StateOption : states
    Track "1" *-- "*" Selection : selections
    Track "1" *-- "*" Card : cards (raiz)
    Card "1" *-- "*" Card : innerCards (grafo interno)
    Card "1" *-- "*" Property
    Card ..> Card : dependencies / links (por id)
    Property <|.. StateProperty
    Property <|.. DateProperty
    Property <|.. TasksProperty
    Property <|.. SelectionProperty
    Property <|.. TextProperty
    Property <|.. ProgressProperty
    Property <|.. BibliographyProperty
    Property <|.. VideosProperty
    Property <|.. RepositoryProperty
    StateProperty ..> StateOption : optionId
    SelectionProperty ..> Selection : selectionId
    Connections ..> Card
    StateRules ..> Track
```

- Dependência só existe **dentro do mesmo nível** (mesma lista `cards` ou `innerCards`) e nunca fecha ciclo (`Connections`).
- O card guarda só o caminho da nota; o texto fica no `.tex` ou `.md`, sem nada do app dentro (D-116).

### 4.2 Notas

```mermaid
classDiagram
    direction LR
    class NoteFormat {
        <<enum>>
        TEX(".tex")
        MD(".md")
        of(path) / preferred()
        headings() / links() / cited()
    }
    class NoteDocument {
        <<utility>>
        compose(preamble, title, source)
        source(file)
        author
    }
    class NoteEditorPane {
        markdown: boolean
        saveNow()
        renderPaper()
    }
    class TectonicCompiler {
        engine: TECTONIC|SYSTEM
        compile(tex, folder) Result
        find()
    }
    class NotePaper
    class PdfView
    class MarkdownRenderer {
        <<utility>>
        body(markdown) HTML
    }
    class MarkdownPage {
        <<utility>>
        html() installKatex()
    }
    class MarkdownPaper {
        WebView
    }
    class MarkdownEdits {
        <<utility>>
        enter() heading() list() table()
    }
    class TexEdits
    class TexCompleter
    class SyncTex
    class ComposedDocument

    NoteEditorPane --> NoteFormat
    NoteEditorPane --> TectonicCompiler : .tex
    NoteEditorPane --> MarkdownPaper : .md
    NoteEditorPane --> MarkdownEdits : .md
    NoteEditorPane --> TexEdits : .tex
    NoteEditorPane --> TexCompleter
    NotePaper --> PdfView : .tex
    NotePaper --> MarkdownPaper : .md
    MarkdownPaper --> MarkdownRenderer
    MarkdownPaper --> MarkdownPage
    PdfView --> SyncTex
    ComposedDocument --> NoteDocument
    TectonicCompiler ..> NoteDocument
```

### 4.3 Flashcards e estudo

```mermaid
classDiagram
    direction LR
    class Deck {
        id, name, color
        track: id
        placements: List~Placement~
        cards: Set~cardId~
    }
    class Flashcard {
        id
        type: FlashcardType
        front, back, inverter
        choices, image, regions
        suspended
        history: List~Review~
    }
    class FlashcardType {
        <<enum>>
        BASIC CLOZE TYPE_ANSWER CHOICE OCCLUSION
    }
    class ReviewItem {
        <<record>>
        key, phase, due, interval
        step, ease, stability, difficulty
        reviews, lapses, buried, last
    }
    class Review {
        <<record>>
        at, key, answer, interval
    }
    class Scheduler {
        <<interface>>
    }
    class StepScheduler {
        <<abstract>>
    }
    class Fsrs
    class Sm2
    class Study {
        today() / sources()
    }
    class StudySession
    class DeckStore {
        load() save() delete()
    }

    Deck "1" *-- "*" Flashcard
    Flashcard "1" *-- "*" ReviewItem : uma por lacuna ou lado
    Flashcard "1" *-- "*" Review : histórico
    Flashcard --> FlashcardType
    Scheduler <|.. StepScheduler
    StepScheduler <|-- Fsrs
    StepScheduler <|-- Sm2
    StudySession --> Scheduler
    StudySession --> Study
    Study --> Deck
    DeckStore ..> Deck
    Deck ..> Card : cards por id
```

### 4.4 Versões (git, D-87)

```mermaid
classDiagram
    direction LR
    class VersionsView {
        refresh(fetch)
        rows() List~Row~
    }
    class Host {
        <<interface>>
        lines()
        importTrack()
        publishLink(name)
        changed(trackId)
    }
    class VaultVersions {
        started() / start(lines)
        status(line, fetch) Status
        save(line) / saveVault()
        download(folder) / send(folder)
        publish(folder, url)
        syncAll(lines)
    }
    class Line {
        <<record>>
        id, name, folder, notes
    }
    class Status {
        <<record>>
        cards, files, ahead, behind, remote, problem; text(); action()
    }
    class Action {
        <<enum>>
        SAVE DOWNLOAD SEND PUBLISH NONE
    }
    class Git {
        run(...) Result; available()
    }
    class GitHubRepositories {
        create(token, name, private)
    }

    VersionsView --> VaultVersions
    VersionsView --> Host
    VaultVersions --> Git
    VaultVersions ..> Line
    VaultVersions ..> Status
    Status --> Action
    Host ..> GitHubRepositories : Publicar no GitHub
```

### 4.5 IA (servidor MCP)

```mermaid
classDiagram
    direction LR
    class McpServer {
        start(port) / close()
        url()
        Origin, token, versões
    }
    class McpTools {
        list() definições
        call(name, args) Result
    }
    class McpAccess {
        <<interface>>
        tracks() track() card() note() search()
        progress() library() libraryText() highlights()
        propose(change) draft() withdraw()
        compile(cardId, text, maxPages)
    }
    class VaultAccess {
        só trilhas com aiVisible
        roda no thread do app
    }
    class Draft {
        changes: List~Change~
        add() remove() replace() rename()
    }
    class Change {
        <<record>>
        id, kind, trackId, fields
        describe() deletion()
    }
    class Kind {
        <<enum>>
        CREATE_CARD UPDATE_CARD WRITE_NOTE DELETE_CARD CREATE_STATE CREATE_DECK DELETE_DECK ADD_FLASHCARDS
    }
    class DraftApplier {
        accept(draft, id)
        acceptAll(draft)
        refuse(draft, id)
        acceptFlashcard(draft, id, i)
    }
    class McpConnect {
        <<utility>>
        connectClaudeCode()
        connectClaudeDesktop()
    }
    class AiBridge {
        startIfOn() / stop()
        page() Configurações
    }
    class Proposals {
        overlay(view, track, parent, level, draft)
    }
    class AiOrigin {
        <<utility>>
        of(vault, kind)
    }

    McpServer --> McpTools
    McpTools --> McpAccess
    McpAccess <|.. VaultAccess
    VaultAccess --> Draft
    VaultAccess --> Vault
    Draft "1" *-- "*" Change
    Change --> Kind
    DraftApplier --> Vault
    DraftApplier --> Draft
    AiBridge --> McpServer
    AiBridge --> VaultAccess
    AiBridge --> DraftApplier
    AiBridge ..> Proposals
    DraftApplier --> AiOrigin
    AiBridge ..> McpConnect
```

---

## 5. Entidade-relacionamento (o que é gravado)

Não há banco de dados: cada entidade é um arquivo YAML (ou uma entrada dentro de um), e as notas são arquivos de texto. Os ids são UUID; as ligações entre arquivos são por id.

```mermaid
erDiagram
    ACERVO ||--o{ TRILHA : "pastas da raiz"
    ACERVO ||--|| CONFIG_ACERVO : ".kvasir/settings.yaml"
    ACERVO ||--o{ DOCUMENTO_BIBLIOTECA : ".kvasir/library/"
    ACERVO ||--o{ ELEMENTO_ARQUIVO : "elements/"
    ACERVO ||--o{ SESSAO_FOCO : "focus/sessions/AAAA-MM"
    ACERVO ||--o{ LEMBRETE : "reminders"
    ACERVO ||--o| RASCUNHO_IA : "ai/draft"
    TRILHA ||--|{ ESTADO : "track.yaml"
    TRILHA ||--o{ SELECAO : "track.yaml"
    SELECAO ||--|{ OPCAO : tem
    TRILHA ||--o{ CARD : ".properties/cards/"
    TRILHA ||--o| BIBTEX : "track.bib"
    TRILHA ||--o{ BARALHO : ".properties/decks/"
    CARD ||--o{ CARD : "grafo interno (parent)"
    CARD }o--o{ CARD : "dependencies / links"
    CARD ||--|| NOTA : "notePath (.tex | .md)"
    CARD ||--o{ PROPRIEDADE : properties
    PROPRIEDADE }o--o| ESTADO : "state.optionId"
    PROPRIEDADE }o--o| OPCAO : "selection.optionId"
    BARALHO }o--o{ CARD : "cards"
    BARALHO ||--o{ FLASHCARD : flashcards
    FLASHCARD ||--o{ ITEM_REVISAO : items
    FLASHCARD ||--o{ REVISAO : history
    DOCUMENTO_BIBLIOTECA ||--o{ MARCACAO : "reading (marks, bookmarks)"
    ELEMENTO_ARQUIVO }o--o| CARD : "parentId"
    ELEMENTO_ARQUIVO }o--|| TRILHA : "trackId"
    RASCUNHO_IA ||--o{ MUDANCA_IA : changes
    MUDANCA_IA }o--o| CARD : "card / draft:id"
    USUARIO ||--|| CONFIG_USUARIO : "~/.config/Kvasir/user.yaml"

    TRILHA {
        string id PK
        string name
        string color
        string folder
        string preamble
        bool aiVisible
        string noteFormat
    }
    ESTADO {
        string id PK
        string name
        string color
        string category
    }
    CARD {
        string id PK
        string track FK
        string parent FK
        string title
        string note
        list dependencies
        list links
        string shape
        string noteColor
    }
    PROPRIEDADE {
        string kind
        map dados
    }
    BARALHO {
        string id PK
        string track FK
        string name
        list cards
    }
    FLASHCARD {
        string id PK
        string type
        string front
        string back
        bool suspended
    }
    ITEM_REVISAO {
        string key
        string phase
        datetime due
        double interval
        double stability
        double difficulty
    }
    REVISAO {
        datetime at
        string answer
        double interval
    }
    DOCUMENTO_BIBLIOTECA {
        string path PK
        string kind
        string format
        string title
    }
    MARCACAO {
        int chapter
        int block
        string text
        string color
        string note
    }
    SESSAO_FOCO {
        datetime start
        datetime end
        int planned
        list blocks
        list answers
    }
    MUDANCA_IA {
        string id PK
        string kind
        string track
        map fields
    }
    CONFIG_USUARIO {
        string githubToken
        bool mcpOn
        int mcpPort
        string mcpToken
    }
```

### 5.1 No disco

```
Acervo/                              ← repositório git (Versões)
  .gitmodules                        ← uma trilha = um submódulo
  .kvasir/
    .gitignore                       ← library/, cache/, lock, library-cache.yaml...
    settings.yaml                    ← configurações do acervo
    reading.yaml, reminders.yaml...  ← dados do app (readData/saveData)
    focus/sessions/2026-12.yaml      ← sessões de foco por mês
    ai/draft.yaml                    ← propostas da IA esperando resposta
    ai/origin.yaml                   ← o que veio da IA e foi aceito (M-14)
    library/                         ← Biblioteca (fora do git)
    cache/                           ← PDFs compilados, KaTeX, páginas .md
    elements/<id>.yaml               ← arquivos postos no grafo
  Diário/                            ← trilha do app para a nota diária
  Cálculo/                           ← trilha (repositório próprio)
    .properties/
      track.yaml                     ← trilha, estados, seleções, formato da nota, aiVisible
      track.bib                      ← bibliografia
      cards/<id>.yaml                ← um arquivo por card
      decks/<id>.yaml                ← baralhos da trilha
    limites.tex
    derivadas.md
    derivadas/                       ← grafo interno do card Derivadas
      regra-da-cadeia.tex
~/.config/Kvasir/user.yaml      ← tokens do GitHub e do MCP, fora do acervo
```

---

## 6. Fluxos principais

### 6.1 A IA propõe, o usuário aceita

```mermaid
sequenceDiagram
    actor U as Usuário
    participant C as Claude (Code ou Desktop)
    participant S as McpServer
    participant A as VaultAccess
    participant D as Draft
    participant B as Grafo (GraphView)
    participant P as DraftApplier
    participant V as Vault

    C->>S: POST /mcp tools/call propose_card (Bearer token)
    S->>S: confere Origin, token, versão
    S->>A: propose(change)
    A->>A: no thread do app: trilha visível? pai e dependências existem?
    A->>D: add(change)
    A->>V: saveData("ai/draft")
    A-->>B: Proposals.overlay desenha o card fantasma teal com ✓ e ✕
    S-->>C: id da mudança e "draft:id"
    U->>B: ✓ no fantasma (ou duplo clique para editar, ou ✕)
    B->>P: accept(draft, id), um ou todos os selecionados
    P->>P: aceita antes as mudanças que esta cita (draft:...)
    P->>V: createCard / saveCards / escreve a nota
    P->>D: troca draft:id pelo id real nas que sobraram
    P->>V: saveData("ai/origin"): a origem IA, só nos dados
    B-->>U: grafo, explorador e baralhos lidos de novo
```

### 6.2 Salvar versão de uma trilha

```mermaid
sequenceDiagram
    actor U as Usuário
    participant W as VersionsView
    participant VV as VaultVersions
    participant G as git
    U->>W: Salvar versão (linha da trilha)
    W->>VV: save(line) numa thread virtual
    VV->>G: add -A, commit na trilha (submódulo)
    VV->>G: add do ponteiro e .gitmodules, commit no acervo
    W-->>U: linha mostra "N versões para enviar" ou "Sincronizado"
```

---

## 7. Funcionalidades implementadas

| Área | O que já funciona | Pendente |
|---|---|---|
| Acervo | abrir, trava contra dois apps no mesmo acervo, mudanças por fora (`VaultWatcher`), lixeira do sistema, migração da versão 1 | montagem de pasta externa (em estudo) |
| Trilhas | criar, renomear, cor, estados e seleções próprios, exportar (.zip) e importar (.zip ou git), excluir | |
| Grafo | disposições em colunas de dependência, força e radial, cards internos, arrastar, conectar sem ciclo, religar a cadeia ao remover, fantasmas dos títulos, arquivos no grafo, fundo, laboratório, propostas da IA em teal | |
| Card | tipos, estado automático, datas com recorrência e alarmes, tarefas, texto, seleção, progresso, bibliografia, vídeos, repositórios, cor e fita de nota | |
| Notas `.tex` | editor com destaque, completar, Vim, tabelas, figuras, compilar com Tectonic ou TeX, PDF ao lado com SyncTeX, preâmbulo da trilha, `\nota` e citações | |
| Notas `.md` | editor e papel HTML atualizado com Compilar ou Ctrl S, fórmulas KaTeX sem internet, `[[nota]]`, `[@chave]`, títulos viram fantasmas, formato padrão por trilha em Configurações › Trilha › Estados, seleções e nota | exportar .md para PDF; trocar o formato de um card existente; .md no Compor |
| Compor documento | junta notas `.tex` de vários cards num PDF | traduzir .md (D-26) |
| Visualizações | kanban, lista com colunas e filtros, calendário, explorador, início, busca, visões salvas | sincronizar com Google Calendar (futuro) |
| Flashcards | baralhos ligados a cards, 5 tipos, FSRS e SM-2, estudo do dia, histórico, exportar | |
| Biblioteca e leitor | Estante (livros, slides, artigos), capas, leitor de PDF e EPUB com marcações e marcadores, busca | |
| Foco | pomodoro, questionário de foco, sessões gravadas por mês | ligar sessão a uma trilha |
| Captura | caixa de entrada (dados na raiz), nota diária (trilha Diário), lembretes, bandeja do sistema, atalho global no Windows | |
| Versões | acervo como repositório e trilhas como submódulos, Salvar versão, Baixar, Enviar, Publicar (link ou repositório privado no GitHub), Sincronizar tudo | card agregador com submódulo próprio (em aberto) |
| IA (MCP) | servidor no app (127.0.0.1, token), leitura das trilhas liberadas, notas, progresso, Biblioteca e grifos, propostas como cards fantasma teal com ✓ e ✕ (cópia ao lado para mudanças, hachuras para exclusões, setas tracejadas, em lote), flashcards propostos na página do baralho, origem IA no filtro e na busca, três prompts fixos, compilar à parte com páginas em imagem, Conectar ao Claude Code e Desktop | estados propostos sozinhos não aparecem no grafo (entram com o card que os usa ou com Aceitar todas) |

### 7.1 Ferramentas MCP

| Ferramenta | Faz |
|---|---|
| `list_tracks`, `get_track`, `get_card`, `read_note`, `search` | lê as trilhas com "Disponível para agentes" |
| `get_study_progress` | estados, datas, revisões dos flashcards, sessões de foco |
| `list_library`, `read_library_document`, `get_highlights` | Biblioteca inteira, só leitura, e os grifos |
| `propose_card`, `propose_card_change`, `propose_note`, `propose_delete_card`, `propose_state`, `propose_deck`, `propose_delete_deck`, `propose_flashcards` | tudo vira proposta no grafo ou na página do baralho |
| `get_draft`, `withdraw_proposal` | ver e retirar propostas |
| `compile_note` | compila um `.tex` numa pasta temporária e devolve erros e páginas em PNG |

Prompts (M-13), fixos: **Mapear assunto em trilha** (`mapear-assunto`), **Flashcards deste capítulo** (`flashcards-capitulo`) e **Replanejar pelos meus erros** (`replanejar-erros`).

---

## 8. Para a sua validação

1. **`MainView` grande demais.** Proposta: continuar o padrão das classes com `Host` (como `AiBridge` e `VersionsView`) para tirar módulos inteiros de lá aos poucos.
2. **Sessões de foco não pertencem a uma trilha.** Hoje a IA recebe todas. Se a M-11 deve valer por trilha, a sessão precisa guardar a trilha ou o card.
3. **Estados criados pela IA** contam como "em andamento", igual aos criados por você. Se ela deve poder propor outra categoria, a regra dos estados muda.
4. **Propostas no grafo (M-15 a M-21).** Uma proposta só aparece no nível do grafo a que pertence. Um card proposto dentro de outro card proposto só aparece depois que o de fora for aceito. Um estado proposto sozinho não tem desenho.
5. **Claude Desktop** chega ao app por `npx mcp-remote`, o que exige Node.js instalado. O Claude Code fala HTTP direto.
6. **Dependências entre níveis.** Uma proposta de dependência entre cards de níveis diferentes é recusada na hora de aceitar, com aviso, porque o modelo só liga cards do mesmo grafo.
7. **Nada foi testado com o app aberto** nesta rodada (só testes sem janela). Vale abrir o app, ligar o servidor em Configurações › IA (MCP) e conectar o Claude Code para um teste de ponta a ponta.
