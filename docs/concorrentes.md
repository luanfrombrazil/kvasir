# Concorrentes

O que os apps de notas e produtividade mais usados oferecem hoje, o que as pessoas de fato usam, e o que o Kvasir ainda não contempla. Pesquisa feita em 07/11/2026.

Apps olhados: Notion, Obsidian, Logseq, Roam Research, Anytype, Tana, Capacities, Heptabase, Reflect, Mem, Craft, e, por áreas próximas, Zotero, Readwise, RemNote, Todoist e TickTick.

---

## 1. O que as pessoas mais usam

Não existe dado público de uso por funcionalidade do Notion. O melhor termômetro aberto é o número de downloads dos plugins da comunidade do Obsidian: cada plugin é uma funcionalidade que o app não tinha e que as pessoas foram buscar.

### Plugins do Obsidian mais baixados

Total acumulado em 07/11/2026. São 10.075 plugins e cerca de 168,7 milhões de downloads.

| #   | Plugin            | O que faz                                              | Downloads     |
| --- | ----------------- | ------------------------------------------------------ | ------------- |
| 1   | ==🟡Excalidraw==  | ==🟡Desenho à mão livre e quadro branco==              | ==🟡8,94 mi== |
| 2   | Templater         | Modelos de nota com automação                          | 6,12 mi       |
| 3   | Dataview          | Consultas sobre as notas, como um banco de dados       | 5,27 mi       |
| 4   | Tasks             | Tarefas com prazo e recorrência espalhadas pelas notas | 4,58 mi       |
| 5   | ==🟡Git==         | ==🟡Sincronizar e versionar o acervo com git==         | ==🟡3,42 mi== |
| 6   | Advanced Tables   | Editar tabelas Markdown                                | 3,35 mi       |
| 7   | Copilot           | Conversar com uma IA sobre o acervo                    | 3,31 mi       |
| 8   | ==🟡Calendar==    | ==🟡Calendário das notas diárias==                     | ==🟡3,25 mi== |
| 9   | Style Settings    | Ajustar o tema                                         | 2,83 mi       |
| 10  | Kanban            | Quadros kanban                                         | 2,82 mi       |
| 11  | Claudian          | Agente de IA (Claude) dentro do acervo                 | 2,64 mi       |
| 12  | TaskNotes         | Uma nota por tarefa                                    | 2,62 mi       |
| 13  | Remotely Save     | Sincronizar com Dropbox, S3 etc.                       | 2,36 mi       |
| 14  | QuickAdd          | Captura rápida e macros                                | 2,31 mi       |
| 15  | Iconize           | Ícones em pastas e notas                               | 2,30 mi       |
| 16  | Editing Toolbar   | Barra de edição                                        | 2,14 mi       |
| 17  | Omnisearch        | Busca em todo o texto, inclusive PDFs                  | 2,11 mi       |
| 18  | Importer          | Importar de outros apps                                | 1,89 mi       |
| 20  | Outliner          | Edição em tópicos                                      | 1,49 mi       |
| 23  | Smart Connections | Busca por significado e notas parecidas (IA)           | 1,26 mi       |
| 30  | Advanced Canvas   | Canvas com mais recursos                               | 0,98 mi       |

Mais abaixo, relevantes para o Kvasir: Day Planner (917 mil), Mind Map (907 mil), PDF++ (882 mil), Advanced Slides (842 mil), Latex Suite (712 mil), Spaced Repetition (629 mil), Annotator (606 mil), Zotero Integration (603 mil) e Full Calendar (475 mil).

Os números são acumulados, então favorecem plugins antigos. Claudian e TaskNotes são novos e já estão entre os 12 primeiros, o que mostra para onde a demanda está indo.

### Agrupando por necessidade

