# Cards e notas

## Tipos de card

O **tipo** do card é o que define o desenho e o que ele mostra (D-117, 16/12/2026): Módulo, Assunto, Atividade, Nota, Vídeo e Projeto, cada um com o seu ícone. Até a D-117 isto se chamava **forma**, e havia também tipos criados pelo usuário, com nome, ícone e propriedades iniciais; esses saíram, porque as formas já diziam o que o card é.

- **Novo ›** no clique direito do grafo e o **+** da trilha no explorador mostram **Card** e um item para cada tipo; o card já nasce com ele.
- **Tipo ›** no clique direito do card troca o tipo, só deste card. Só aparecem disponíveis os tipos que o card pode ter (D-111).
- Qualquer card pode ganhar propriedades novas a qualquer momento, de qualquer tipo.

## Desenho de cada tipo

O **tipo é de cada card** (D-105, D-117) e muda pelo clique direito, em **Tipo ›**. Um card com cards internos aparece sempre como Módulo (D-98). Cards de antes da D-105 recebem, uma vez, a forma que o tipo deles tinha. O tipo muda só o desenho do card, nunca as regras: qualquer card continua editável. Protótipos na página **Ideias** do Figma.

| Tipo | Desenho |
| --- | --- |
| **Módulo** | Fichário: aba na cor do estado, pilha de cards atrás, prévia do grafo interno em bolinhas e barra de progresso. Expandido, cresce no lugar e mostra lado a lado as propriedades (tarefas, bibliografia, vídeos, relacionados) numa coluna à esquerda e o grafo interno com as mesmas formas à direita; as setas continuam presas na borda dele. |
| **Assunto** | O card comum, com a faixa de estado. |
| **Atividade** | Ingresso: canhoto com o dia do prazo, picote, subtarefas e contagem regressiva. Concluída, mesmo fechada, imita o canhoto do ingresso aberto: o canhoto sai rasgado e um pouco inclinado, verde, com o dia e o mês do prazo (ou ✓ sem prazo) e o carimbo ENTREGUE, e o título fica riscado (17/12/2026). Vencida, mesmo fechada, o canhoto sai amassado e vermelho com VENCIDA. Expandida, vira um ingresso aberto (veja abaixo): abaixo de ENTREGUE fica o dia em que foi concluída, guardado no estado do card (`doneOn`) ao virar concluída e apagado ao deixar de ser; abaixo de VENCIDA não fica data (18/12/2026). |
| **Nota** | Papel de vidro na cor escolhida pelo usuário, com o grafo aparecendo por trás, preso com fita translúcida. Expandida, a própria folha cresce (veja abaixo). |
| **Vídeo** | Miniatura do primeiro vídeo do card ocupando o card, com o play e a duração, um check para marcar como concluído e, embaixo, uma faixa escura com o título e o canal. O play abre o navegador. Expandido, fica estreito, com a miniatura maior e as propriedades embaixo (veja abaixo). |
| **Baralho** | Capa própria, anel com as cartas do dia e as contagens de novas, aprendendo e revisão; a borda das cartas aparece embaixo. O baralho é um objeto próprio, e não um card (D-115): só aparece num grafo onde foi posto, por Adicionar › Baralho, com links tracejados até os cards ligados. |
| **Flashcard** | Lombada à esquerda na cor do baralho; pergunta em cima e resposta borrada embaixo até revelar. As notas da revisão (De novo, Difícil, Bom, Fácil) ficam na tela de revisão, fora do card. Só aparece dentro do baralho, nunca no grafo (D-115). |
| **Projeto** | Aponta para um repositório do GitHub. Fechado: fundo escuro de terminal (só no visual, nada se digita), faixa de estado em cima, dono e nome do repositório, o último commit em fonte mono (mensagem, hash, branch e quando), estrelas, issues e PRs abertos e, embaixo, a barra de linguagens nas cores do GitHub. Expandido: veja abaixo. |
| **Arquivo** | Cabeçalho com nome e extensão e, embaixo, a miniatura: página atual do PDF, capa do EPUB ou a própria imagem. |

