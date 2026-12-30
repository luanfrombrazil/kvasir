# Interface

O que já está desenhado no Figma, seção por seção.

## Diretrizes visuais

- **Tema escuro**, com as cores e os estilos de texto do arquivo (Roboto na interface, com a Roboto Medium nos títulos, e JetBrains Mono no código-fonte das notas; a Inter foi trocada pela Roboto em 19/11/2026 por parecer esticada).
- **Fundo do espaço:** liso, pautado, pontilhado ou quadriculado, à escolha. Os três últimos usam uma grade dinâmica de dois níveis: ao aproximar, quadrinhos 5 vezes menores surgem aos poucos; ao afastar, os menores somem e os maiores assumem.
- **Cards opacos,** com uma sombra branca bem leve. Nada translúcido.
- **Estado só pela cor da faixa,** sem rótulo de texto.

## Teclado nos formulários

- **Tab passa ao próximo campo e Shift+Tab volta,** como num formulário HTML, em todo fluxo de criação e edição do app: editor do card, datas, tarefas, propriedades, flashcards, configurações, diálogos e janelas. A ordem segue a da tela, de cima para baixo e da esquerda para a direita.

## Componentes

- **Card de trilha:** variantes recolhido e expandido, mais a propriedade Maximizar.
- **Card de trilha — níveis de zoom:** variantes Miniatura e Médio.
- **Nota, Livro avulso e Arquivo:** o arquivo tem as variantes recolhido e expandido, com a prévia 9:16.
- **Interruptor:** ligado e desligado.

## Card maximizado

1. **Grafo interno:** modal com o grafo de Cálculo II, notas e arquivos. Botão Exibição e menu de interruptores.
2. **Nota principal:** a folha de Cálculo II.
3. **Nota de um card interno:** Derivadas parciais, com a seta de voltar e o caminho completo.
4. **Edição LaTeX:** o `.tex` e o PDF lado a lado.
5. **Nota espiando:** a tira do papel na borda direita, com a aba **<**.
6. **Nota ao lado:** o papel aberto sobre o grafo, com a aba **>**.

## Níveis de zoom

Do mais longe para o mais perto:

1. **Bolinha:** bolinhas na cor do estado, próximas pelo quanto se referenciam, com tamanho pelo peso e hover com o nome.
2. **Miniatura:** miniaturas sem texto, só a faixa do estado e o progresso, com as conexões e hover mostrando o título e o progresso.
3. **Médio:** o card menor, com título e progresso legíveis.
4. **Próximo:** o card completo, com as notas pontuais e os links.

## Barra de módulos

- **Uma barra de ícones à esquerda,** sempre visível, como no VS Code e no Obsidian (D-84): explorador, busca, grafo, kanban, lista, calendário, estante, flashcards e versões. Embaixo, o tomate do Foco, o acervo e as configurações.
- **Clique direito** abre um menu com uma caixa por módulo, para mostrar ou ocultar. O grafo também pode ser ocultado.
- **Sem abas de visualização.** Grafo, kanban, lista, calendário, estante e versões aparecem no centro ao clicar no ícone; a barra de cima mostra só a trilha e as ferramentas do módulo. Só documentos abertos (nota, livro, slides) ganham abas.

## Tela inicial

Quando não há nada aberto no centro aparece o **Início B**: os atalhos **Nova nota**, **Nova trilha**, **Ir para arquivo** e **Comandos** no topo e, embaixo, **Recentes**, **Próximos** e **Continuar lendo**, de todas as trilhas. Clicar num card abre a trilha dele com a câmera no card; clicar num livro abre o leitor. Regras em [modelagem.md, 5.1](modelagem.md).

## Configurações

Uma janela própria, com as categorias à esquerda em dois grupos (reorganizada em 30/12/2026):

- **Kvasir:** Geral (pasta do acervo, o que fazer ao adicionar arquivos, cards internos no explorador e a seção **Exibição**, com os módulos da barra ligados e desligados), Trilha, Editor (Autor padrão, Modo Vim, Sugestões de cards e o compilador LaTeX, que depende da máquina), Ações e atalhos (o duplo clique e o Enter de cada tipo, depois as teclas), Aparência, Notificações, Git e IA (MCP).
- **Trilha** é uma página só, com a trilha escolhida no topo dela: Estados e seleções, Nota (formato da nota e preâmbulo, as únicas opções de LaTeX que valem por trilha), Visualização (disposição, fundo, conexões e links do grafo daquela trilha; muda na hora se ela estiver aberta) e Repositório (o link da trilha, o mesmo da página Git).
- **Git:** Identidade (nome e e-mail das versões; vazio usa o git da máquina), Conta (servidor, vazio para o GitHub ou o endereço de um GitLab ou Gitea, e o token de acesso com Testar conexão; o app só cria repositório no GitHub), Versões (ver novidades dos autores ao abrir o app, sem baixar nada, num aviso com Ver; mensagem padrão com `{data}`, `{trilha}` e `{mudanças}`, e sem `{mudanças}` o que mudou vem depois de dois-pontos; executável do git) e Repositórios (o link do Acervo geral e de cada trilha, que Salvar grava sem enviar nada; vazio tira).
- **Módulos**, cada página só com o módulo ligado: Biblioteca, Grafo, Calendário, Flashcards e Foco.