| Necessidade | Plugins | Downloads somados |
|---|---|---|
| Tarefas e planejamento | Tasks, Calendar, Kanban, TaskNotes, Day Planner | ~14 mi |
| Desenho e canvas | Excalidraw, Advanced Canvas, Mind Map | ~10,8 mi |
| Modelos e captura | Templater, QuickAdd | ~8,4 mi |
| IA | Copilot, Claudian, Smart Connections | ~7,2 mi, a que mais cresce |
| Aparência | Style Settings, Iconize, Minimal Theme Settings | ~7 mi |
| Sincronização própria | Git, Remotely Save, Self-hosted LiveSync | ~6,9 mi |
| Consultas estruturadas | Dataview (hoje em parte coberto pelo Bases, nativo) | ~5,3 mi |

### Outros sinais

- **Logseq** (estrelas no GitHub, não há downloads): agenda e calendário (1001), IA (742), sincronia com o Anki (590), ==🟡atalhos do Vim==, temas, publicação, abas, mapa mental e IA local.
- **Pesquisadores usando Obsidian** (estudo de caso com 7 pessoas): pastas como estrutura principal, tags como "pastas dinâmicas", busca, links, uma caixa de entrada esvaziada toda semana e modelos. Pediram grafo, mapa mental e flashcards.
- **Notion:** mais de 100 milhões de usuários. Mais da metade da receita vem de clientes que usam a IA. Os lançamentos de 2025 foram agentes de IA, modo offline, ==🟡MCP==, Mail e tarefas no Notion Calendar.
- **Enquete do Android Authority** (ago/2025, ~2.600 votos), "melhor alternativa ao Obsidian": Notion 23,7%, Capacities 22,3%, Anytype 20,0%, Google Keep 18,9%.

---

## 2. Tendências de 2025 e 2026

1. **IA sobre as próprias notas.** Conversar com o acervo, busca por significado, agentes que criam e editam notas sozinhos. Notion 3.0 (agentes de até 20 minutos, agendados ou por gatilho), Mem 2.0, Heptabase, Capacities, Tana e, no Obsidian, Copilot, Claudian e Smart Connections.
2. **MCP e API.** As notas viram contexto para IAs de fora (Claude, ChatGPT, Cursor). Notion, Heptabase, Craft, Capacities, Anytype, TickTick e o plugin Local REST API do Obsidian.
3. **Objetos e bancos de dados sobre as notas.** Propriedades tipadas, tipos de objeto e visualizações em tabela, quadro e calendário. Obsidian Bases (nativo desde 2025), Logseq DB, supertags do Tana, Anytype, Craft Collections, Notion.
4. **Local-first, offline e criptografia de ponta a ponta.** Até o Notion ganhou modo offline em 2025. Anytype, Reflect e o Sync do Obsidian e do Logseq criptografam.
5. ==🟡**Canvas e quadro branco.** Heptabase gira em torno disso; Excalidraw é o plugin nº 1 do Obsidian.
6. **Captura por voz no celular.** Falar e virar tarefa ou nota estruturada. O Todoist Ramble subiu a taxa de criação de tarefas de ~40% para ~62% e multiplicou por ~5 as assinaturas. Tana, Mem, Heptabase, TickTick e Reflect também.
7. **Notas de reunião e transcrição.** Tana, Mem, TickTick, Reflect.
8. **Fluxo de leitura.** Web clipper com modelos, anotação de PDF e EPUB, OCR de fórmulas, grifos sincronizados. Obsidian Web Clipper, Zotero 7, Heptabase, Capacities, Readwise.
9. **Tarefas e calendário dentro das notas.** O maior grupo de plugins do Obsidian. Notion Calendar, Capacities (CalDAV), TickTick (pomodoro, hábitos, matriz de Eisenhower).
10. **Nota diária como porta de entrada.** Roam, Logseq, Tana, Reflect, Craft, Heptabase, Obsidian.
11. **Publicar e compartilhar.** Notion Sites, Obsidian Publish, Tana Publish, Craft, Anytype, quadros públicos do Heptabase.
12. ==🟡**Repetição espaçada.** RemNote (FSRS, cartões gerados por IA a partir de PDFs e vídeos), plugin do Obsidian, Anki no Logseq.