Baralho, Flashcard e Arquivo são formas do próprio app. As outras seis o usuário escolhe para os seus cards e tipos.

**Módulo é o nome da forma, não do tipo.** O tipo continua com o nome que a trilha quiser: Disciplina numa grade de faculdade, Etapa num roteiro, Módulo num curso, Projeto num trabalho. Qualquer tipo pode usar a forma Módulo. Não confundir com os módulos da barra lateral (D-84), que são visualizações do app.

**Fita da nota:** sorteada quando a nota é criada e gravada no card, para não mudar depois. Chances: fita no centro levemente torta 50%, fita deslocada à direita 24,4%, duas fitas nos cantos 18,3% e uma fita só no canto 7,3%.

**Zoom bolinha:** módulo é um quadrado com sombra de pilha, assunto é um círculo, atividade é um anel (cheio quando concluída), nota é um quadradinho na cor dela, baralho são duas cartas, flashcard não aparece e arquivo é uma folhinha com o canto cortado.

## Estrutura do card

Inspirada nas caixas de um diagrama de classes, com compartimentos separados por linhas:

1. **Faixa de estado** no topo (azul, amarelo, vermelho ou verde).
2. **Cabeçalho:** o título e o botão **expandir** (mostra todas as propriedades). O grafo interno abre pelo menu do card (clique direito): **Criar grafo interno**, ou **Abrir grafo interno** quando ele já existe.
3. **Tarefas:** o checklist, se o card tiver essa propriedade. As concluídas ficam marcadas e riscadas.
4. **Rodapé:** a barra de progresso com a contagem (5/9), se o card tiver essa propriedade, e o ícone do tipo.

**Progresso:** soma as tarefas concluídas e os cards concluídos do grafo interno. Ao chegar a 100%, o card fica **Concluído** sozinho.

**Ao expandir,** todas as propriedades do card aparecem entre as tarefas e o rodapé. Por exemplo:

- **Bibliografia:** os livros escolhidos para a disciplina ou o módulo.
- **Vídeos:** links do YouTube, cada um com a miniatura 16:9, o título, o canal e a data de publicação. Um clique abre o vídeo no navegador.
- **Relacionados:** o que está ligado ao card mas não faz parte dele, como livros avulsos e repositórios git.

**Card de forma Módulo expandido:** as mesmas propriedades ficam numa coluna à esquerda (tarefas, bibliografia, vídeos, relacionados), e à direita aparece o grafo interno, com as mesmas formas dos cards de fora. O card cresce no lugar, os vizinhos abrem espaço e as setas continuam presas na borda dele. No cabeçalho fica recolher (˄); o grafo interno abre com duplo clique na prévia ou pelo menu do card.

**Vídeo, Atividade e Nota expandidos (D-106):** cada um abre no lugar do seu jeito, com recolher (˄) no canto (sem maximizar, que é só do Módulo, por causa do grafo interno), os vizinhos abrindo espaço e as setas presas na borda.

- **Vídeo:** estreito, só um pouco mais largo que o card fechado (360 contra 260). A miniatura aparece inteira em 16:9, com o play e a duração; como no card fechado, o play abre o vídeo no navegador. Embaixo ficam o título, o canal e a data, que vêm do link, e depois as propriedades do card numa coluna: data, tarefas (com a lista), bibliografia e relacionados. Tipo e estado não aparecem, porque a faixa do topo já mostra o estado. Não há anotações nem capítulos, porque o app só tira do link o título, o canal, a data, a duração e a miniatura.
- **Atividade:** ingresso aberto. O canhoto cresce com o dia e o mês do prazo, a hora, a contagem regressiva e o círculo grande de concluir. Depois do picote ficam o título e as subtarefas com a barra de progresso e, numa segunda coluna, entrega (arquivo), lembretes, bibliografia e do que a atividade depende. Concluída, o canhoto se solta um pouco do corpo, fica verde e ganha um carimbo **ENTREGUE** com a data e a hora da conclusão; as subtarefas ficam riscadas. Vencida (prazo passou sem concluir, D-110), o canhoto fica vermelho, amassado (facetas pequenas em tons de vermelho bem próximos e contorno irregular) e ganha o carimbo **VENCIDA** com o prazo; o círculo de concluir fica vermelho e vazio, aparece "venceu há N dias" sob o título e a barra de progresso fica vermelha.
- **Nota:** a folha de vidro só cresce, continua presa pela mesma fita e mostra o texto compilado inteiro. Embaixo, depois de uma linha fina na cor da nota, ficam as ligações da nota (cards e pontos de vídeo) e as cores para trocar a da nota.

