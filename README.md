# Kvasir

> Em desenvolvimento.

Um app para organizar o que você estuda, pesquisa e planeja. Suas notas viram cards ligados entre si, e você vê o caminho inteiro: do que já sabe até o que vem depois.

Pense numa graduação, num idioma ou num projeto grande. Hoje esse conhecimento fica espalhado: a ementa num PDF, as anotações num editor, as provas no calendário, os livros numa pasta, as tarefas numa lista. No Kvasir tudo isso se ne. Cada matéria, capítulo ou etapa é um card com a sua nota, as suas tarefas, as suas datas e os livros que você usa, e os cards se ligam pela ordem em que fazem sentido. Assim dá para ver de uma vez o que você já domina, o que está estudando agora e o que ainda depende de outra coisa.

O mesmo conteúdo aparece do jeito que a hora pede: um mapa para planejar, um quadro para acompanhar o andamento, um calendário para não perder prazos, uma estante para ler. Você escreve suas notas em LaTeX ou Markdown, lê seus livros, revisa com flashcards e mantém o foco com pomodoro, sem trocar de programa. 

![Uma trilha de estudo no grafo](docs/imagens/01-grafo-criar-conexao.png)

---

## O que ele faz por você

### Monte o seu plano de estudo como uma árvore

Ligue as matérias, os capítulos ou as etapas de um projeto pela ordem em que precisam acontecer. O app arruma tudo sozinho e mostra o que já dá para começar e o que ainda depende de outra coisa, como uma árvore de habilidades de jogo. Cada card pode ter o seu próprio grafo por dentro, com os assuntos daquela matéria.

![Arrastando um card para outra coluna do plano](docs/imagens/15-colunas.png)

### Mostra as mesmas notas do jeito que você precisa

As notas são as mesmas, e você escolhe como ver: grafo, kanban por estado, lista ou calendário com as suas provas e entregas. Mudou num lugar, mudou em todos.

![Kanban agrupado por estado](docs/imagens/02-kanban-por-estado.png)

![Calendário com as datas das trilhas e do Google](docs/imagens/07-calendario-evento-google.png)

### Escreve em LaTeX com o PDF ao lado

Notas em LaTeX com o PDF compilado do lado, sem instalar nada além do app. Um clique duplo no PDF leva direto à linha do texto. Tarefas, datas e bibliografia ficam no próprio card.

![Editando o card e a nota LaTeX](docs/imagens/03-edicao-do-card-com-nota.png)

### Junta os seus livros num lugar só

Uma estante com seus livros, artigos e slides. O leitor guarda onde você parou, tem modo noturno, página dupla ou rolagem contínua, e as marcações ficam ligadas às suas notas.

![Estante](docs/imagens/11-estante.png)

![Leitor de livros](docs/imagens/12-leitor-modo-teatro.png)

### Mantenha o foco

Pomodoro com um clique, captura rápida de qualquer programa do Windows para uma caixa de entrada, e lembretes que esperam a sua pausa.

![Foco](docs/imagens/13-foco.png)

### Revisa com flashcards

Cada card pode ter o seu próprio baralho de flashcards sobre aquele assunto. A repetição espaçada mostra cada carta na hora certa de revisar.

![Flashcards por fase](docs/imagens/16-flashcards.png)

### Abre onde você parou

A tela inicial mostra o que você mexeu por último, as próximas datas e os livros que está lendo.

![Tela inicial](docs/imagens/14-inicio.png)

---

## Seus arquivos continuam seus

As notas são arquivos `.tex` ou `.md` comuns, numa pasta do seu computador. Abrem em qualquer editor, mesmo sem o app.

---

## Estado do projeto

Em desenvolvimento, em Java 25 com JavaFX. As telas acima são os protótipos do Figma; a interface do app ainda está sendo construída.

| Documento | Conteúdo |
| --- | --- |
| [Modelagem](docs/modelagem.md) | Casos de uso, modelo de dados e cada interação das telas |
| [Grafo e conexões](docs/grafo-e-conexoes.md) | Trilhas, dependências, disposições e zoom |
| [Cards e notas](docs/cards-e-notas.md) | Tipos de card, propriedades e o editor |
| [LaTeX](docs/latex.md) | Formato das notas e compilação |
| [Interface](docs/interface.md) | Telas desenhadas no Figma |
| [Implementação](docs/implementacao.md) | Fases, branches e como rodar |
| [Stack](docs/stack.md) | Versões, como rodar e os pacotes do código |