---

## 3. O que o Kvasir não contempla

Comparação com o README e os documentos de `docs/`. **Falta** é o que não aparece em lugar nenhum; **Parcial** é o que existe só em parte; **Ideia** é o que já foi anotado como ideia, mas não decidido.

### Captura

| Funcionalidade                                               | Quem tem                                                | No Kvasir                                                                                                               |
| ------------------------------------------------------------ | ------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------- |
| ==🟡Nota diária / diário==                                   | Roam, Logseq, Obsidian, Tana, Reflect, Craft, Heptabase | **Falta.** Tudo começa num card dentro de uma trilha.                                                                        |
| ==🟡Caixa de entrada para anotar rápido sem escolher lugar== | Heptabase, Craft, Obsidian QuickAdd, Todoist            | **Falta.**                                                                                                                   |
| Captura por voz com transcrição                              | Todoist, Tana, Mem, Heptabase, TickTick                 | **Falta.**                                                                                                                   |
| App de celular, widgets                                      | Quase todos                                             | **Falta.** O app é só desktop.                                                                                               |
| Web clipper (salvar página como nota)                        | Obsidian, Notion, Capacities, Readwise                  | **Falta.**                                                                                                                   |
| Importar de outros apps                                      | Obsidian Importer, Logseq                               | **Parcial.** Abrir uma pasta existente mostra o que der para ler, o que serve para um vault de `.md`. Não importa do Notion. |

### Estrutura e links

| Funcionalidade                                | Quem tem                               | No Kvasir                                                                                                    |
| --------------------------------------------- | -------------------------------------- | ----------------------------------------------------------------------------------------------------------------- |
| Backlinks e menções não ligadas               | Todos                                  | **Ideia.**                                                                                                        |
| Prévia ao passar o mouse num link             | Obsidian, Roam, Logseq                 | **Ideia.**                                                                                                        |
| Embutir um trecho de outra nota (transclusão) | Roam, Logseq, Obsidian, RemNote        | **Falta.**                                                                                                        |
| Edição em tópicos e referência a blocos       | Roam, Logseq, Tana, RemNote            | **Falta.** A unidade é a nota inteira.                                                                            |
| Tags e apelidos                               | Todos                                  | **Parcial.** Seleções e tipos fazem papel de tag; apelidos são ideia.                                             |
| Modelos de nota (texto inicial)               | Templater, Notion, Craft, Anytype      | **Parcial.** O tipo de card é um preset de propriedades, mas não traz texto pronto para a nota.                   |
| Consultas e fórmulas                          | Dataview, Obsidian Bases, Notion, Tana | **Parcial.** Há filtros com regras e visualizações salvas, sem fórmulas nem propriedades calculadas pelo usuário. |
| Galeria / tabela de banco de dados            | Notion, Bases, Anytype                 | **Parcial.** Há lista, kanban e calendário; falta galeria.                                                        |

### Visual

| Funcionalidade                     | Quem tem                                     | No Kvasir                                                                                            |
| ---------------------------------- | -------------------------------------------- | --------------------------------------------------------------------------------------------------------- |
| ==🟡Canvas livre e desenho à mão== | Excalidraw, Obsidian Canvas, Heptabase       | **Ideia** (desenho dentro da nota). Um canvas livre vai contra a decisão de que o usuário não move cards. |
| Mapa mental                        | Plugins do Obsidian e do Logseq              | **Parcial.** A disposição radial lembra um mapa mental.                                                   |
| Slides a partir das notas          | Advanced Slides                              | **Falta.** Com LaTeX, seria o Beamer.                                                                     |
| Temas e ajuste de aparência        | Obsidian (Style Settings, Minimal), TickTick | **Parcial.** Só o tema escuro; outros temas ficam para o futuro.                                          |

### Leitura e pesquisa