**Projeto expandido (D-109):** estreito (380), com a faixa de estado em cima e, no canto, ↗ (abre o repositório no navegador) e recolher. Mostra o dono e o nome, a descrição, os tópicos, estrelas, issues e PRs abertos, a barra de linguagens com a legenda e o começo do README. Embaixo, as propriedades do card: tarefas com a lista, relacionados e as demais que o card tiver; sem tipo e estado. Tudo vem da API pública do GitHub: repositório privado pede um token nas configurações, e sem token a API limita as consultas (60 por hora), então o app guarda os dados no card e atualiza de tempos em tempos. Sem internet, mostra o que guardou.

**Visual:** cards opacos, uma sombra branca bem leve para contrastar com o fundo quadriculado, e a borda quando o card está selecionado.

## Grafo interno

- **Abrir grafo interno**, no menu do card, **troca a tela inteira** pelo grafo interno, com o caminho no topo. Não é um modal. **Criar grafo interno** abre o nível vazio, pronto para receber cards.
- **Os cards internos são exatamente iguais aos de fora.** É um grafo dentro do card. Em Cálculo II: Funções de várias variáveis → Limites → Derivadas parciais → (Gradiente, Máximos e mínimos → Lagrange, Integrais duplas → Integrais triplas e Coordenadas polares).
- O espaço interno também aceita **notas** e **arquivos**, ligados aos cards por links.
- Um menu **Exibição** no topo tem interruptores para links, conexões, notas, arquivos, concluídos e bloqueados, e os concluídos normais, apagados ou ocultos. A posição dos cards vem sempre da disposição.

## Nota principal e notas internas

- A tela do card alterna entre **Nota** e **Grafo**.
- **Cálculo II** tem uma **nota global principal**.
- **Clicar num card interno** abre a nota dele. Uma **seta de voltar** leva à nota principal, e o caminho completo aparece no topo (Engenharia de Computação › Cálculo II › Derivadas parciais).
- O progresso mostrado no topo é o do card aberto.

## Arquivos

Cada tipo de arquivo tem a sua forma de exibição no grafo. Por exemplo:

- **PDF:** um **card comprido**, com uma prévia 9:16 da página, o nome e um botão de expandir. **Expandido**, mostra tipo, tamanho, páginas, data em que foi adicionado e pasta.
- **EPUB:** o mesmo card comprido, com a capa no lugar da página. Abre no leitor do app, com o texto refluindo na largura, o sumário e a posição de leitura guardada.

## Notas pontuais e fantasmas

- **Notas pontuais:** cards sem propriedade especial, só texto ou uma anotação. Por terem peso baixo, só aparecem no zoom próximo, perto do card ligado a elas que está em foco.
- **Notas fantasmas:** sugestões de novos cards, translúcidas e com contorno tracejado, só com o título. Aparecem ao lado do card quando a nota ganha uma divisão: `\section`, `\chapter` ou um título em Markdown. O botão tracejado **Criar card** transforma a fantasma num card solto no mesmo grafo, com uma nota própria para aprofundar aquela divisão e só um link (tracejado) com o card que sugeriu, nos dois sentidos, sem dependência (17/12/2026); a sugestão não volta enquanto o link existir; o **×** no topo recusa. A divisão continua na nota principal.
- **Notas do leitor (29/12/2026):** o diálogo **Nota** do leitor tem o campo **Trilha** (Nenhuma por padrão). Escolhida uma trilha, aparece **Módulo**, com os Módulos dela em qualquer nível e "Sem módulo" para a raiz; ao salvar, a nota vira um card do tipo Nota ali, com o texto da nota e o trecho grifado em `quote`. Cada nota do leitor tem um nome próprio (`nota-…`), guardado com a marcação em `reading.yaml`, e o arquivo do card criado leva esse nome.
- **`\nota{nome}{texto}` também liga notas do leitor:** depois de `\nota{` o editor oferece, além das notas do nível, todas as notas do leitor, tenham ido para uma trilha ou não. Se nenhum card do nível tem esse nome, a nota aparece ao lado do card como um **post-it fantasma** amarelo e tracejado; o clique oferece **Criar nota**, que faz um card do tipo Nota no mesmo nível, com o nome da nota, e o `\nota` passa a ligá-lo; o **×** recusa e a sugestão não volta. Em `.md`, `[[nome]]` faz o mesmo.