As Propriedades órfãs saíram das configurações.

- **Calendário:** visualização ao abrir (Mês, Semana ou Dia), primeiro dia da semana (domingo ou segunda), fim de semana, número da semana, concluídos; início e fim do dia de trabalho (as outras horas ficam sombreadas e a semana abre no início), 24 h ou AM/PM, fuso horário (o das datas, dos avisos e do "agora"); duração e aviso de uma data nova com horário; datas no mesmo horário permitidas, destacadas ou recusadas (ao arrastar, criar ou esticar); e as trilhas no calendário.
- **Flashcards:** agendador, retenção, novos e revisões por dia, a hora em que o dia de estudo vira; etapas de aprendizado e de reaprendizado (escritas como `1m 10m 1h 1d`), intervalo de graduação e do Fácil (só no SM-2), intervalo máximo; os novos depois das revisões, antes ou misturados, e embaralhar (a mesma ordem o dia todo); a sanguessuga (depois de N erros na revisão a carta é marcada ou suspensa; 0 desliga; Reiniciar tira a marca); o tempo até a próxima nos botões, responder com 1 a 4 e com Espaço e Enter.
- **Foco:** duração da sessão, foco, pausas, pausa longa a cada, pular pausas curtas, começar pausas e focos sozinho, som ao trocar, questionário no fim e as perguntas, editadas na própria página.
- **Notificações:** avisos de datas e lembretes, notificação do sistema (com a janela fora de uso), segurar durante o foco, som no aviso, minutos do Adiar, fechar sozinho depois de N segundos; e os sons: volume, e um arquivo para o aviso, a pausa e o foco (wav, mp3, aiff, m4a), com Ouvir e Padrão (o bipe do sistema).

## Configurações › Grafo

Uma página do grupo Módulos, que só aparece com o grafo ligado. Na ordem: **Setas** (espessura), **Roda do mouse** (mover na horizontal, na vertical e zoom) e, fechado, **Avançado**, com os ajustes de cada disposição que vieram do laboratório (23/12/2026). Os valores e o que cada um faz estão em [grafo-e-conexoes.md, "Ajustes do grafo"](grafo-e-conexoes.md).

- **Quatro grupos, em duas colunas:** Setas (espessura), Por dependência e Radial à esquerda; Por forças à direita. O zoom semântico não tem ajuste: as trocas são fixas (07/12/2026). O fundo não tem controles aqui: o tipo de fundo fica em Trilha, na seção Visualização, e o desenho da grade é fixo. O resfriamento e o raio magnético do card solto são fixos e não aparecem.
- **Cada ajuste é uma linha** com o nome, um controle deslizante e o valor ao lado, que também aceita digitar. Sem texto de ajuda na tela.
- **Prévia ao vivo:** um grafo pequeno abaixo dos controles, com o fundo, se rearruma enquanto o controle desliza. A prévia mostra a disposição do grupo que está sendo mexido. Na tela do Figma ela está em Por forças, com as conexões retas.
- **Restaurar padrões** no rodapé volta todos os valores ao padrão.

## Explorador e nova trilha

- **Explorador em árvore à esquerda,** colapsável. Mostra trilhas, pastas, cards (com a cor do estado), notas `.tex` e arquivos. Tem busca de arquivos da trilha (Ctrl F). O **+** do topo, ao lado do botão de recolher, cria uma trilha nova; cada trilha tem, ao lado da contagem de cards, um **+** que cria um card na raiz dela e abre o editor do card. Não há botão grande de nova trilha no rodapé (decidido em 19/11/2026). Arquivo guardado só pelo caminho mostra ↗; caminho quebrado aparece riscado em vermelho com ⚠.
- **Explorador recolhido:** fica só a barra de módulos, de 48 px.
- **Nova trilha sem diálogo:** o **+** do topo cria a trilha na hora, como uma linha nova na árvore com o campo de nome aberto, e o espaço vazio da trilha abre ao lado.