| Funcionalidade                              | Quem tem                                      | No Kvasir                                                                           |
| ------------------------------------------- | --------------------------------------------- | ---------------------------------------------------------------------------------------- |
| ==🟡Anotar e grifar PDF e EPUB==            | Zotero, PDF++, Heptabase, Capacities, RemNote | **Ideia** (grifos que viram links). O app lê PDF e EPUB, mas não anota.                  |
| Integração com Zotero / importar `.bib`     | Zotero Integration, Obsidian                  | **Parcial.** Há biblioteca por trilha e busca por ISBN ou DOI, sem ligação com o Zotero. |
| ==🟡Grifos do Kindle e de apps de leitura== | Readwise                                      | **Falta.**                                                                               |
| Busca dentro dos PDFs e da bibliografia     | Omnisearch, Heptabase                         | **Ideia.** O runner (Ctrl Espaço) já busca em cards, arquivos e trechos das notas.               |
| Repetição espaçada e flashcards             | RemNote, Obsidian, Logseq + Anki              | **Ideia.** Também aparece como uma das formas de medir progresso.                        |

### Tarefas e tempo

| Funcionalidade                               | Quem tem                             | No Kvasir                                                                                     |
| -------------------------------------------- | ------------------------------------ | -------------------------------------------------------------------------------------------------- |
| ==🟡Lembretes e notificações==               | Todoist, TickTick, Notion, Craft     | **Falta.** Há datas e calendário, mas nada avisa.                                                  |
| Tarefas recorrentes                          | Todoist, TickTick, Tasks, Capacities | **Parcial.** O modelo segue o iCalendar (`RRULE`), mas a tela não mostra como criar uma repetição. |
| Datas em linguagem natural ("sexta que vem") | Todoist, TickTick                    | **Falta.**                                                                                         |
| ==🟡Bloco de tempo, pomodoro, hábitos==      | Day Planner, TickTick                | **Falta.** Tempo de estudo aparece só como ideia de medir progresso.                               |

### IA

| Funcionalidade                          | Quem tem                                      | No Kvasir |
| --------------------------------------- | --------------------------------------------- | -------------- |
| Conversar com o acervo                  | Notion, Mem, Heptabase, Capacities, Copilot   | **Falta.**     |
| Busca por significado e notas parecidas | Mem, Smart Connections, Heptabase             | **Falta.**     |
| Agentes que criam e editam notas        | Notion 3.0, Mem, Claudian                     | **Falta.**     |
| Servidor MCP / API para IAs de fora     | Notion, Heptabase, Craft, Capacities, Anytype | **Falta.**     |
| Escolher o modelo, inclusive local      | Capacities, Copilot, Logseq + Ollama, Anytype | **Falta.**     |

### Sincronização, privacidade e plataforma

| Funcionalidade                           | Quem tem                                  | No Kvasir                                                                             |
| ---------------------------------------- | ----------------------------------------- | ------------------------------------------------------------------------------------------ |
| Sincronizar entre computadores e celular | Obsidian Sync, Notion, Anytype, Logseq    | **Falta.** Como tudo é arquivo numa pasta, Dropbox, OneDrive ou git já funcionam por fora. |
| ==🟡Versionar com git==                  | Plugin Git do Obsidian                    | **Ideia.**                                                                                 |
| Histórico de versões da nota             | Notion, Craft, Mem, Capacities            | **Falta.** Só a lixeira do sistema ao excluir.                                             |
| Criptografia de ponta a ponta            | Anytype, Reflect, Obsidian Sync           | Não se aplica enquanto não houver sincronização própria.                                   |
| Plugins e API                            | Obsidian (10 mil plugins), Logseq, Zotero | **Falta.** As propriedades já são modulares, o que facilita abrir isso depois.             |

### Colaboração e publicação

| Funcionalidade                          | Quem tem                                                        | No Kvasir                                         |
| --------------------------------------- | --------------------------------------------------------------- | ------------------------------------------------------ |
| Editar junto em tempo real, comentários | Notion, Anytype, Heptabase                                      | **Falta.** O app é para uma pessoa.                    |
| Publicar na web / link público          | Notion Sites, Obsidian Publish, Tana, Craft, Anytype, Heptabase | **Falta.** O mais perto é o documento composto em PDF. |