## Editor do card

A solução para editar as informações da nota que não são texto.

- **Abre no lugar do card**, sobre o grafo escurecido, com um clique duplo num card existente ou ao criar um card novo. **Pronto** ou Esc fecha.
- **Conteúdo do painel:**
  - nome editável;
  - chips do estado e das seleções, só os que o card tem, e, no card do tipo Nota, a paleta de cor (D-82);
  - as propriedades do card e um único **+** ao lado de "Propriedades", que escolhe o que adicionar: tipo, estado, tarefas, data, seleção, texto ou barra de progresso. Um card novo nasce só com o estado: tipo, tarefas e datas vêm quando o usuário quiser (decidido em 19/11/2026). O **título do card** pode ser curto (Cálculo II), e o nome completo, se houver, fica numa propriedade de texto;
  - **datas**, cada uma com nome, dia e hora opcional, e "+ Adicionar data";
  - **tarefas**, com alça para reordenar, caixa para marcar, edição no lugar, remover e "+ Adicionar tarefa";
  - **bibliografia**, com a ★ para principal ou complementar e a busca por título ou autor na Biblioteca e, por **Buscar livro**, a busca online por ISBN ou DOI;
  - **vídeos:** colar o link do YouTube no campo; o app busca o título, o canal, a data e a miniatura. Sem internet, o link fica guardado e a busca tenta de novo depois;
  - **relacionados** (vincular nota, livro ou repositório);
  - rodapé com **Excluir card** (ou Descartar, no card novo) e **Pronto**.
- **No card novo:** ele fica selecionado no grafo e o título vem selecionado, pronto para digitar o nome; não há seções até o usuário adicionar propriedades pelo **+**.
- **Com o PDF:** o PDF da nota aparece à direita, com abas para editar o LaTeX ou recolher, o zoom (− e +) e o botão **Salvar PDF**.
- **Nota Markdown:** o editor `.md` à esquerda e o papel à direita, feito de HTML no WebView. Como no `.tex` (D-80), o texto se salva sozinho e o papel só muda com Compilar ou Ctrl S. Clique duplo no papel leva o cursor ao trecho correspondente.
- **Interface única:** editor do card à esquerda, editor `.tex` no centro e PDF à direita, tudo na mesma tela.

## Bibliografia

Há uma **Biblioteca** só, a pasta `.kvasir/library/` do acervo, ignorada pelo git (D-85, D-96), ou uma pasta externa escolhida nas configurações: um livro usado em vários cards existe uma vez só, e as notas guardam só o link para ele. Cada card escolhe da biblioteca os seus livros, marcando-os como principais ou complementares.

No editor do card, a seção **Bibliografia** lista as obras do card: livros, slides e artigos da Biblioteca. O campo "Adicionar da Biblioteca" busca por título ou autor, e Enter adiciona a primeira obra encontrada. A ★ marca as principais. Um clique abre a obra no leitor. Se o arquivo sumiu da Biblioteca, a obra continua na lista como fantasma, apagada e riscada, até o arquivo voltar ou ela ser removida. O card expandido no grafo mostra as mesmas obras. Na Estante, o livro mostra os cards que o citam.

No editor LaTeX, **Inserir citação** lista primeiro as obras do card e, depois de uma linha, o resto da Biblioteca. A chave é o sobrenome do primeiro autor com o ano, como `stewart2013`. O `.bib` da trilha é escrito sozinho com as obras citadas.