## Editor do card

1. **Clique duplo num card existente:** o painel estendido.
2. **Card novo:** o painel com o título focado e a escolha do tipo.
3. **Editor no lugar do card, com o PDF à direita:** o espaço desliza para a esquerda.
4. **Interface única** (1920×1080): editor do card, `.tex` e PDF.

## Página Telas

A página **Telas** do Figma é a versão atual (a página Ideias guarda só ideias novas, ainda não aprovadas). Cada interação, com o que faz nos dados, está em [modelagem.md, seção 5](modelagem.md). As seções:

- **Componentes:** ícones, botão, chip de opção, barra da trilha (uma variante por visualização, com Minimizar, Maximizar e Fechar), explorador com a barra de módulos, cartão, nota fantasma e elementos (imagem, repositório, arquivo só pelo caminho, arquivo não encontrado).
- **Visualizações:** kanban agrupado por estado e por outra seleção, lista, grafo com filtros, calendário em mês e em semana.
- **Grafo:** criar conexão arrastando, notas fantasmas, zoom próximo com elementos, adicionar arquivo, link automático, buscar arquivo e soltar num card.
- **Notas, bibliografia e LaTeX:** compilando, erro, busca de livros e compor documento.
- **App:** primeira abertura, runner (Ctrl Espaço, rodar comandos e buscar arquivos em tudo), paleta de comandos (Ctrl P) e as configurações, incluindo a aba **Grafo** com os ajustes da física e do zoom.
- **Explorador recolhido, card expandido, níveis de zoom, disposição radial, prévia do PDF, edição do card, nota Markdown, Google Calendar e card novo fixo.**
- **Flashcards e baralho:** a versão em colunas por fase (D-114) foi substituída pela da seção **Flashcards e baralhos estilo Anki** da página Ideias (291:19313, D-115): lista e capas dos baralhos, página do baralho, revisão, criar em janela, editar em painel lateral e o baralho no grafo. Regras em [modelagem.md, 2.3.3 e 5.11](modelagem.md).
- **Barra de módulos e tela inicial:** o Início B e o menu do clique direito na barra.
- **Estante:** grade com o painel do livro (Estante A), carrossel por trilha (Estante B) e a Estante com slides e artigos, com o leitor de slides.
- **Leitor:** lendo, controles depois de um clique, sumário, marcações e notas, busca, página dupla com o painel Aa, páginas como papel e rolagem infinita, mais os quatro estilos de página.
- **Versões:** a tela do módulo Versões, uma linha por trilha.
- **Colunas de encaixe (D-83):** a coluna pela dependência, arrastando um card e o card na coluna nova. O guia das colunas é só explicação e não aparece no app.
- **Formas dos cards (D-82):** disciplina, atividade, baralho, arquivo, flashcard e nota com fita, também no zoom bolinha.
- **Foco, caixa de entrada e lembretes (D-88 a D-91):** montar sessão, sessão em andamento com o anel do tomate (azul no foco, verde na pausa), questionário, opções avançadas, e as notificações do Windows com a caixinha de captura.

## Estante e leitor

- **Estante:** capas em grade com progresso e abinhas das marcações, ou em carrossel por trilha. O painel do livro mostra só dados, progresso e Continuar leitura (D-85).
- **Leitor:** só o texto numa coluna; a janela toma o tema da página (App segue o tema do app; Clara, Sépia e Escura põem o app no Claro, Sépia ou Escuro); os controles aparecem com um clique no meio da página (D-86). Regras em [modelagem.md, 2.6 e 5.13](modelagem.md).

## Foco

- **Tomate monocromático** embaixo na barra de módulos. Clicar abre um menu horizontal: relógio com as divisões de foco e pausa, minutos, Pular pausas curtas e Iniciar foco. As outras opções ficam em Configurações › Módulos › Foco.
- **Sem texto de tempo:** durante a sessão, um anel de progresso em volta do tomate, azul no foco e verde na pausa.
- **Captura rápida:** o atalho do sistema sempre abre uma caixinha flutuante já com a seleção ou a área de transferência colada; Enter salva na caixa de entrada. Regras em [modelagem.md, 2.3.4](modelagem.md).

## Quadro de ideias

**Ideias — checklist, bibliografia e informações da nota:**

- **A.** Onde as informações moram.
- **B.** Onde aparecem e como se editam.
- **C.** De onde vem o checklist ao criar a nota.
- **D.** Como definir a bibliografia.

Ver [ideias em aberto](ideias-em-aberto.md).