---

## 4. O que o Kvasir tem e os outros não

Para não perder de vista o diferencial:

- **Dependência como estrutura.** Conexões de pré-requisito com estados (bloqueado, disponível, em andamento, concluído) e disposição calculada, como uma árvore de habilidades. Nenhum dos apps olhados faz isso nativamente.
- **Zoom semântico** com bolinhas, miniaturas e card completo.
- **LaTeX de primeira classe:** compilação embutida e rápida (Ctrl S), SyncTeX nos dois sentidos e compor um documento a partir de um caminho no grafo. No Obsidian isso exige plugins (Latex Suite) e não gera PDF.
- **Notas fantasmas** sugeridas a partir das seções da nota.
- **Grafo interno recursivo:** cada card pode ter um grafo próprio.
- **Mesmos dados, várias visualizações** (grafo, kanban, lista, calendário), com o calendário no padrão iCalendar.

---

## 5. Leitura rápida

- O que mais puxa downloads e que falta ao Kvasir: **modelos de nota**, **nota diária / captura rápida**, **busca e anotação em PDF**, **lembretes** e **IA sobre o acervo**.
- Tarefas, calendário e kanban, o maior grupo de demanda, o Kvasir já cobre pelo modelo de propriedades e visualizações.
- Canvas livre é muito usado, mas bate de frente com a decisão de que a posição dos cards é sempre calculada.

---

## Fontes

- Downloads dos plugins do Obsidian: <https://raw.githubusercontent.com/obsidianmd/obsidian-releases/master/community-plugin-stats.json> e nomes em <https://raw.githubusercontent.com/obsidianmd/obsidian-releases/master/community-plugins.json>
- Marketplace do Logseq: <https://raw.githubusercontent.com/logseq/marketplace/master/stats.json>
- Notion 3.0 (agentes): <https://notion.com/releases/2025-09-18>
- Notion offline e MCP: <https://www.notion.com/releases/2025-08-19>
- Números do Notion: <https://sqmagazine.co.uk/notion-statistics>
- Obsidian Bases: <https://alternativeto.net/news/2025/8/obsidian-launches-new-bases-plugin-for-database-workflows-and-property-format-changes>
- Obsidian Web Clipper: <https://obsidian.md/blog/save-the-web/>
- Logseq DB: <https://discuss.logseq.com/t/whats-new-with-logseq-db-may-16th-2026/35020>
- Tana 2025: <https://outliner.tana.inc/articles/whats-new-in-tana-2025-product-updates> e <https://outliner.tana.inc/docs/tana-meeting-notetaker>
- Anytype 2025: <https://blog.anytype.io/our-journey-and-plans-for-2025/>
- Capacities: <https://capacities.io/whats-next>
- Heptabase 2025: <https://wiki.heptabase.com/changelog/2025>
- Mem 2.0: <https://alternativeto.net/news/2025/10/mem-2-0-relaunches-with-smarter-note-taking-tools-offline-support-and-a-new-agentic-chat>
- Craft: <https://apps.apple.com/us/app/craft-docs-notes-tasks-ai/id1487937127>
- Reflect: <https://tooldirectory.ai/tools/reflect>
- Roam em 2026: <https://dev.to/onsen/roam-research-review-2026-is-it-still-worth-it-2kin>
- Zotero 7: <https://www.zotero.org/blog/zotero-7/>
- RemNote: <https://www.remnote.com/feature/ultimate-spaced-repetition>
- Todoist Ramble: <https://techcrunch.com/2026/01/21/todoists-app-now-lets-you-add-tasks-to-your-to-do-list-by-speaking-to-its-ai/>
- TickTick: <https://www.ticktick.com/>
- Enquete do Android Authority: <https://www.androidauthority.com/obisidian-alternatives-poll-results-3583611/>
- Estudo com pesquisadores usando Obsidian: <https://www.arxiv.org/pdf/2509.20187>
