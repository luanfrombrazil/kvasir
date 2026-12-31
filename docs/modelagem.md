# Modelagem do Kvasir (rascunho)

> Rascunho para discussão, de 07/11/2026. Os diagramas são Mermaid, que o GitHub e o Obsidian desenham sozinhos.

## Modelos adotados

| Modelo | Seção | Para que serve |
|---|---|---|
| **Casos de uso** | 1 | Lista o que o usuário faz no app. Vira o escopo da v1 e o checklist de funcionalidades. |
| **Modelo de domínio** | 2.1, 2.2, 2.4, 2.5 | Fixa os conceitos (trilha, card, nota, conexão, link, propriedade, tipo, arquivo, repositório, livro), as cardinalidades e como tudo aparece no disco. |
| **Visualizações e filtros** | 2.3 | Separa os dados (trilha, cards, propriedades) da forma de ver (grafo, kanban, lista, calendário). É o que deixa o app ganhar visualizações novas sem mexer no modelo. |
| **Diagrama de estados do card** | 3 | Mostra quando o app atualiza o estado sozinho (dependências concluídas, 100%) e deixa claro que o usuário sempre pode trocar. |
| **Diagramas de sequência** | 4 | Fluxos com mais de uma parte trabalhando: compilar a nota em segundo plano, compor um documento a partir de vários cards, link automático pela referência e arrastar um card para o calendário. Outros entram aqui quando forem precisos. |
| **Funcionalidades das telas** | 5 | Cada interação das telas do Figma (página Telas) e o que ela faz nos dados. É o que garante que nenhuma tela tem um comportamento sem especificação. |
| **Sincronização com o Google Calendar** | 6 | Regras de ida e volta das datas, conflitos e as notas fantasmas que os eventos geram. |

**Fora do escopo** (decidido em 07/11/2026): diagrama de classes de projeto (o código), ER físico e diagramas de componentes, implantação e atividades.

---

## 1. Casos de uso


```mermaid
flowchart LR
    U(["👤 Usuário"])
    TEX(["⚙️ Compilador LaTeX"])
    FS(["📁 Sistema de arquivos"])
    WEB(["🌐 Busca de livros<br/>(ISBN / DOI)"])
    GCAL(["📅 Google Calendar"])

    subgraph Trilhas
        UC41([Escolher o acervo na primeira abertura])
        UC64([Retomar pela tela inicial])
        UC1([Criar trilha])
        UC2([Navegar pelo explorador])
        UC42([Recolher o explorador])
        UC3([Abrir trilha no espaço infinito])
        UC43([Rodar comandos e abrir qualquer coisa pelo runner])
        UC44([Rodar uma ação pela paleta de comandos])
        UC66([Mostrar ou ocultar módulos da barra])
    end

    subgraph Visualizações
        UC4([Criar card])
        UC6([Criar conexão de dependência])
        UC7([Criar link])
        UC53([Soltar um elemento num card: link manual])
        UC8([Abrir um módulo: grafo, kanban, lista...])
        UC34([Escolher disposição do grafo])
        UC9([Dar zoom semântico])
        UC10([Escolher fundo])
        UC11([Filtrar])
        UC63([Ordenar os cards do kanban])
        UC39([Montar filtro com regras])
        UC40([Salvar visualização com os filtros])
        UC35([Arrastar card entre colunas do kanban])
        UC36([Arrastar card ou data para um dia do calendário])
        UC46([Agrupar o kanban por uma seleção])
        UC47([Escolher as colunas da lista])
        UC48([Ver o calendário em mês ou semana])
        UC49([Buscar no grafo])
        UC50([Ver a prévia do PDF do card])
        UC51([Expandir card])
    end

    subgraph Cards
        UC12([Editar card no editor do card])
        UC13([Escolher tipo e estado])
        UC14([Gerenciar propriedades])
        UC15([Marcar tarefa])
        UC16([Abrir grafo interno])
        UC17([Transformar nota fantasma em card])
        UC54([Recusar nota fantasma])
        UC52([Adicionar arquivo: mover ou só o caminho])
    end

    subgraph Notas
        UC19([Ler nota como PDF])
        UC58([Ler arquivo .epub])
        UC57([Clique duplo no PDF: abrir o .tex no mesmo ponto])
        UC20([Editar nota .md ou .tex])
        UC56([Escrever uma referência na nota: link automático])
        UC21([Compilar nota])
        UC22([Compor documento a partir de vários cards])
        UC37([Selecionar os cards: caminho ou seleção livre])
        UC38([Ordenar as partes])
    end

    subgraph Bibliografia
        UC23([Buscar e adicionar livro])
        UC24([Escolher livros do card])
    end

    subgraph Estante e leitura
        UC67([Ver a Estante: grade ou carrossel])
        UC68([Ler livro ou artigo no leitor])
        UC69([Marcar trecho do livro])
        UC70([Ler slides com as miniaturas])
        UC71([Salvar e sincronizar versões das trilhas])
    end

    subgraph Calendário externo
        UC59([Conectar a conta do Google])
        UC60([Exportar as datas para o Google Calendar])
        UC61([Importar eventos do Google Calendar])
        UC62([Transformar evento importado em card])
    end

    subgraph Configurações
        UC18([Criar e editar tipos de card])
        UC25([Criar e editar estados])
        UC26([Escolher a pasta do acervo])
        UC27([Definir formato padrão da nota])
        UC28([Definir autor padrão das notas])
        UC29([Escolher o compilador LaTeX])
        UC31([Escolher visualização padrão])
        UC32([Escolher tema])
        UC33([Editar atalhos de teclado])
        UC65([Ajustar a física e o zoom do grafo])
        UC55([Religar propriedades órfãs])
    end

    U --- UC64 & UC41 & UC1 & UC2 & UC42 & UC3 & UC43 & UC44 & UC66
    U --- UC4 & UC6 & UC7 & UC8 & UC34 & UC9 & UC10 & UC11 & UC39 & UC40 & UC35 & UC36
    U --- UC63 & UC46 & UC47 & UC48 & UC49 & UC50 & UC51
    UC35 -. muda o valor da propriedade .-> UC13
    UC36 -. atribui uma data .-> UC14
    UC11 -. inclui .-> UC39
    UC7 -. inclui .-> UC53
    UC7 -. inclui .-> UC56
    UC49 -. leva a .-> UC53
    UC41 -. é o mesmo que .-> UC26
    U --- UC12 & UC13 & UC14 & UC15 & UC16 & UC17 & UC54 & UC52
    U --- UC19 & UC20 & UC22 & UC56 & UC57 & UC58
    UC57 -. leva a .-> UC20
    U --- UC23 & UC24
    U --- UC67 & UC68 & UC69 & UC70 & UC71
    UC67 --- FS
    U --- UC18 & UC25 & UC26 & UC27 & UC28 & UC29 & UC31 & UC32 & UC33 & UC55 & UC65
    UC41 --- FS
    UC52 --- FS

    UC20 -. inclui .-> UC21
    UC22 -. inclui .-> UC21
    UC22 -. inclui .-> UC37
    UC22 -. inclui .-> UC38
    UC21 --- TEX
    UC20 --- FS
    UC23 --- WEB
    U --- UC59 & UC60 & UC61 & UC62
    UC60 --- GCAL
    UC61 --- GCAL
    UC61 -. gera notas fantasmas .-> UC62
    UC62 -. como .-> UC17
    UC29 --- TEX
```

### O que cabe nas configurações

| Configuração | O que o usuário faz | Origem |
|---|---|---|
| **Estados** | Cria estados com nome e cor (RGB ou hexadecimal). Os quatro de base têm cada um a sua categoria; os criados contam como em andamento (07/12/2026). Servem de colunas no kanban. | README, decidido em 07/11 |
| **Pasta do acervo** | Escolhe onde ficam as trilhas, notas e arquivos no disco. Na primeira abertura o app pede a pasta (criar uma nova ou abrir uma existente). | Telas v2 |
| **Propriedades órfãs** | Lista as propriedades de notas renomeadas ou movidas com o app fechado, para religar a uma nota. Nunca são apagadas sozinhas. | Telas v2, seção 2.5 |
| **Formato padrão da nota** | `.md` ou `.tex` para os cards novos, escolhido em cada trilha (Configurações › Trilha) e gravado no `track.yaml` dela. | Decidido em 18/12/2026 |
| **Autor padrão** | O nome que vai no `\author` das notas LaTeX. | `latex.md` |
| **Compilador LaTeX** | Usa o Tectonic embutido ou o TeX instalado na máquina. | Conversa de 07/11 |
| **Módulos** | Quais módulos aparecem na barra da esquerda (D-84). É o mesmo que o clique direito na barra. | Figma, Barra de módulos |
| **Visualização padrão** | Com que módulo uma trilha nova abre (grafo, kanban, lista, calendário), e no grafo a disposição, o fundo, mostrar links, mostrar conexões e os concluídos (normais, apagados ou ocultos). Cada trilha pode mudar. | Telas v2 |
| **Ajustes do grafo** | Mexe nas folgas e na física da disposição por forças, vendo o grafo se rearrumar. **Restaurar padrões** volta aos valores do laboratório. | Laboratório do grafo, 08/11 |
| **Tema** | Escuro por enquanto. Outros temas ficam para o futuro. | Proposta |
| **Atalhos** | Ctrl Espaço (runner), Ctrl F (busca na trilha), Ctrl P (paleta de comandos) e os do editor. Clicar numa tecla grava a combinação nova; conflitos aparecem marcados. No grafo, a roda sozinha aproxima; com Shift move na horizontal e com Ctrl na vertical. As três teclas são trocáveis (Nenhuma, que é a roda sozinha, Shift, Ctrl ou Alt), em Configurações › Grafo desde 23/12/2026, em Mover na horizontal com a roda, Mover na vertical com a roda e Zoom com a roda (16/12/2026). Cada tecla faz uma coisa só: escolher a de outra ação troca as duas. | Telas v2, inspirada no Obsidian |

---

## 2. Modelo de domínio

Conceitos e relações, sem detalhes de tela nem de armazenamento. Está dividido em três diagramas: o núcleo (trilha, card, nota e propriedades), os elementos da trilha (cards, arquivos, repositórios e livros) e as visualizações.

**Princípio:** o modelo guarda só os dados e as relações. Nada nele sabe como vai ser desenhado. Posição, coluna, linha e cor na tela são da visualização, calculadas a partir dos dados. Assim o mesmo conjunto de cards aparece como grafo, kanban, lista ou calendário.

### 2.1 Núcleo

```mermaid
classDiagram
    direction LR

    class Trilha {
        nome
        cor (do seu calendário)
    }
    class Visualizacao {
        <<interface>>
    }
    class Elemento {
        <<abstract>>
        peso (calculado)
    }
    class Card {
        titulo
        posicaoFixa (opcional, só enquanto não tem conexão)
    }
    class TipoDeCard {
        nome
        icone
        propriedadesIniciais
    }
    class Opcao {
        nome
        cor
    }
    class OpcaoDeEstado {
        categoria: bloqueado | disponível | em andamento | concluído
    }
    class Nota {
        <<abstract>>
        caminhoDoArquivo
        titulo
    }
    class NotaMarkdown {
        htmlRenderizado
        pdfGerado (opcional)
    }
    class NotaLatex {
        pdfCompilado
    }
    class Conexao
    class Propriedade {
        <<interface>>
        nome
    }
    class Tipo
    class Selecao {
        opcoes
    }
    class Estado
    class Tarefas
    class Tarefa {
        texto
        feita
    }
    class Progresso
    class Texto
    class Bibliografia {
        obras: chave na Biblioteca, título, autor, principal
    }
    class Videos {
        url
        titulo
        canal
        publicado
        miniatura
    }
    class Data {
        uid
        nome (o usuário decide: prova, entrega...)
        descricao (opcional)
        inicio
        fim (opcional)
        diaInteiro: sim | não
        fusoHorario
        recorrencia (opcional)
        status
        ultimaModificacao
        sequencia
        eventoNoGoogle (opcional)
    }
    class EventoImportado {
        idNoGoogle
        titulo
        dia
        hora (opcional)
        calendarioDeOrigem
    }
    class Relacionados
    class Biblioteca
    class Livro {
        titulo
        autores
        isbn_ou_doi
    }
    class ReferenciaBibliografica {
        principal: sim | não
    }
    class NotaFantasma {
        tituloDaDivisao
    }
    class DocumentoComposto {
        <<não é guardado>>
        titulo
        opcoes
        pdfGerado
    }
    class Parte {
        ordem
    }

    Trilha "1" *-- "*" Elemento : contém
    Trilha "1" *-- "1..*" Visualizacao : ver 2.3
    Trilha "1" *-- "*" Conexao : só dentro da trilha
    Trilha "*" ..> "1" Biblioteca : todas usam a mesma, em .kvasir/library/
    Elemento <|-- Card
    Card "1" *-- "0..1" Trilha : grafo interno
    Card "1" *-- "1" Nota
    Card "1" *-- "*" Propriedade
    Nota <|-- NotaMarkdown
    Nota <|-- NotaLatex
    Nota "1" ..> "*" NotaFantasma : uma por divisão
    EventoImportado ..|> NotaFantasma : fantasma vinda do calendário
    Data "0..1" --> "0..1" EventoImportado : mesmo evento
    DocumentoComposto "1" *-- "1..*" Parte : em ordem
    Parte "*" --> "1" Card : a nota do card
    Propriedade <|.. Tipo
    Propriedade <|.. Selecao
    Selecao <|-- Estado
    Selecao "*" --> "*" Opcao : valores possíveis
    Opcao <|-- OpcaoDeEstado
    Propriedade <|.. Tarefas
    Tarefas "1" *-- "*" Tarefa
    Propriedade <|.. Progresso
    Propriedade <|.. Texto
    Propriedade <|.. Bibliografia
    Propriedade <|.. Videos
    Propriedade <|.. Data
    Propriedade <|.. Relacionados
    Tipo "*" --> "1" TipoDeCard
    Estado "*" --> "1" OpcaoDeEstado
    Conexao "*" --> "2" Card : origem e destino
    Biblioteca "1" *-- "*" Livro
    Bibliografia "1" *-- "*" ReferenciaBibliografica
    ReferenciaBibliografica "*" --> "1" Livro
```

### 2.2 Elementos da trilha: arquivos, imagens, PDFs, repositórios e livros

Tudo o que pertence a uma trilha é um **Elemento**. Só cards têm conexões (dependência). Qualquer elemento pode ter links.

```mermaid
classDiagram
    direction TB

    class Trilha
    class Elemento {
        <<abstract>>
        peso (calculado)
    }
    class Card
    class Arquivo {
        <<abstract>>
        caminho
        guardado: na pasta | só o caminho
        tamanho
        adicionadoEm
    }
    class ArquivoPDF {
        paginas
        previa 9:16
    }
    class ArquivoEpub {
        capa
        sumario
        posicaoDeLeitura
    }
    class Imagem {
        largura
        altura
        miniatura
    }
    class OutroArquivo {
        extensao
    }
    class Repositorio {
        url
        caminhoLocal
    }
    class LivroNoGrafo
    class Livro {
        titulo
        autores
        isbn_ou_doi
        arquivo (opcional): PDF ou EPUB
    }
    class Link {
        origem: referência na nota | manual
        motivo (opcional)
    }
    class Conexao
    class Relacionados {
        <<propriedade>>
    }
    class ExibicaoDeArquivo {
        <<interface>>
        recolhido()
        expandido()
    }

    Trilha "1" *-- "*" Elemento
    Elemento <|-- Card
    Elemento <|-- Arquivo
    Elemento <|-- Repositorio
    Elemento <|-- LivroNoGrafo
    Arquivo <|-- ArquivoPDF
    Arquivo <|-- ArquivoEpub
    Arquivo <|-- Imagem
    Arquivo <|-- OutroArquivo
    LivroNoGrafo "*" --> "1" Livro : livro avulso da biblioteca
    Livro "0..1" --> "0..1" Arquivo : o PDF ou o EPUB do livro
    Link "*" --> "2" Elemento : quaisquer dois, até de trilhas diferentes
    Conexao "*" --> "2" Card : só cards
    Card "1" *-- "1" Relacionados
    Relacionados "1" --> "*" Elemento : nota, livro, repositório...
    Arquivo ..> ExibicaoDeArquivo : uma exibição por tipo
```

**O que os diagramas não mostram sozinhos:**

- **Nada é regra, tudo é informação.** Estado, conexão e progresso servem para visualizar e organizar. Nenhum deles impede o usuário de abrir, editar ou mudar um card.

- Uma conexão só liga **cards** da **mesma trilha**, e **não pode formar ciclo**: o app recusa a conexão que fecharia um ciclo (D-52).
- Um **link** liga quaisquer dois elementos: card com card, card com PDF, card com repositório, livro com card. Um link **pode ligar trilhas diferentes** (ao contrário da conexão), por isso ele não pertence a uma trilha só.
- **Um link nasce de dois jeitos.** **Automático:** a nota tem uma referência (o comando próprio `\nota{slug}{texto}` no `.tex`, trocado por `\href` quando o arquivo é usado fora do app; `[[…]]` no `.md`). Se o nome existe em mais de uma trilha, o app pergunta qual é ao criar e grava o caminho. Esse link é lido do texto, como a nota fantasma, e não é guardado: apagar a referência apaga o link. **Manual:** o usuário solta um elemento num card (ou usa "Vincular" no editor). Esse fica no arquivo do card em `.kvasir/` e não aparece no texto da nota.
- **Arquivos, imagens, PDFs, repositórios e livros avulsos** ficam no espaço da trilha (ou no grafo interno de um card) como elementos de peso baixo: só aparecem no zoom próximo, ligados por links.
- **Relacionados** é a propriedade do card que lista elementos ligados a ele sem fazer parte dele. É a versão em lista do que os links mostram no grafo.
- **Relacionados automáticos** (decidido em 06/12/2026): todo card, de qualquer tipo e forma, ganha os seus Relacionados sem ninguém pedir. Os vínculos manuais vêm primeiro e continuam valendo; depois vêm no máximo **3** cards encontrados sozinhos, do mais forte para o mais fraco, cada um com o motivo embaixo ("link entre as notas · 2 obras em comum"). Clicar num relacionado leva até o card, mesmo em outra trilha.
  - **A pontuação** é barata e explicável, sem rede. Somam: link entre as notas (`\nota` ou vínculo manual), nos dois sentidos, 5; cada obra da Bibliografia em comum, 3; cada `\cite` em comum, 2; o mesmo vídeo, 3; o mesmo canal, 1; e as palavras do título (que conta em dobro) e do texto da nota em comum, por TF-IDF simples, até 4. Abaixo de 1 ponto, é coincidência e não entra.
  - **Reforços:** um pré-requisito em comum (até 2), cada seleção em comum (0,75) e o mesmo tipo (0,5) só somam a um par que outro sinal já uniu. Sozinhos, eles ligariam cada card a todos os outros do mesmo semestre.
  - **Ficam de fora:** o próprio card; os pré-requisitos e dependentes diretos, que já são setas no grafo; os vínculos manuais, que já estão no começo da lista; e valores que quase todos os cards têm, como uma palavra ou obra presente em mais de um quinto deles.
  - **Recálculo:** em segundo plano, um instante depois de um card mudar ou de uma nota ser salva. Só relê as notas que mudaram no disco e só redesenha o grafo quando o resultado muda. O grafo nunca espera a conta.
- Cada tipo de arquivo tem **a sua exibição** (Strategy): o PDF é um card comprido com prévia 9:16, a imagem mostra a miniatura, os outros mostram ícone e nome. Um tipo novo é só uma exibição nova.
- **EPUB** é lido no próprio app. No grafo aparece como o PDF, num card comprido 9:16, mas com a **capa** no lugar da primeira página; expandido mostra autor, capítulos, tamanho e o quanto já foi lido. Ao contrário do PDF, o texto do EPUB **reflui**: não tem página fixa, então o leitor navega por capítulo (sumário) e guarda a **posição de leitura** do usuário, que volta ao abrir de novo. Um livro da biblioteca pode ter um EPUB no lugar do PDF.
- A **Biblioteca** é uma pasta só, **`.kvasir/library/`, ignorada pelo git** (D-85, D-96): todos os livros, arquivos, PDFs, EPUBs e slides do acervo moram nela, nunca espalhados dentro das trilhas, e as trilhas e os cards só guardam um link para o arquivo. Assim, quem clona uma trilha vê o link sem o arquivo (como um elemento não encontrado), e nenhum livro vai parar num repositório. Ver 2.6.
- O **livro** existe uma vez só, na Biblioteca. No grafo aparece como livro avulso (LivroNoGrafo), e nos cards como referência bibliográfica.
- **Tipo e estado são propriedades**, como tarefas ou bibliografia. O valor da propriedade Tipo aponta para um TipoDeCard (nome e ícone), e o da propriedade Estado aponta para uma das opções de estado (nome e cor).
- O tipo é só um preset: as propriedades são **copiadas** na criação. Por isso TipoDeCard só guarda a lista inicial, e o card fica com as suas.
- **Estado é uma seleção**: uma propriedade cujo valor é uma das opções de uma lista, cada opção com nome e cor. Cada estado pertence a uma das quatro **categorias** (bloqueado, disponível, em andamento, concluído), mas o usuário não escolhe: os quatro estados de base têm a sua, e os que ele cria contam como em andamento (07/12/2026). As indicações automáticas olham a categoria, não o nome, por isso continuam valendo com estados renomeados.
- O usuário pode criar **outras seleções** além do estado (prioridade, semestre, área...). Qualquer seleção pode virar as colunas de um kanban.
- O usuário **quase não move cards no grafo**: a posição é calculada pelo algoritmo de disposição. As exceções são o card solto (abaixo) e, na disposição por dependência, a **coluna** do card, que o usuário escolhe arrastando-o na horizontal (colunas de encaixe, D-83, em `grafo-e-conexoes.md`); a altura continua calculada. No kanban, arrastar um card de coluna muda o valor da propriedade, e não uma posição.
- **Card solto fica onde foi criado** (decidido em 07/11/2026). Criar um card num ponto do espaço é a única vez em que o usuário escolhe uma posição: o card fica **fixo** ali enquanto não tiver nenhuma conexão (dependência). Enquanto está fixo, ele **repele** os cards em volta, que se afastam numa animação que parece magnética, para não ficar nada por baixo dele. Quando ganha a primeira conexão com outro card, perde a posição fixa e passa a ser arrumado pela disposição junto com os outros. Link não solta o card; só conexão. A posição fixa fica no arquivo do card, em `.properties/cards/<id>` da trilha, e é apagada quando a conexão chega. Se depois o card perder todas as conexões, ele continua onde a disposição o deixou e não volta a ficar fixo (proposta). Na disposição por dependência o card solto também pode ser **arrastado para uma coluna** (D-83): ao soltar, ele perde a posição fixa, guarda a coluna e passa a ser arrumado nela; desfazer devolve o card ao ponto onde estava. Arquivos colocados no espaço não têm coluna.
- **Pasta = grafo interno.** Uma nota pode ter, ao lado, uma pasta com o mesmo nome. Essa pasta é o grafo interno do card: guarda as notas internas e os arquivos ligados a elas. Card sem pasta não tem grafo interno; o menu do card oferece **Criar grafo interno**. Ver a seção 2.4.
- **Pasta comum só aproxima** (decidido em 08/11/2026, substitui o agrupamento de 07/11). Uma pasta da trilha que não tem nota de mesmo nome (Fundamentos, Matemática) não é card nem grafo interno e **não aparece no grafo**: não há contorno, área nem botão de agrupar. O único efeito dela é a **atração da pasta** na disposição por forças, que puxa os cards da mesma pasta para perto uns dos outros. Nas disposições por dependência e radial, ela não muda a ordem nem a posição dos cards. Ela continua visível no explorador.
- **Peso vem das propriedades.** Quanto mais propriedades um card tem, mais forte ele é no grafo. Uma **nota pontual** não é um tipo à parte: é um card sem propriedade especial, só texto ou uma anotação. Por ter peso baixo, some nas visões afastadas (macro) e só aparece no zoom próximo, perto do card ligado a ela que está em foco. Se ela está ligada a vários cards, aparece junto de cada um quando o zoom foca nele. A posição dela não é fixa no grafo: é relativa ao card em foco.
- **Documento composto (decidido em 07/11/2026):** é **só um PDF**, gerado juntando o LaTeX dos cards selecionados (um caminho de conexões ou uma seleção livre), na ordem escolhida: um resumo para a prova, um relatório, o TCC. **Não é um card**, não aparece no grafo e não tem propriedades. O `.tex` que junta as partes (um `\input` por nota) é temporário: o app compila, mostra o PDF e o usuário salva onde quiser. Para gerar de novo com as notas atualizadas, compõe outra vez.
- **Notas `.md` no documento composto:** no futuro haverá um **tradutor de LaTeX para Markdown e de volta** (D-26), e aí cada nota `.md` da seleção é traduzida para LaTeX antes do `\input`, num arquivo temporário; a nota original não muda. Até o tradutor existir, a composição junta só as notas `.tex`, e os cards `.md` do caminho aparecem marcados como "fica de fora" no painel (proposta).
- O progresso é derivado: tarefas concluídas + cards concluídos do grafo interno.
- A nota fantasma não é guardada: é calculada a partir das `\section`, `\chapter` ou títulos `#` da nota.

### 2.3 Visualizações

Uma trilha tem uma ou mais visualizações salvas. Cada uma lê os mesmos elementos, filtra e desenha do seu jeito. Uma visualização nova é só mais uma implementação, sem mexer no modelo.

```mermaid
classDiagram
    direction TB

    class Trilha
    class Elemento
    class Visualizacao {
        <<interface>>
        nome
        filtro
        desenhar(elementos)
    }
    class Grafo {
        disposicao
        fundo
        mostrarLinks
        mostrarConexoes
        concluidos: normais | apagados | ocultos
    }
    class Kanban {
        agruparPor: Selecao ou Tipo
        ordenacao: propriedade e direção
        cartao: propriedades visíveis
    }
    class Lista {
        colunas: propriedades, em ordem
    }
    class Calendario {
        <<em estudo>>
        mes | semana
        trilhasVisiveis
    }
    class Disposicao {
        <<interface>>
        calcularPosicoes()
    }
    class PorDependencia
    class PorForcas
    class Radial
    class Fundo {
        <<interface>>
    }
    class Selecao {
        <<propriedade>>
    }
    class Filtro {
        ver 2.3.1
    }

    Trilha "1" *-- "1..*" Visualizacao
    Visualizacao ..> "*" Elemento : lê, não altera a estrutura
    Visualizacao "1" *-- "0..1" Filtro : vive dentro dela
    Visualizacao <|.. Grafo
    Visualizacao <|.. Kanban
    Visualizacao <|.. Lista
    Visualizacao <|.. Calendario
    Grafo "1" --> "1" Disposicao
    Grafo "1" --> "1" Fundo
    Disposicao <|.. PorDependencia
    Disposicao <|.. PorForcas
    Disposicao <|.. Radial
    Kanban "*" --> "1" Selecao : uma coluna por opção
    Calendario ..> "*" Data : cada data num dia
    class Data {
        <<propriedade>>
    }
```

- **Grafo:** a visualização de hoje. Posições calculadas pela disposição, zoom semântico, conexões e links. O filtro não tira cards do grafo: os que ele deixa de fora ficam no lugar, apagados, com as setas também apagadas, para a disposição não mudar.
- **Kanban:** escolhe uma seleção (o estado, ou outra que o usuário criou) e mostra uma coluna por opção, na ordem e na cor das opções. Arrastar um card para outra coluna troca o valor da propriedade.
- **Lista:** uma linha por card, com as propriedades escolhidas como colunas.
- **Calendário (em estudo):** mostra os cards no dia da sua propriedade de data, em mês ou semana. Arrastar um card para um dia atribui essa data à nota, inclusive uma data futura, para marcar um compromisso ou a entrega do documento que a nota é. Como no kanban, arrastar muda o valor de uma propriedade.
- **Data é uma propriedade como as outras:** o card pode não ter nenhuma, ter uma ou ter várias, e o usuário dá o nome e o sentido de cada uma (prova, entrega, revisão). No calendário, um card com várias datas aparece em cada um desses dias, com o nome da data. Arrastar um card sem data cria uma; arrastar uma das datas de um card move só ela (proposta).
- **Data é o único jeito de pôr um card no calendário** (decidido em 07/11/2026; os lembretes soltos da D-91 são a exceção, porque não são cards). Uma "tarefa com data" é só um card que tem a propriedade Data: não existe prazo dentro de uma tarefa do checklist. Uma entrega ou uma lista de exercícios com dia vira um card (ou uma nota pontual) com uma Data.
- **Cada visualização é de uma trilha só.** Um kanban não junta cards de trilhas diferentes. **A exceção é o calendário** (decidido em 07/11/2026): cada trilha é um calendário, com a sua cor, como os "Meus calendários" do Google. O calendário de qualquer trilha mostra as datas de **todas** as trilhas, cada uma na cor da sua trilha, e uma lista com uma caixa por trilha liga ou desliga cada uma (`Calendario.trilhasVisiveis`).
- **Ordenação é só do kanban** (decidido em 07/11/2026): o botão Ordenar decide a ordem dos cards dentro de cada coluna, e não aparece nas outras visualizações. Nenhuma ordem é guardada à mão: soltar um card no meio de uma coluna troca só o valor, e ele vai para o lugar que a ordenação manda. A lista tem a sua própria forma de ordenar, clicando no cabeçalho de uma coluna. No grafo a posição vem da disposição, e no calendário cada dia segue a hora (os de dia inteiro primeiro).
- **Cada filtro vive dentro da visualização em que foi criado** (decidido em 07/11/2026): "só disponíveis", "só do tipo Disciplina", "esconder concluídos". Ele é salvo como parte da visualização, não é um objeto à parte, não tem nome e não é reaproveitado em outras visualizações ou trilhas. Cada módulo da trilha (grafo, kanban, lista e calendário) tem as suas visualizações salvas, escolhidas na paleta (Ctrl P), desde 07/12/2026 sem botão na barra (D-112); o botão do filtro mostra quantas regras tem. Como os módulos não abrem abas (D-84), trocar de visualização é Abrir visualização na paleta. **Salvar visualização** cria uma nova com uma cópia das regras e das escolhas do módulo, que daí em diante mudam separadas; Excluir visualização tira uma (a última não sai). As escolhas que vão com a visualização são: no grafo, a disposição, o fundo e o que aparece; no kanban, o agrupamento e a ordem; na lista, as colunas e a ordem; no calendário, mês ou semana. Ver 2.3.1.
- **O filtro do calendário vale para as datas de todas as trilhas** (03/12/2026): é o da visualização da trilha aberta. Estados, tipos e seleções de outra trilha são os mesmos quando têm o mesmo nome, então "Estado não é Concluído" esconde o que está concluído em todas.
- O **grafo interno** de um card é uma trilha, então também pode ser visto como kanban ou lista.

#### 2.3.1 Filtros com regras

Um filtro é uma **expressão lógica** montada pelo usuário: regras sobre propriedades, combinadas com **E** e **OU**, em grupos que podem ter outros grupos dentro. A tela de Filtros mostra o caso mais simples, uma lista de regras ligadas por E:

> Estado **não é** Concluído **E** Tipo **é** Disciplina **E** Semestre **é um de** 2026/2, 2027/1

```mermaid
classDiagram
    direction TB

    class Filtro {
        raiz: Grupo
    }
    class Condicao {
        <<interface>>
        aceita(card) bool
    }
    class Grupo {
        juncao: E | OU
        negado: sim | não
    }
    class Regra {
        propriedade
        operador
        valor
    }
    class Operador {
        <<interface>>
    }
    class OperadoresDeSelecao {
        é, não é, é um de, não é nenhum de
    }
    class OperadoresDeTexto {
        contém, não contém, começa com
    }
    class OperadoresDeNumero {
        igual, maior, menor, entre
    }
    class OperadoresDeData {
        antes, depois, entre, nos próximos N dias
    }
    class OperadoresGerais {
        está vazia, não está vazia
    }
    class Propriedade {
        <<interface>>
    }

    Filtro "1" *-- "1" Grupo : raiz
    Condicao <|.. Grupo
    Condicao <|.. Regra
    Grupo "1" *-- "1..*" Condicao : regras e subgrupos
    Regra "*" --> "1" Propriedade : olha uma propriedade
    Regra "*" --> "1" Operador
    Operador <|.. OperadoresDeSelecao
    Operador <|.. OperadoresDeTexto
    Operador <|.. OperadoresDeNumero
    Operador <|.. OperadoresDeData
    Operador <|.. OperadoresGerais
```

- **Cada regra olha uma propriedade** (estado, tipo, uma seleção do usuário, uma data, o progresso, as tarefas...). Os operadores que aparecem dependem do tipo da propriedade: seleção tem "é um de", data tem "nos próximos N dias", número tem "maior que".
- **Grupos dão a lógica:** um grupo junta regras com E ou com OU, e pode ser negado. Um grupo dentro de outro permite, por exemplo: Tipo é Disciplina **E** (Estado é Em andamento **OU** tem data nos próximos 7 dias).
- **Um card que não tem a propriedade** da regra conta como "está vazia". Assim, uma regra sobre Semestre esconde os cards sem semestre, a não ser que o usuário peça "está vazia".
- **Campos que o filtro oferece** (03/12/2026): Título e Texto (texto), Estado, Tipo e cada seleção da trilha (seleção), Data (qualquer data do card), Progresso em %, Tarefas abertas, e as quantidades de Bibliografia e de Vídeos (número). Na tela, cada regra é campo, operador e valor, com × para tirar; um grupo tem o seu E/OU e o **Não**, e **Limpar** tira todas as regras. Uma regra ainda sem valor não filtra nada enquanto é escrita. Texto é comparado sem acentos nem maiúsculas.
- **Propriedade nova, operadores prontos:** cada tipo de propriedade traz os seus operadores. Uma propriedade nova entra nos filtros sem mexer no resto (o mesmo padrão modular das propriedades).
- **Filtro só esconde, nunca muda nada.** Coerente com "nada é regra, tudo é informação": a "regra" do filtro decide só o que aparece na tela.
- **No grafo, o que o filtro tira fica apagado no lugar** (decidido em 07/11/2026): o card continua no grafo, esmaecido, e a disposição não pula a cada regra nova. No kanban, na lista e no calendário, some.
- **Onde fica salvo:** junto com a sua visualização, no arquivo da trilha, em `<pasta da trilha>/.properties/track.yaml` (seção 2.5).
- **Visualizações salvas ficam só na paleta** (D-112, 07/12/2026): a barra do módulo mostra só o botão do filtro, sem o menu de visualizações. Em Ctrl P ficam **Salvar visualização** (o nome é digitado na barra, antes do filtro, e a nova guarda o filtro e as escolhas da mostrada), **Abrir visualização › nome** e **Excluir visualização › nome**, estes dois só quando há mais de uma. As visualizações já salvas continuam abrindo dali. O painel do filtro também não tem mais o botão Salvar como visualização.

#### 2.3.2 Datas no padrão dos calendários (decidido em 07/11/2026)

A parte de calendário segue o **iCalendar** (RFC 5545), o padrão que o Google Calendar, o Outlook e o calendário da Apple usam. A sincronização não entra de cara (seção 6), mas cada Data já nasce com os campos de um evento, para virar um `VEVENT` sem perder nada.

| No app | No iCalendar | No Google Calendar | Observação |
|---|---|---|---|
| **Data** | `VEVENT` | evento | |
| `uid` | `UID` | `iCalUID` | Fixo, gerado na criação. É o que reconhece o mesmo evento nos dois lados. |
| `nome` · título do card | `SUMMARY` | `summary` | Exportado como "nome · card". |
| `descricao` | `DESCRIPTION` | `description` | Pode levar o caminho do card. |
| `inicio` | `DTSTART` | `start` | |
| `fim` | `DTEND` | `end` | No evento, sem fim vale a duração padrão (dia inteiro: um dia; com hora: uma hora). |
| `diaInteiro` | `DTSTART;VALUE=DATE` | `start.date` em vez de `start.dateTime` | Data sem hora é dia inteiro. |
| `fusoHorario` | `TZID` | `timeZone` | O fuso da máquina na criação (por exemplo `America/Sao_Paulo`). Dia inteiro não tem fuso. |
| `recorrencia` | `RRULE` | `recurrence` | Por exemplo, aula toda terça. No calendário do app, aparece em cada dia que a regra gera. |
| `status` | `STATUS` (`CONFIRMED`, `TENTATIVE`, `CANCELLED`) | `status` | O estado do card não vira status do evento: um card concluído só aparece com ✓ no calendário do app. |
| `ultimaModificacao` | `LAST-MODIFIED` | `updated` | Decide quem ganha num conflito. |
| `sequencia` | `SEQUENCE` | `sequence` | Sobe a cada mudança de dia ou hora. |

- **Uma Data pode ter início e fim**, para provas de duas horas ou uma semana de entrega. No calendário em semana, ocupa o horário inteiro; no mês, aparece em cada dia do intervalo.
- **Arrastar no calendário** (5.7) muda `inicio` e `fim` juntos, mantendo a duração, e sobe a `sequencia`.
- **Recorrência:** arrastar uma ocorrência pergunta se muda só aquela ou todas (proposta, como nos apps de calendário). Uma exceção vira `EXDATE` mais uma ocorrência própria (`RECURRENCE-ID`).
- **Exportar e importar `.ics`** fica possível sem nenhuma conta: o arquivo do card já tem tudo o que um `.ics` pede.

#### 2.3.3 Flashcards e baralhos (decidido em 19/11/2026, refeito em 10/12/2026, D-115)

A repetição espaçada é como no Anki e é feita inteiramente no app (D-92): não há exportação para o Anki. **O baralho é um objeto próprio** (D-115), e não uma propriedade do card: os flashcards pertencem a um baralho, e o baralho é de uma trilha. Ele **pode se ligar a cards** da trilha, os assuntos sobre os quais pergunta, mas não precisa: a maioria dos baralhos não terá card nenhum. Um card pode estar ligado a vários baralhos. A trilha não é um baralho: ela contém cards e baralhos.

```mermaid
classDiagram
    class Trilha
    class Card
    class Baralho {
        nome
        cor
    }
    class Flashcard {
        tipo: basico | lacuna | resposta | alternativas | oclusao
        frente, verso (texto e imagens)
        inversor (só no Básico)
        alternativas (só em Alternativas)
        imagem, regiões e estilo de cada região (só na Oclusão)
    }
    class ItemDeRevisao {
        chave (sentido, número da lacuna ou região)
        fase: novo | aprendendo | revisao | reaprendendo
        vencimento
        intervalo
        estabilidade, dificuldade (FSRS)
        facilidade (SM-2)
        passoDeAprendizado
        revisoes
        lapsos
        sepultadoAte (opcional)
    }
    class Agendador {
        <<interface>>
        proximo(item, resposta, agora)
        previsao(item, agora)
    }
    class SM2
    class FSRS
    Trilha "1" *-- "*" Baralho
    Baralho "*" --> "*" Card : ligado a (opcional)
    Baralho "1" *-- "*" Flashcard
    Flashcard "1" *-- "1..*" ItemDeRevisao : um por pergunta gerada
    Agendador <|.. SM2
    Agendador <|.. FSRS
```

- **Tipos de flashcard** (os nomes são os mesmos em todas as telas):
  - **Básico:** frente e verso. O botão **Inversor**, logo abaixo do Verso, gera também a pergunta no sentido contrário: ligado, a prévia mostra as duas cartas; desligado, uma.
  - **Lacuna:** o texto tem trechos marcados com `{}`; cada trecho vira uma pergunta, com o trecho escondido. Digitar `{` com um trecho selecionado envolve o trecho.
  - **Resposta:** a frente pergunta, o usuário digita a resposta, e o app compara com o verso letra por letra, marcando a diferença em vermelho.
  - **Alternativas:** múltipla escolha; a frente pergunta e as alternativas ficam embaixo, com a certa marcada.
  - **Oclusão:** o campo **Pergunta** fica acima da imagem e o campo **Resposta** abaixo dela. Cada região tapada vira uma pergunta. O estilo é escolhido por região, nos ícones empilhados à direita da imagem: **Contorno** (quadrado tracejado), **Borrar** (ponto em degradê), **Hachurar** (////) e **Quadricular** (grade); o nome aparece ao passar o mouse.
- **Imagens:** a frente e o verso aceitam PNG e JPG, pelo botão de imagem ou colando com **Ctrl V**. A imagem vai para a Biblioteca (D-96) e o flashcard guarda o link.
- **No grafo:** o baralho só aparece num grafo quando o usuário o põe lá: clique direito no espaço vazio › **Adicionar** › **Baralho** › escolher o baralho. O nó fica onde o clique foi. Dele se arrasta um link até um card para ligar os dois; a linha é tracejada e não é dependência nem link manual. Tirar o nó do grafo não apaga o baralho. Um card apagado deixa de aparecer ligado ao baralho, e volta se a exclusão for desfeita; apagar a trilha apaga os baralhos dela.
- **Agendamento por pergunta, histórico por flashcard:** cada pergunta gerada (cada sentido, cada lacuna, cada região) tem o seu agendamento FSRS. Mas a **Agenda** e o **Histórico** da página do baralho mostram o flashcard como uma coisa só, sem seletor de pergunta.
- **Respostas:** **De novo**, **Difícil**, **Bom** e **Fácil** (teclas 1 a 4). Cada botão mostra o próximo intervalo antes do clique.
- **Fases:** **novo** (nunca estudado), **aprendendo** (passos curtos, 1 min e 10 min), **revisão** (intervalos em dias) e **reaprendendo** (depois de um De novo numa revisão). De novo na revisão conta um **lapso**.
- **Sepultar:** esconde a pergunta até o dia seguinte, sem mexer no agendamento.
- **Agendador plugável:** a interface recebe o item e a resposta e devolve o item com a nova fase, intervalo e vencimento. O **FSRS** é o padrão (D-92), com a retenção desejada nas configurações; o **SM-2** fica como opção pela mesma interface.
- **O estado do card não muda pelo estudo:** estudar não conclui os cards ligados ao baralho.
- **No disco:** um arquivo por baralho em `<pasta da trilha>/.properties/decks/<id>.yaml` (2.5), com o nome, a cor, a trilha, os grafos onde o baralho foi posto e a posição em cada um (`placements`), os cards ligados (`cards`) e os flashcards com os itens de revisão. No versionamento (2.7, D-87), os baralhos ficam dentro da pasta da trilha, junto com os cards dela. O `.tex` e o `.md` das notas continuam sem nada de flashcard (D-28).
- **Substitui a D-114:** a propriedade Flashcard no card (um flashcard por card, com o baralho sendo o conjunto dos cards que a têm) e a visualização do baralho em colunas por fase, como um kanban, saem. Não há flashcards antigos para converter.
- **Qualidade de vida na edição:** **Tab** passa de um campo para o próximo, como em todos os formulários do app ([interface.md](interface.md)). Trocar o tipo (Básico, Lacuna, Resposta, Alternativas, Oclusão) leva o texto que estava na Frente e no Verso para os campos correspondentes do novo tipo, sem perder nada.
- **Configurações › Flashcards:** agendador **FSRS** (padrão) ou **SM-2**, **retenção desejada** (70% a 99%, padrão 90%, só no FSRS), **novos por dia** (20) e **revisões por dia** (200). Ficam no `settings.yaml` do acervo e valem para todos os baralhos.

#### 2.3.4 Foco, caixa de entrada, nota diária e lembretes (decidido em 29/11/2026)

Três ideias que estavam no futuro entram no escopo atual (D-88 a D-91). Nenhuma delas é regra: o usuário pode ignorar uma pausa, deixar um card na caixa de entrada para sempre ou nunca abrir o Diário.

**Foco (pomodoro, D-88).** É um módulo da barra (D-84), mas sem página própria: um ícone de **tomate monocromático**, igual aos outros ícones, fica **embaixo na barra**, junto do acervo e das configurações. Clicar abre um **menu suspenso horizontal**, como o Focus Sessions do relógio do Windows: à esquerda um **relógio analógico** cujas marcações de minuto mostram as divisões de foco e pausa; à direita a caixa de minutos, a opção **Pular pausas curtas** e o botão **Iniciar foco**. Durante a sessão o mesmo relógio mostra o ponteiro e o tempo já feito, e um **anel de progresso** em volta do tomate, na barra, mostra o bloco atual: azul durante o foco, verde durante a pausa (sem texto de tempo na barra). O usuário define a duração total (X minutos) e o app divide em blocos do pomodoro clássico.

```mermaid
classDiagram
    class ConfiguracaoDoFoco {
        foco: 25 min
        pausaCurta: 5 min
        pausaLonga: 15 min
        blocosAtePausaLonga: 4
        perguntas: PerguntaDoFoco[]
    }
    class SessaoDeFoco {
        inicio
        fim
        duracaoPlanejada
        blocos: foco | pausaCurta | pausaLonga
        respostas
    }
    class PerguntaDoFoco {
        texto
        tipo: escala1a5 | opcoes | texto
        opcoes
    }
    ConfiguracaoDoFoco "1" *-- "*" PerguntaDoFoco
    SessaoDeFoco "1" --> "*" PerguntaDoFoco : respostas
```

- **Pausas:** 25 min de foco, 5 min de pausa e, a cada 4 blocos, uma pausa longa de 15 min. Os quatro números são editáveis no próprio menu: um botão **›** na borda direita abre a coluna **Avançado**, com a duração do foco, da pausa curta e da pausa longa, de quantos em quantos focos vem a pausa longa, e as chaves Começar pausas sozinho, Começar focos sozinho, Questionário no fim e Som ao trocar, mais o link Editar perguntas. Esses valores ficam salvos para as próximas sessões. **Pular pausas curtas** tira as pausas de 5 min daquela sessão (a pausa longa continua). Sessões de mais de 60 min dão mais de uma volta no relógio (proposta: cada volta é um anel mais para dentro).
- **A sessão não se liga a nenhum card nem trilha.** Guarda só o tempo, os blocos e as respostas.
- **Questionário no fim da sessão:** perguntas padrão (Produtividade 1 a 5; Perdeu o foco? nenhuma, poucas ou muitas vezes; Energia 1 a 5; comentário opcional), e o usuário adiciona, tira ou edita perguntas nas configurações do Foco. Pular o questionário é permitido; a sessão fica sem respostas.
- **Journal (futuro):** as sessões e as respostas guardadas são a base de um journal com métricas ao longo do tempo (minutos por dia, sequência de dias, média de produtividade). Por isso as respostas ficam com o texto e o tipo da pergunta da época, para uma pergunta editada depois não mudar o passado (proposta).
- **Onde fica:** `.kvasir/focus/settings.yaml` e as sessões em `.kvasir/focus/sessions/<ano>-<mês>.yaml` (proposta).

**Como ficou no app (dezembro de 2026):** a última parte da sessão fica com os minutos que sobram (65 min dá 25, 5, 25, 5 e 5). A sessão vai até 240 min, quatro voltas do relógio. Sessões encerradas antes do fim guardam o que foi feito; as de menos de 1 minuto não são guardadas. O tempo com o computador suspenso não conta.

**Caixa de entrada (D-89).** Um lugar para cards soltos, sem trilha, para anotar rápido sem escolher onde. Depois o usuário move cada card para uma trilha (arrastando no explorador ou pelo editor do card).

- **Atalho do sistema:** funciona em qualquer programa do Windows, mesmo com o app minimizado (o app continua rodando na bandeja, ver D-91).
  - O atalho **sempre abre a caixinha flutuante**, com o texto já colado para revisar: o **texto selecionado** no programa aberto ou, sem seleção, o texto da **área de transferência**. Sem nenhum dos dois, a caixinha abre vazia.
  - **Enter** salva o card na caixa de entrada e **Esc** fecha sem salvar.
- **Título e texto:** o título é a primeira linha (cortada), e o texto inteiro vai para o corpo da nota `.tex`, com os caracteres especiais do LaTeX escapados (proposta). A data da captura fica registrada no card.
- **No disco:** uma pasta `Caixa de entrada/` na raiz do acervo, que não é trilha e não tem estados nem tipos; no explorador aparece no topo, acima das trilhas (proposta).

- **Como ficou no app:** o atalho é **Ctrl Alt Espaço**. O texto selecionado é copiado com Ctrl Insert, porque Ctrl C interromperia um programa rodando no terminal, e a área de transferência volta ao que era. Shift Enter quebra linha. A caixa aparece no explorador enquanto tem cards, e o editor de um card dela tem **Mover para trilha**.

**Nota diária (D-90).** Uma trilha especial **Diário**, com um card por dia, ligada ao calendário. A caixa de entrada e o Diário são coisas separadas: capturar não escreve na nota do dia.

- **Criada só quando usada:** a nota de hoje nasce quando o usuário clica em **Hoje** (tela inicial ou calendário) ou começa a escrever nela. Dias sem uso não têm nota.
- Cada nota diária é um card com uma Data de dia inteiro naquele dia, então aparece no calendário como qualquer outra Data. O nome do arquivo é a data (`2026-11-29.tex`) (proposta).

- **Como ficou no app:** a tela inicial tem o botão **Hoje**. No calendário, o botão Hoje volta ao dia atual e, se o dia atual já está na tela, abre a nota dele. O título é a data por extenso.

**Lembretes e notificações (D-91).** Seguem o `VALARM` do iCalendar.

| No app | No iCalendar | No Google Calendar | Observação |
|---|---|---|---|
| **Aviso** de uma Data | `VALARM` dentro do `VEVENT` | `reminders.overrides` | Uma Data pode ter vários avisos. |
| `antecedencia` | `TRIGGER:-PT10M` | `minutes` | Relativo ao início: "10 min antes", "1 dia antes". |
| tipo de aviso | `ACTION:DISPLAY` | `method: popup` | Só notificação na tela. |
| **Lembrete solto** | `VTODO` com `DUE` e `VALARM` | tarefa ou evento com aviso | Lembrete sem card, como "ligar pro banco às 15h" (proposta de mapeamento). |

- **Dois jeitos:** avisos dentro de uma **Data** de card, ou **lembretes soltos**, sem card, que também aparecem no calendário. O lembrete solto é a exceção à regra "Data é o único jeito de pôr algo no calendário".
- **Notificação nativa do Windows:** ao fechar a janela o app fica na bandeja do sistema e avisa mesmo minimizado. Clicar na notificação abre o card (ou o lembrete).
- **Silêncio no Foco:** durante um bloco de foco os avisos esperam a próxima pausa, como no Focus Sessions.
- **Como ficou no app:** cada aviso aparece num quadro no canto da janela, com os botões (Abrir card ou Concluir, e Adiar 10 min), e também como notificação do Windows quando a janela não está em uso. A notificação do Windows não tem botões; clicar nela abre o card ou o lembrete. Os avisos de uma Data de dia inteiro saem às 9:00. O que venceu com o app fechado, até 24 horas antes, aparece quando ele abre. O lembrete solto é criado no calendário, na mesma caixinha do novo card. Fechar a janela deixa o app na bandeja; **Sair**, no menu do ícone, encerra. Abrir o app de novo mostra a janela do que já está rodando.
- **Onde fica:** os avisos ficam na Data, no YAML do card; os lembretes soltos em `.kvasir/reminders.yaml` (proposta).

### 2.4 Como o modelo aparece no disco

Acima de tudo existe o **acervo**: um local no disco onde ficam todas as trilhas e notas. A estrutura de pastas espelha o modelo: a **trilha** é uma pasta dentro do acervo, cada **card** é uma nota, e a **pasta com o mesmo nome da nota** encapsula o grafo interno dela, com as notas internas e os arquivos relacionados.

```
Acervo/                                ← local do disco com todas as notas
  Engenharia de Computação/            ← trilha
    Cálculo I.tex                      ← card sem grafo interno
    Cálculo II.tex                     ← card com grafo interno...
    Cálculo II/                        ← ...que é esta pasta
      Limites.tex
      Derivadas parciais.tex
      Derivadas parciais/              ← grafo interno de um card interno
      Integrais duplas.md
    Estatística.tex
  Idiomas/                             ← outra trilha
  .kvasir/
    .gitignore                         ← "library/": a Biblioteca nunca vai para o git (D-96)
    library/                           ← a Biblioteca: todos os arquivos do acervo (D-96)
      stewart-calculo-vol1.pdf         ← as trilhas e os cards só guardam o link
      grafico-sela.png
      Leituras/
        godel-escher-bach.epub
      Slides/                          ← subpasta Slides: slides na Estante
      Artigos/                         ← subpasta Artigos: artigos na Estante

D:\Livros\stewart.pdf                  ← arquivo guardado só pelo caminho: aparece no grafo, mora fora
```

```mermaid
classDiagram
    direction LR
    class Acervo {
        local no disco
    }
    class Pasta {
        nome
    }
    class ArquivoDeNota {
        nome.md | nome.tex
    }
    class Arquivo {
        guardado: na pasta | só o caminho
    }
    class Montagem {
        <<em estudo>>
        pastaExterna
    }
    Acervo "1" *-- "*" Pasta : trilhas
    Pasta "0..1" --> "0..1" Montagem : trilha apontando para fora
    Pasta "1" *-- "*" ArquivoDeNota : cards
    Pasta "1" *-- "*" Pasta : grafos internos
    Pasta "1" *-- "*" Arquivo : pdf, png...
    ArquivoDeNota "1" -- "0..1" Pasta : mesmo nome = grafo interno
```

- **Trilha ↔ pasta raiz**, **Card ↔ nota**, **grafo interno ↔ pasta com o nome da nota**. **Arquivos** (PDF, imagem, livro, slides) não moram nas trilhas: ficam na Biblioteca, em `.kvasir/library/`, e aparecem no grafo pelo link (D-96).
- Assim o acervo continua navegável fora do app, em qualquer gerenciador de arquivos, coerente com o princípio "os arquivos são seus".
- Renomear um card renomeia a nota e a pasta juntas.
- **Ao adicionar um arquivo**, o usuário escolhe: **mover** para a Biblioteca, ou **deixar onde está** e o app guarda só o caminho. Nos dois casos o arquivo aparece no grafo onde foi solto. Assim as trilhas só têm notas, e o `.gitignore` fica simples (D-96).
- **Arquivos que ainda estão nas trilhas** (movidos antes da D-96 ou colocados à mão: PDF, EPUB, imagens, slides, documentos) vão para a Biblioteca ao abrir o acervo. Um PDF ao lado de uma nota com o mesmo nome (nota exportada) fica onde está. Os links dos cards continuam valendo, e um caminho para o arquivo escrito na nota, como `\includegraphics{...}`, passa a apontar para a Biblioteca.
- Um arquivo guardado só pelo caminho pode ser apagado ou movido por fora, e os links quebram. Isso é responsabilidade do usuário. O app só precisa mostrar o elemento como "arquivo não encontrado", em vez de sumir com ele ou dar erro.
- **Montagem (em estudo):** apontar uma pasta externa para uma trilha, como se ela estivesse dentro do acervo. Aceita qualquer pasta, mesmo fora da estrutura nota + pasta com o mesmo nome, e exibe o que conseguir: `.md` e `.tex` viram cards, arquivos conhecidos viram elementos, e o resto é ignorado.

### 2.5 Onde ficam as propriedades (decidido em 07/11/2026, refeito em 16/12/2026, D-116)

**Nada fica dentro da nota.** O `.md` e o `.tex` guardam só o texto. Tudo o que o app sabe sobre uma trilha e os seus cards fica numa pasta oculta **`.properties/` dentro da pasta da trilha**, com **um arquivo por card**. A pasta `.kvasir/` da raiz guarda só o que é do acervo todo e do usuário: as configurações, a Biblioteca, o cache e a caixa de entrada.

```
Acervo/
  .kvasir/                        ← pasta oculta do app: o que é do acervo todo
    lock                               ← trava de uma janela por acervo
    settings.yaml                      ← as configurações do app
    library/                           ← os arquivos da Biblioteca
    elements/
      <id do elemento>.yaml            ← arquivo só pelo caminho, repositório, livro
    cards/
      <id do card>.yaml                ← só os cards da caixa de entrada, que não são de trilha
    cache/                             ← PDFs compilados (vão para a pasta só ao exportar) e miniaturas dos vídeos (`videos/`)
    calendar/                          ← sincronização com o Google Calendar
    migrated-v1/                       ← cópia do que havia antes da D-116, feita uma vez na migração
  Engenharia de Computação/            ← a pasta da trilha
    .properties/                       ← pasta oculta da trilha: vai junto quando ela é exportada ou é um repositório
      track.yaml                       ← nome, cor, estados, tipos, seleções, preâmbulo e visualizações
      track.bib                        ← gerado pela Bibliografia, editável
      cards/
        <id do card>.yaml              ← um arquivo por card
      decks/
        <id do baralho>.yaml           ← um arquivo por baralho: cards ligados, flashcards e agendamento (D-115)
    calculo-ii.tex                     ← só o texto; nome em slug, o título fica no arquivo do card
    calculo-ii/
```

Os nomes dentro de `.kvasir/` e de `.properties/` (pastas, arquivos e campos) são em inglês, como o código (D-76). A pasta da trilha é a que tem `.properties/track.yaml`; o campo `folder` do arquivo não manda, então renomear a pasta por fora ou importar com outro nome não perde nada. O `WatchService` ignora as duas pastas ocultas, que são do próprio app.

**Migração (versão 2):** ao abrir um acervo de antes, o app copia `tracks/`, `cards/` e `decks/` de `.kvasir/` para `.kvasir/migrated-v1/`, grava cada trilha e os seus cards na `.properties/` da sua pasta, leva o `.bib` e os baralhos junto e só então apaga os arquivos antigos. Os cards da caixa de entrada ficam onde estavam.

O arquivo de uma trilha (`.properties/track.yaml`) guarda `version`, `id`, `name`, `color`, `folder`, os estados (`states`: `id`, `name`, `color`, `category`). Os estados são de cada trilha (D-61). A trilha não tem mais tipos próprios (D-117): um `types` de antes só serve, ao abrir, para dar a forma aos cards sem forma, e some na próxima gravação, como o `type` dos cards. O preâmbulo LaTeX da trilha também é dela (`preamble`, D-78). As visualizações salvas ficam em `views`, uma entrada por módulo (`graph`, `kanban`, `list`), com a visualização mostrada (`current`) e a lista delas (`saved`: `id`, `name`, o filtro em `filter` e as escolhas do módulo, como `columns`, `sort` e `descending` da lista). O agrupamento e a ordenação do kanban continuam nas configurações.

O arquivo de um card (`.properties/cards/<id>.yaml`) guarda:
- `version`, `id`, a trilha (`track`) e, num grafo interno, o card pai (`parent`);
- o **título** (`title`) e o **caminho da nota** a partir da pasta da trilha (`note`, por exemplo `calculo-ii.tex` ou `calculo-ii/limites.tex`), para a pasta poder viajar;
- o **tipo** (`type`) e as **propriedades** (`properties`, cada uma com o seu `kind`): estado, tarefas, progresso, textos, datas, bibliografia, vídeos, relacionados e as que o usuário criar;
- as **conexões** de que ele depende (`dependencies`: a conexão fica no arquivo do **dependente**) e os **links manuais** que saem dele (`links`);
- a **posição fixa** do card solto (`fixed`), enquanto ele não tem conexão nem coluna;
- a **coluna** escolhida na disposição por dependência (`column`, D-83), só quando o usuário arrastou o card;
- o **estado anterior** ao último bloqueio automático, para restaurar depois (D-41).

Por quê:
- **Um arquivo por card:** cada mudança mexe num arquivo pequeno, um erro afeta um card só, e o git ou a nuvem mostram exatamente qual card mudou.
- **Em cada trilha, não na raiz** (D-116, 16/12/2026; antes ficava na raiz): a trilha é uma pasta completa, que se exporta num .zip, vira repositório git e é importada por outra pessoa com estados, datas, tarefas e baralhos.
- **Por id, não pelo nome:** o arquivo do card tem um id fixo e guarda o caminho da nota. Renomear o card no app só atualiza o caminho.

Cuidados:
- **Renomear no app:** atualiza o caminho e também os links nas outras notas, sem perguntar (D-49).
- **Renomear ou mover por fora:** com o app aberto, o `WatchService` do Java percebe e atualiza o caminho. Com o app fechado, o card fica em **erro** (vermelho, tracejado); se aparecer uma nota quase igual, ele sugere religar.
- **Pasta existente:** ao abrir, o usuário escolhe converter todas as notas em cards de uma vez; se não, o arquivo do card nasce na primeira edição (D-48).
- **Formato:** YAML, com um campo `version` para migrações (D-53, D-76).
- **Uma janela por acervo.** Se a nota aberta muda por fora, o app pergunta se recarrega (há configuração para recarregar sempre).
- **Versões (D-87):** a pasta da trilha, com a sua `.properties/`, é o submódulo git dela. Ver 2.7.
- **Exportar e importar (16/12/2026):** **Exportar trilha…** (menu da trilha no explorador) grava um .zip com a pasta da trilha inteira, `.properties/` incluída e `.git/` de fora. **Importar trilha…** (no **+** do explorador, no menu do espaço vazio do explorador e em Versões) abre um popup com um link de repositório git (**Clonar**, com `git clone --depth 1`; a pasta fica sendo um repositório) ou **Arquivo .zip…**. A trilha entra numa pasta livre com o seu nome. É recusada se o acervo já tem essa trilha ou um dos seus cards. Os arquivos da Biblioteca não vão junto: onde a trilha os usava, aparecem como não encontrados.

**Nome do app (18/12/2026).** O app se chamava SecondBrain e passou a se chamar Kvasir. Ao abrir um acervo antigo, a pasta `.secondbrain/` vira `.kvasir/` com tudo dentro, e a pasta de configuração do usuário (`SecondBrain` em `%APPDATA%`, `~/.config` ou `~/Library/Application Support`, ou o antigo `~/.secondbrain`) vira `Kvasir`, sem cópia.

### 2.6 Biblioteca, Estante e leitor (decidido em 28/11/2026)

**Biblioteca (D-85, D-96).** Uma pasta fixa dentro do acervo, `.kvasir/library/`, ignorada pelo git por um `.gitignore` em `.kvasir/`. Guarda todos os livros, arquivos, PDFs, EPUBs, slides e artigos do acervo; nada disso fica espalhado dentro das trilhas, o que complicaria o `.gitignore`. Nas configurações o usuário pode apontar a Biblioteca para uma pasta externa, se quiser; o padrão é a pasta do acervo. A Estante abre direto, sem pedir pasta. A subpasta **Slides** guarda slides e a subpasta **Artigos** guarda artigos; o resto é livro. Na Estante, o clique direito na capa e o campo **Tipo** do painel classificam cada arquivo como **Livro**, **Slides** ou **Artigo**, e essa escolha vale mais que a pasta (guardada em `.kvasir/library-kinds.yaml`).

**Capas.** Cada documento mostra a própria capa: a imagem de capa do EPUB ou a primeira página do PDF, guardadas em miniatura no cache. A capa desenhada (cor, título e autor) só aparece para quem não tem capa, como um PDF de primeira página em branco. O motivo é o versionamento: as trilhas vão virar repositórios git, e livros dentro delas seriam pirataria ao publicar. As notas só guardam o link para o arquivo; quem não tem o arquivo vê o link como elemento não encontrado.

**Estante (módulo da barra).** Mostra a Biblioteca como capas, com dois jeitos de ver (a troca fica no canto da tela):
- **Grade** (Estante A): capas com a barra de progresso e abinhas coloridas das marcações; chips **Todos**, **Lendo**, **Não iniciados**, **Lidos** e o filtro por trilha; busca por título, autor ou trecho. Clicar num livro abre um painel à direita só com os dados dele: formato, páginas, editora, trilha, progresso, **Continuar leitura**, onde está na Biblioteca e em quantos cards está ligado. O painel não mostra marcações nem notas.
- **Carrossel** (Estante B): uma fileira de capas por trilha.
- **Tipos de documento** (decidido em 29/11/2026): chips **Tudo**, **Livros**, **Slides** e **Artigos**. Em Tudo, uma prateleira por tipo. Slides aparecem como miniaturas 16:9; artigos, pela primeira página. O painel de um artigo mostra o resumo, **Copiar citação** (BibTeX) e o DOI.

**Leitor de livros (D-86).** Substitui o Kindle e o Google Play Books no computador. Abre como uma aba de documento.
- **Leitura e tema:** só o texto, numa coluna como um ebook (o modo teatro saiu em 30/12/2026). Enquanto um livro está aberto, a janela inteira toma o tema da página: com a página App (o padrão), o tema do próprio app; com a Clara, a Sépia ou a Escura, o tema Claro, Sépia ou Escuro do app, qualquer que seja o tema escolhido, com o alto contraste se estiver ligado. A página App tem o fundo e a letra do tema do app e muda com ele. Quando a claridade da página é outra que a da janela, a janela e a página vão de uma à outra devagar (1,5 s por padrão; Aparência liga, desliga e escolhe de 0,2 a 5 s); a troca de tema em Aparência é sempre na hora. Com a transição desligada, o Aviso de flashbang (Aparência) pergunta, ao abrir um livro claro com a janela escura, se abre assim mesmo (Abrir) ou no Modo Escuro, que põe a página no tema do app (App). Os controles só aparecem ao clicar no meio da página: barra de cima (voltar, sumário, buscar, notas, marcador, ajustar e girar num PDF, Aa, tela cheia), barra de progresso com os capítulos e as setas de página.
- **Gavetas:** uma gaveta à esquerda com as abas **Sumário**, **Marcações** e **Marcadores**; a busca abre num painel à direita.
- **Temas do app:** Configurações › Aparência mostra os temas em duas colunas, Claros e Escuros, cada claro ao lado do seu escuro (Claro e Escuro, Latte e Mocha, Gruvbox, Nord, Solarized, Tokyo Night Day e Night; Sépia, Frappé, Macchiato, Storm e Moon ficam sozinhos na linha, e o Customizado embaixo, ver Themes.pairs), e escolhe Escuro, Claro, Sépia, os quatro Catppuccin (Latte, Frappé, Macchiato, Mocha), Gruvbox, Nord e Solarized claros e escuros, e os quatro Tokyo Night (Day, Night, Storm, Moon) e liga o alto contraste para qualquer um deles (o escuro como o High Contrast do IntelliJ: fundo preto, bordas e seleção marcadas). Cada tema é um bloco `.root.<id>` do kvasir.css, e o alto contraste `.root.<id>.contrast`; o Palette lê os mesmos blocos. Fica no user.yaml.
- **Tema Customizado:** o último da lista. Em Aparência, "CSS do tema Customizado" escolhe um arquivo .css do usuário (Escolher…), lê de novo depois de editado (Recarregar) ou cria um com todas as cores do tema em uso (Criar modelo…). As variáveis `-sb-*` do seu `.root` valem no app todo, também no que o Java desenha, e qualquer outra regra de JavaFX CSS também vale; sem arquivo, é o Escuro. O arquivo fica onde está, com o caminho no user.yaml (`customCss`), e é lido a cada início. Cada janela o recebe como folha de estilo `data:` depois do kvasir.css (Themes.useCustom); uma cor que o Java não lê (como `derive()`) é recusada com a mensagem sob os botões.
- **Painel Aa:** tema (App, claro, sépia, escuro), estilo da página, fonte, tamanho, espaçamento, margens, alinhamento e modo de leitura.
- **Modos:** página única, página dupla (como folhas de papel com sombra e número, ou só o texto) e rolagem infinita, um texto contínuo em que os capítulos seguem um após o outro.
- **Estilos da página:**
  - **Livro TeX** (o padrão dos livros; antes "LaTeX livro"): a classe `book`, em Latin Modern. O capítulo abre numa página nova, à direita na página dupla, com “Capítulo N” e o título grandes; seções N.M numeradas; cabeçalho corrido com o capítulo à esquerda e a seção à direita.
  - **Artigo TeX** (o padrão dos artigos; antes "LaTeX artigo"): a classe `article`, com título e seções numerados em negrito, sem quebra, e o número da página centralizado.
  - **Clássico** (EB Garamond): título centralizado com ornamento, capitular na primeira letra do texto e seções em versalete.
  - **Ebook moderno** (Literata): número grande e claro acima do título, com um traço embaixo.
  - **Livro didático** (Source Serif com títulos em Roboto): o capítulo e a parte numa linha pequena acima do título.
  - **Simples** (EB Garamond, títulos em Cinzel, que vem no app sob a OFL): o título do capítulo centralizado em versalete, o texto justificado e uma capitular de três linhas na cor do texto.
  - **Configurações › Biblioteca › Estilos de página:** para cada estilo, a fonte do texto e a dos títulos (qualquer fonte instalada, ou a do estilo), a capitular (nenhuma ou de 2 a 5 linhas, colorida ou na cor do texto), o ornamento ❧ sob o título dos capítulos e Restaurar o estilo. Vale na hora nos livros abertos; só o que mudou fica no user.yaml (`pageStyles`, ver reader.PageStyles).
- **Estrutura do EPUB:** partes, capítulos, seções, epígrafes e resumos são reconhecidos pelas tags de título, pelo `epub:type`, pelas classes e estilos do livro, pelo sumário e, por último, pela aparência. Uma parte tem uma página só dela. O número do capítulo é o do próprio livro; só num livro sem números o leitor conta os capítulos.
- **Marcações** são um sublinhado na cor da nota (D-82); o comentário de uma marcação é uma nota com fita.
- **Artigos** abrem no mesmo leitor dos livros. Não há extração de referências nem janela de citação (decidido em 29/11/2026).
- A página dupla existe aqui; a D-77 (sem página dupla) vale só para o papel da nota aberto a partir do grafo.

**Leitor de slides** (decidido em 29/11/2026). Não é modo apresentação nem modo teatro: a vista normal mostra sempre a fileira de miniaturas e os controles. O painel da Estante tem **Continuar do slide N**.

### 2.7 Versões (D-87, implementado em 17/12/2026)

O acervo é um repositório git, e cada trilha é um repositório independente ligado a ele como submódulo; a Biblioteca fica fora. O módulo **Versões** mostra no centro uma linha por trilha, com **Acervo geral** na primeira, em palavras simples e sem termos de git: "5 cards alterados" com **Salvar versão**, "3 novidades" com **Baixar**, "Só neste computador" com **Publicar**, "N versões para enviar" com **Enviar**, ou **Sincronizado**. **Publicar** aceita o link de um repositório vazio ou cria um repositório privado no GitHub com o token. No topo, **Sincronizar tudo** e **Importar trilha**. Em aberto: um card agregador (como uma disciplina) ter o seu próprio submódulo.

### 2.8 IA pelo MCP (M-1 a M-21, implementado em 17 e 18/12/2026)

O app aberto é um servidor MCP só deste computador (127.0.0.1, porta 47213, com token), para o Claude Code e o Claude Desktop. A IA lê só as trilhas com **Disponível para agentes** ligado (menu da trilha), as notas, o progresso de estudo, e a Biblioteca inteira só para leitura, com os grifos. Nunca há chat no app. **Configurações › IA (MCP)** liga o servidor (desligado por padrão), mostra o token e tem **Conectar** para os dois clientes. Detalhes em [estado-atual.md](estado-atual.md).

Decisões de 18/12/2026, que substituem a barra de rascunho:

| Id | Decisão |
|---|---|
| M-13 | Três receitas fixas, como prompts MCP, que não se editam: **Mapear assunto em trilha**, **Flashcards deste capítulo** e **Replanejar pelos meus erros**. |
| M-14 | Depois de aceito, a origem "IA" fica só nos dados (`.kvasir/ai/origin.yaml`), nada na tela. Serve de filtro: **Origem › IA** no filtro das vistas e `origem:ia` na busca. |
| M-15 | Sem pacotes de rascunho, sem lista nem barra. Um card proposto é um card fantasma num estado próprio, teal, separado dos estados da trilha. |
| M-16 | O fantasma tem **✓** (aceitar) e **✕** (recusar) lado a lado no canto. Um duplo clique edita antes de aceitar. |
| M-17 | A mudança de um card que existe é uma cópia fantasma teal com a versão nova, ao lado do original. ✓ troca, ✕ descarta. |
| M-18 | Apagar um card que existe cobre o próprio card com hachuras teal. ✓ apaga, ✕ mantém. |
| M-19 | Uma dependência proposta é uma seta teal tracejada. Se toca um fantasma, segue o card; se liga dois cards que existem, tem ✓ e ✕ próprios no meio. |
| M-20 | Em lote: ✓ ou ✕ num fantasma selecionado vale para todos os selecionados. O menu do fundo do grafo ganha **Aceitar todas as propostas** e **Recusar todas**. |
| M-21 | Um baralho novo é um fantasma teal no grafo, e aceitá-lo aceita todos os seus flashcards. Flashcards novos num baralho que existe são linhas teal com ✓ e ✕ na página do baralho. |

As propostas esperando resposta ficam em `.kvasir/ai/draft.yaml`.

---

## 3. Estados do card

**O estado é informativo, nunca uma trava.** Um card Bloqueado não fica bloqueado de verdade: só avisa que o conhecimento de que ele depende ainda não foi atingido. Dá para abrir, editar e mudar o estado de qualquer card a qualquer momento.

Os estados são personalizados, e cada um pertence a uma categoria. O diagrama mostra as **categorias**. As setas cheias são o que o app **sugere sozinho** a partir das conexões e do progresso. Por cima disso, o usuário troca para qualquer estado quando quiser. Mas quando uma dependência muda, a sugestão automática passa por cima da escolha: um card **Disponível ou Em andamento** cuja dependência deixa de estar concluída volta para Bloqueado sozinho. Um card **Concluído nunca volta**, e nada passa adiante em cascata (D-40).

```mermaid
stateDiagram-v2
    [*] --> Bloqueado : criado com dependências não concluídas
    [*] --> Disponivel : criado sem dependências pendentes

    Bloqueado --> Disponivel : dependências concluídas
    Disponivel --> Bloqueado : ganhou dependência não concluída
    EmAndamento --> Bloqueado : dependência deixou de estar concluída
    Disponivel --> EmAndamento : primeira tarefa marcada
    EmAndamento --> Concluido : progresso chega a 100%
    Concluido --> EmAndamento : tarefa desmarcada ou nova tarefa

    Disponivel : categoria Disponível (ex. amarelo)
    Bloqueado : categoria Bloqueado (ex. vermelho)
    EmAndamento : categoria Em andamento (ex. azul)
    Concluido : categoria Concluído (ex. verde)

    note right of EmAndamento
        Além das setas, o usuário
        pode ir de qualquer estado
        para qualquer outro,
        inclusive forçar Concluído
        antes de 100%.
    end note
```

- Quando um card fica **Concluído**, os que dependem dele são reavaliados e saem de Bloqueado para o **estado que tinham antes** do bloqueio (ou Disponível, se nasceram bloqueados).
- **Quando reavaliar:** ao editar no app, ao abrir o app e quando um arquivo muda por fora.
- Um card **Bloqueado com 100% das tarefas** continua Bloqueado até as dependências serem concluídas.
- Um card **sem tarefas** (30/12/2026) tem um ✓ no cabeçalho, como o Vídeo e a Atividade, que o conclui. O estado também segue o que ele tem: abrir um vídeo ou um livro dele, ou escrever a nota, o põe Em andamento; com todos os vídeos marcados como assistidos (a caixa na seção Vídeos do editor) e todos os livros da Biblioteca dele lidos até o fim no leitor, ele fica Concluído. Um livro que não está na Biblioteca não conta. Nada disso reabre um card, e um card Bloqueado espera.
- Um **Módulo** fica Concluído quando todos os cards de dentro estão concluídos (e as tarefas dele, se tiver).
- Nas mudanças automáticas, o app usa a **primeira opção** da categoria, na ordem do usuário.
- Um card **sem a propriedade Estado** não bloqueia ninguém.
- Os cards de um **grafo interno herdam** o bloqueio do card pai.
- **Erro** é um estado do sistema, não do usuário: o card fica levemente vermelho e tracejado quando a opção de estado ou o tipo dele foi apagado, ou quando o arquivo da nota sumiu. Fica assim até o usuário resolver.
- **Mover** um card para outra pasta ou trilha remove as conexões dele e religa a cadeia: os pré-requisitos passam para os dependentes.
- No **kanban**, arrastar um card para qualquer coluna sempre funciona, mesmo que ele esteja "bloqueado" ou com tarefas pendentes.

---

## 4. Sequências

### 4.1 Editar e compilar uma nota LaTeX

```mermaid
sequenceDiagram
    actor U as Usuário
    participant E as Editor .tex
    participant N as NotaLatex
    participant C as Compilador (fora da thread do JavaFX)
    participant P as Visor de PDF

    U->>E: digita
    E->>N: atualiza o texto
    Note over E,N: ~1 s sem digitar: grava o .tex no disco (sem compilar)
    U->>E: Ctrl S ou Compilar
    N->>C: compila em segundo plano
    P-->>U: mostra o último PDF bom, "Compilando…"
    alt compilou
        C-->>N: PDF novo
        N->>P: Platform.runLater: troca o PDF
        P-->>U: "Compilado · há 1 s"
    else erro
        C-->>N: log com a linha do erro
        N->>E: Platform.runLater: marca a linha
        P-->>U: continua no PDF anterior
    end
```

### 4.2 Compor um documento a partir de vários cards

```mermaid
sequenceDiagram
    actor U as Usuário
    participant V as Visualização
    participant D as DocumentoComposto
    participant C as Compilador (fora da thread do JavaFX)
    participant P as Visor de PDF

    U->>V: seleciona os cards (caminho ou um a um)
    V->>D: cria o documento com as partes
    D->>D: sugere a ordem pelas conexões (dependências antes)
    U->>D: reordena, tira ou acrescenta partes e dá o título
    D->>D: gera um .tex temporário com um \input por nota
    D->>C: compila em segundo plano
    alt compilou
        C-->>D: PDF do documento
        D->>P: Platform.runLater: mostra o PDF
        U->>P: salva o PDF onde quiser
        Note over D: nada vira card, nada fica no grafo
    else erro numa parte
        C-->>D: log com a nota e a linha do erro
        D-->>U: aponta a parte com problema
    end
```

### 4.3 Link automático a partir de uma referência na nota

```mermaid
sequenceDiagram
    actor U as Usuário
    participant E as Editor da nota
    participant B as Busca (todas as trilhas)
    participant N as Nota
    participant G as Grafo

    U->>E: digita \href{ ou [[
    E->>B: procura notas e arquivos pelo que foi digitado
    B-->>E: sugestões de todas as trilhas
    U->>E: escolhe uma
    E->>N: grava a referência no texto
    N->>G: relê as referências da nota
    G-->>U: o link tracejado aparece sozinho
    Note over N,G: apagar a referência apaga o link.<br/>Nada vai para .kvasir/.
```

### 4.4 Arrastar um card para um dia do calendário

```mermaid
sequenceDiagram
    actor U as Usuário
    participant Cal as Calendário
    participant C as Card
    participant A as .properties/cards/<id>

    U->>Cal: arrasta e solta num dia
    alt veio da lateral "Sem data"
        Cal->>C: cria uma propriedade Data nesse dia
        Cal-->>U: abre o nome da data em edição (proposta)
    else era uma data que já estava num dia
        Cal->>C: muda o dia só dessa data, mantém o nome e a hora
    end
    C->>A: grava
    Cal-->>U: a data aparece no dia novo, na cor da trilha do card
```

### 4.5 Editar uma nota Markdown

```mermaid
sequenceDiagram
    actor U as Usuário
    participant E as Editor .md
    participant N as NotaMarkdown
    participant R as Conversor Markdown → HTML
    participant W as Papel (WebView)

    U->>E: digita
    E->>N: atualiza o texto
    Note over E,N: ~1 s sem digitar: grava o .md no disco (sem atualizar o papel)
    N->>N: grava o .md no disco
    U->>E: Compilar ou Ctrl S (D-80)
    N->>R: converte (cada bloco leva a linha de origem)
    R-->>W: HTML novo
    W-->>U: papel atualizado, na mesma posição de rolagem
    U->>W: clique duplo num ponto do papel
    W->>E: linha de origem do bloco
    E-->>U: cursor naquela linha
    opt exportar ou documento composto
        N->>R: HTML completo
        R-->>N: PDF gerado a partir do HTML
    end
```

---

## 5. Funcionalidades das telas

Cada interação desenhada na página **Telas** do Figma e o que ela faz nos dados. O que está marcado **(proposta)** é o que a tela sugere mas ainda não foi decidido; as dúvidas maiores estão nas perguntas no fim.

Regras que valem para todas as linhas:
- **O usuário quase nunca move cards.** Arrastar cria conexões, links ou muda o valor de uma propriedade. As posições escolhidas à mão são só o ponto onde um card solto é criado (2.2) e, na disposição por dependência, a coluna do card (D-83).
- **Nada é trava.** Toda ação funciona com qualquer card, em qualquer estado.
- **Tudo o que não é texto vai para `.kvasir/`** (seção 2.5). O texto da nota só muda quando o usuário escreve nele.

### 5.1 Início e navegação

| Interação | O que acontece | Regra |
|---|---|---|
| **Barra de módulos** (à esquerda, sempre visível) | Um ícone por módulo, como no VS Code e no Obsidian (D-84): explorador, busca, grafo, kanban, lista (logo abaixo do kanban), calendário, estante, flashcards e versões. Embaixo ficam o tomate do Foco (2.3.4), o acervo e as configurações. | Cada módulo é independente e é uma lente sobre a mesma base. O grafo não é o principal e também pode ser ocultado. |
| **Clicar num módulo de visualização** (grafo, kanban, lista, calendário, estante, versões) | Mostra o módulo no centro, no lugar do que estava. | Módulos não abrem abas. A barra de cima do centro mostra só a trilha e as ferramentas do módulo. |
| **Clicar em Explorador** | Abre a view Explorador no centro, como as outras (D-113, 07/12/2026, corrige o D-84): a árvore completa do acervo em detalhe, com trilhas, pastas, cards (as notas `.tex`), grafos internos dentro do seu card, arquivos e a Biblioteca por último. Cada linha tem o ícone, o nome, o tipo ou a forma, a data de modificação e, nos arquivos, o tamanho; as pastas abrem e fecham. Clique duplo abre o card com a nota, a trilha no grafo e o arquivo no programa padrão; o botão direito tem os mesmos menus do explorador. Os restos do LaTeX (`.aux`, `.log` etc.) ficam de fora. Não mexe no painel lateral. | |
| **Clique direito na barra** | Menu com uma caixa de marcar por módulo: marcar mostra, desmarcar oculta. | Ocultar só tira o ícone; nada muda nos dados. |
| **Documentos abertos** (nota, livro, slides) | Cada um ganha uma aba no topo do centro, como arquivos no VS Code. O × fecha a aba. | Só documentos têm abas (decidido em 29/11/2026). |
| **Primeira abertura** | O app pede o acervo: **Criar um acervo novo** ou **Abrir uma pasta existente**. | Qualquer pasta serve; o app mostra o que conseguir ler (como na montagem, 2.4). Cria `.kvasir/` na raiz se ainda não existir. |
| **Explorador** | Árvore com as trilhas, as pastas, os cards (na cor do estado), as notas e os arquivos, com a contagem de itens de cada pasta. Clicar abre. | Arquivo guardado só pelo caminho mostra ↗. Caminho quebrado aparece riscado em vermelho, com ⚠, e nunca some. |
| **+ no topo do explorador** | Cria um card novo na mesma pasta do card selecionado (decidido em 07/11/2026). | Sem card selecionado, cria na raiz da trilha aberta (proposta). Abre o editor de card novo. |
| **Tela inicial** (Início B, quando não há nada aberto no centro) | No topo, os atalhos **Nova nota**, **Nova trilha**, **Ir para arquivo** e **Comandos**, cada um com a sua tecla. Embaixo, três colunas: **Recentes** (cards modificados), **Próximos** (cards com Data perto de hoje) e **Continuar lendo** (livros da Estante com o progresso). Clicar num card abre a trilha dele, e a câmera voa até ele; clicar num livro abre o leitor na última posição. | Recentes: a última mudança na nota ou nas propriedades do card, mais recente primeiro. Próximos: Datas de hoje e dos próximos 7 dias, e as atrasadas de cards que não estão concluídos, mais cedo primeiro (proposta). Mostra cards de todas as trilhas, com a cor da trilha. Continuar lendo: os livros abertos por último (D-84, D-86). |
| **Busca do explorador (Ctrl F)** | Busca um arquivo dentro da trilha aberta: cards, notas e arquivos dela. ↑↓ navega, ↵ abre, Esc fecha. | Só a trilha aberta; para buscar em tudo, o runner (Ctrl Espaço). |
| **Painel lateral** (D-113) | Abre e fecha só pelo seu botão (o retângulo com a barra à esquerda): fechado, o botão fica no topo da barra de módulos e expande o painel; aberto, o botão sai da barra e fica no canto direito do cabeçalho do painel, onde recolhe. Os módulos da barra não abrem nem fecham o painel; Nova trilha, Mostrar no explorador e Ctrl F abrem, porque precisam dele. Aberto ou fechado fica guardado entre sessões. | Só muda o espaço da tela. |
| **+ ao lado da contagem de uma trilha** | Cria um card na raiz da trilha e abre o editor do card. | O botão grande de nova trilha no rodapé saiu (decidido em 19/11/2026): o **+** do topo já cria trilhas. |
| **Nova trilha** (o **+** do topo do explorador) | Cria a pasta da trilha na hora, como uma linha nova na árvore com o nome em edição, e abre o espaço vazio ao lado. | Sem diálogo (D-16). Esc com o nome vazio desiste e não cria nada (proposta). |
| **Acervo sem trilhas** (07/12/2026) | A última trilha se apaga como as outras, digitando o nome dela. Nada cria trilha sozinho, nem ao abrir o app de novo. Sem trilha, o grafo, o kanban, a lista e o Explorador mostram só um **+ Nova trilha** no meio do espaço, as páginas de trilha das Configurações (Tipos, Estados e o preâmbulo do LaTeX) mostram o mesmo botão, o caminho da trilha some da barra de cima, e Preâmbulo da trilha sai da paleta. O calendário continua com os seus dias, com **Novo card aqui** em cinza; Novo lembrete continua valendo. Nova nota (Ctrl N) leva a criar uma trilha. O Diário e a Caixa de entrada só aparecem quando usados. | O + do topo do explorador continua criando a trilha. |
| **Runner (Ctrl Espaço)** | Uma caixa no meio da tela para rodar comandos e buscar arquivos em todas as trilhas, em três grupos: **Cards**, **Notas e arquivos** e **Trechos** do texto das notas. ↑↓ navega, ↵ abre, Ctrl ↵ abre ao lado, Esc fecha. | Abrir um card troca para a trilha dele, se precisar, e a câmera voa até ele. Abrir um trecho abre a nota naquele ponto. |
| **Paleta de comandos (Ctrl P)** | Todas as ações do app num lugar só, com o atalho de cada uma. | Cada ação é um comando com um atalho editável (Configurações › Atalhos). |

### 5.2 Barra da trilha

| Interação | O que acontece | Regra |
|---|---|---|
| **Trilha** (à esquerda) | Mostra o nome da trilha aberta no módulo. | Não há abas Grafo, Kanban, Lista e Calendário: trocar de visualização é clicar noutro módulo da barra da esquerda (D-84, 29/11/2026). Cada módulo tem o seu próprio filtro (2.3); as visualizações salvas ficam só na paleta (D-112). |
| **A barra é a da janela** | A janela não tem a moldura do Windows (decidido em 19/11/2026): arrastar a barra move a janela, o duplo clique maximiza, as bordas redimensionam, e soltar no topo da tela maximiza ou num lado ocupa metade. | Como no VS Code e no Obsidian. O encaixe imita o do Windows, sem o painel de layouts do Windows 11. |
| **Minimizar, Maximizar e Fechar** | No canto direito da barra, encostados na borda, na ordem do Windows; cada um com 46 px de largura, a altura toda da barra (40 px) e um símbolo de 10 px. | Com a janela maximizada, Maximizar vira **Restaurar** (dois quadrados), seja qual for o jeito de maximizar: botão, duplo clique na barra ou soltar no topo da tela. Fechar fica vermelho sob o mouse e é o único jeito de sair pela barra. A barra não tem mais o **···**: as configurações ficam na barra de módulos, e o preâmbulo e os tipos no clique direito na trilha, em **Parâmetros** (D-104). |
| **Primeiro botão da direita** (o ícone muda com o módulo) | Grafo: nenhum (disposição e fundo ficam no olho flutuante, D-104). Kanban: **Agrupar por**. Lista: **Colunas**. Calendário: mês ou semana. | Fica guardado na visualização. |
| **Filtro** | Abre o popup de regras: propriedade, operador e valor; **Adicionar regra**; × tira uma regra; **Limpar** tira todas. | Ver 2.3.1. O filtro é do módulo aberto. O botão fica aceso enquanto ele tem filtro. |
| **Ordenar** (só no kanban) | Escolhe a propriedade e a direção. | Ordena os cards dentro de cada coluna. Não aparece no grafo, na lista nem no calendário (2.3). |
| **Exibição** (olho flutuante no canto do espaço do grafo) | Aparece quando o mouse chega perto do canto e some com fade enquanto cards são manipulados (D-104). Junta Exibição, Disposição e Fundo. Interruptores de links, conexões, notas e arquivos, e os concluídos normais, apagados ou ocultos. | Só muda o desenho, nunca os dados. |

### 5.3 Grafo

| Interação | O que acontece | Regra |
|---|---|---|
| **Arrastar um card na horizontal** (só na disposição por dependência) | O card sobe com sombra e acompanha a coluna mais próxima; ao soltar, encaixa na coluna onde está a maior parte dele. | Colunas de encaixe (D-83). Só vale entre os pré-requisitos e os dependentes; fora disso o card volta. Arrastar na vertical não faz nada. A coluna fica em `column`. Radial e por forças ignoram as colunas. |
| **Criar um card num ponto vazio do espaço** | O card nasce ali e fica fixo; os cards em volta se afastam numa animação magnética. | Fica fixo até ganhar a primeira conexão ou ser arrastado para uma coluna; daí a disposição passa a arrumá-lo (2.2). Link não solta o card. O gesto é o clique direito no vazio, que abre o menu **Novo › Card**; o clique duplo no vazio não cria nada, e o clique duplo num card, selecionado ou não, abre a edição dele (D-99). |
| **Escolher a disposição** (por dependência, por forças, radial) | Os cards deslizam até o lugar novo e a câmera centraliza o grafo. | A posição é sempre calculada. Na radial, cada filho fica em volta do próprio pai, todas as setas têm o mesmo comprimento e nenhuma atravessa um card; um card com dois pais fica no ângulo entre eles. Quando um card se ramifica, todas as setas curvam e o pai fica centrado entre os filhos. |
| **Zoom** (roda do mouse ou − e +) | O card mostra mais ou menos conforme a distância (seção de zoom em `grafo-e-conexoes.md`). | As posições não mudam entre os níveis. Ao afastar, o card médio vira direto uma miniatura sem texto e, no mais longe, uma bolinha na cor do estado, com tamanho pelo peso. Não há nível com texto miniaturizado. |
| **Corpo do card comum** (decidido em 06/12/2026) | Com tarefas, mostra as duas primeiras, a contagem e a barra de progresso. Sem tarefas, mostra uma única linha com a informação mais relevante, nesta ordem: (1) a **Data**, se o início ou o fim cai entre hoje e os próximos 7 dias, ou se está em andamento ou atrasada sem o card estar concluído, com o nome, o dia e "em 3 dias", "em andamento" ou "atrasada há 2 dias" (atrasada fica em vermelho); (2) o **Vídeo**, com o ícone de play, o título e o canal; (3) a **Bibliografia**, com o ícone de livro, o sobrenome do primeiro autor e o ano da primeira obra (a principal, se houver), mais "+N" se houver outras. Sem nada disso, o card fica fino, só com o título. | Vale para a forma comum (Assunto); a forma Vídeo continua com a miniatura. A altura do card segue o que ele mostra: cheia com tarefas, menor com a linha, fina só com o título. A disposição empilha os cards pela altura de cada um e mantém as regras: um filho na mesma linha, dois filhos com o pai centrado e setas curvas, o mesmo para dois pais, e as conexões longas passam entre os cards. As setas saem e chegam no meio da borda. No zoom médio, só o título. |
| **Faixa de estado** | A faixa colorida no topo de todas as formas segue o arredondamento do card, sem pontas sobrando nos cantos. | Só desenho. |
| **Hover nos níveis afastados** | Mostra o título e o progresso perto do card e destaca as suas conexões. | Só desenho. |
| **Clique num card** | Seleciona (borda) e a nota dele **espia** na borda direita do grafo: uma tira branca do papel do PDF, com a aba **<**. | No `.tex`, usa o último PDF compilado. No `.md`, o papel é o HTML da nota no WebView (4.5). Um `.tex` que nunca compilou espia com o texto puro (proposta). Clicar fora do card ou Esc tira a tira (proposta). |
| **Clique duplo no papel** | Abre o editor LaTeX no mesmo ponto do texto (5.9). | |
| **Aba < da nota espiando** | A nota abre **ao lado** do grafo, como um painel lateral com o papel. Ganha a aba **>**. | O grafo não escurece e continua usável ao lado. **>** volta para espiando. Não há página dupla (D-77). |
| **Clicar noutro card com a nota aberta** | O papel troca para a nota do card novo, no mesmo tamanho (proposta). | |
| **Seta no topo do card** (expandir) | Abre o painel vertical com tudo o que o card guarda: tarefas, bibliografia, vídeos e relacionados. Num card de forma **Módulo**, o painel fica lado a lado: propriedades numa coluna à esquerda e o grafo interno à direita (D-95). A coluna da esquerda lista também todo o conteúdo dos cards internos (os cards do grafo interno, não os dependentes na trilha): as tarefas, as datas, a bibliografia, os vídeos e os relacionados de cada um (D-98). | O card comum fica por cima dos vizinhos e a disposição não muda. O Módulo, o Vídeo, a Atividade e a Nota crescem no lugar, para a direita e para baixo, e os vizinhos abrem espaço, com as setas presas no meio da borda. Clicar na seta de novo recolhe. |
| **Formas expandidas de Vídeo, Atividade e Nota** (D-106, 06/12/2026) | **Vídeo (V2):** estreito, com a miniatura inteira no alto, o play no meio, a duração e o check nos cantos; abaixo, o título, o canal, a data de publicação e a duração, e depois as propriedades como numa nota: tipo, estado, data, tarefas com a barra, bibliografia e relacionados. **Atividade (A1):** o ingresso aberto: no canhoto, o dia e o mês do prazo, o dia da semana com a hora, a contagem e o círculo grande que conclui; à direita, as subtarefas com a barra e, numa coluna, datas, lembretes, bibliografia, vídeos, de quem depende e relacionados. **Concluída (A3):** o canhoto solto, inclinado, verde e carimbado ENTREGUE, e o ingresso com as subtarefas riscadas, as quatro primeiras e o resto contado. **Vencida** (D-110, prazo passou sem concluir): o mesmo canhoto solto, agora vermelho, amassado (facetas em vermelhos próximos e contorno irregular, iguais para o mesmo card) e carimbado VENCIDA, com o prazo e a hora embaixo; o círculo do título fica vermelho e vazio, "venceu há N dias" (ou "venceu ontem") aparece sob o título e a barra fica vermelha. **Nota (N1):** a folha de vidro na cor da nota, com a fita, o título na cor, o texto da nota inteiro como compila (títulos, parágrafos, fórmulas em destaque e itens) e, no pé, os links da nota e as cores. | O play abre o vídeo no navegador, nunca no card. O lápis ao lado da seta abre a edição do card; as setas para fora ficam só no Módulo. Os círculos da Atividade, aberta ou fechada, concluem ou reabrem o card. As bolinhas de cor da Nota trocam a cor na hora. O texto da Nota que não couber termina em "…" e a edição mostra tudo. "+ Nova subtarefa" abre a edição do card com o teclado já no campo Adicionar tarefa (17/12/2026). |
| **Forma Projeto** (D-109, 07/12/2026) | Card de um repositório do GitHub com visual de terminal, mais escuro que os outros cards. **Fechado:** a faixa do estado no topo, o dono sobre o nome com o ícone de branch, o último commit como uma linha de prompt (›) e, em mono, o id curto, o branch e há quanto tempo; as estrelas, as issues e os PRs abertos; e a barra das linguagens ao longo da borda de baixo. **Expandido** (380 de largura): o dono e o nome, a descrição, os tópicos em chips, as contagens, a barra das linguagens com a legenda (até quatro, o resto em "Outras"), o começo do README (títulos, parágrafos e itens; selos, imagens, código, tabelas e HTML ficam de fora; a última linha esmaece) e, embaixo, as tarefas e os relacionados do card. Sem tipo, sem estado e sem maximizar. Os dados vêm da API pública do GitHub e ficam guardados na propriedade `repository` do card, para aparecerem offline; são buscados de novo uma vez por dia. Projeto só é oferecido para card com repositório. | Novo › Projeto pede o link do repositório no lugar do nome, como o Vídeo; um link que não é de repositório do GitHub desfaz o card. O card ganha o nome do repositório na hora. O botão de link no expandido abre o repositório no navegador e a seta fecha o card. No editor do card, o campo **Repositório** (ao lado de Vídeos) aceita um link do GitHub, que libera a forma Projeto; tirar o repositório volta o Projeto ao card comum. Repositório privado: o **Token do GitHub** fica em Configurações › Geral, mascarado, com Testar (mostra de quem é o token) e Remover; é guardado só na configuração do usuário (`user.yaml` na pasta de configuração do sistema: `%APPDATA%\Kvasir` no Windows, `~/.config/Kvasir` no Linux, `~/Library/Application Support/Kvasir` no Mac), nunca no acervo nem no settings.yaml, e as variáveis GITHUB_TOKEN e GH_TOKEN valem como alternativa. |
| **Botão maximizar** (setas para fora) | Abre o grafo interno do card. | Só aparece nos cards de forma **Módulo**, no editor do card e no explorador; Atividade, Nota, Vídeo e as outras formas não têm o botão (06/12/2026). O menu do card continua com **Criar grafo interno**: ao criar, o card vira Módulo (D-105) e o botão aparece. |
| **Menus do botão direito** (D-107, 06/12/2026) | **Card:** Abrir (em negrito: abre o editor e a nota, ou o que Configurações › Ações escolheu para o clique duplo, D-118), Abrir nota, Abrir ou Criar grafo interno; Novo › Card dependente, Card pré-requisito e os tipos; Estado ›, Tipo › e Cor da nota › (só na Nota); Adicionar › Tarefa, Data, Bibliografia, Vídeo; Recortar, Renomear, Duplicar, Copiar referência; Selecionar › Pré-requisitos, Dependentes, Cadeia inteira; Mostrar no explorador, na pasta e Copiar caminho; Excluir. **Vários cards:** Estado, Tipo, Agrupar num Módulo novo, Recortar, Duplicar e Excluir (n). **Arquivo:** Abrir, Abrir com o programa padrão, Mostrar na pasta, Copiar caminho, Tirar do grafo. **Espaço vazio:** Novo ›, Colar, Disposição ›, Exibição ›, Ajustar à tela, Selecionar tudo, Voltar ao nível de cima (só dentro de um grafo interno) e Preâmbulo da trilha. O explorador (card e trilha), o kanban, a lista e o texto da nota têm os seus, com os mesmos itens. **Seta:** Ir para a origem, Ir para o destino, Inverter direção (cinza se fecharia um ciclo), Excluir conexão; no link tracejado, Mostrar onde está na nota e Remover link (só o feito à mão). No card fixo, Devolver à disposição. **Explorador:** Novo › Pasta (um Módulo), Recolher tudo e, na trilha, Ordenar › Ordem do grafo (os bloqueados por último), Estado, Nome e Recentes (escolher de novo desfaz) e Exibir › Disponíveis, Em andamento, Concluídos e Bloqueados, guardados na trilha; o card fantasma tem um X que recusa a sugestão; no fundo, Nova trilha e Abrir a pasta do acervo. **Nota:** Inserir › Citação, Referência a nota, Figura, Seção ›, e Mostrar no PDF. **Estante:** Continuar leitura, Abrir com o programa padrão, Tipo ›, Copiar citação BibTeX, Copiar chave \cite, Mostrar na pasta, Copiar caminho; no fundo, Abrir a pasta da biblioteca. **Leitor:** na seleção, Copiar com citação e Buscar no livro; na marcação, Ir para e Copiar texto; no marcador, Ir para e Renomear; na página, Marcar página, Sumário, Buscar no livro e Tela cheia. **Calendário:** na data, Abrir card, Abrir nota, Mostrar no grafo, Editar data, Duplicar data e Remover esta data; no dia vazio, Novo card aqui, Novo lembrete aqui e Ir para hoje. **Abas:** Fechar (Ctrl W), Fechar as outras, à direita e todas, Reabrir aba fechada (Ctrl Shift T), Mostrar no grafo ou na estante, no explorador, Copiar caminho e Mostrar na pasta. **Barra de título:** Restaurar, Minimizar, Maximizar e Fechar. A paleta (Ctrl P) traz, em Ações, os itens dos menus que valem ali, com o caminho do submenu. | Ordem fixa: abrir, criar, editar, propriedades, lugar, e Excluir por último, depois de uma linha. O atalho fica à direita, em cinza; o que não se pode fazer agora fica cinza, e o que não faz sentido some. Os atalhos novos são editáveis em Configurações › Atalhos: F2, Ctrl D, Ctrl Enter, Ctrl X e Ctrl V, Shift Alt R, Shift Alt C, Shift F10 (ou a tecla Menu), Ctrl A, Alt ←, Ctrl 0, e Ctrl B e Ctrl I na nota. Duplicar copia o tipo, as propriedades, os links e o texto da nota, sem as conexões. Recortar e Colar movem o card para outro nível da trilha, ou para a raiz de outra trilha, religando a cadeia (D-51). Agrupar num Módulo novo põe os cards dentro de um Módulo: as conexões entre eles ficam, o que chegava neles de fora chega no Módulo e o que saía deles sai do Módulo, menos o que fecharia um ciclo. Um card com grafo interno não é recortado, duplicado nem agrupado. |
| **Tipo é a forma** (D-117, 16/12/2026) | Os tipos criados pelo usuário (nome, ícone e propriedades iniciais, D-100) saíram. O **tipo** de um card agora é o que antes se chamava forma: Módulo, Assunto, Atividade, Nota, Vídeo e Projeto, cada um com o seu ícone. O submenu **Tipo ›** troca o tipo; o filtro, o kanban (Agrupar por Tipo, uma coluna por tipo e sem "Sem valor"), a coluna Tipo da lista, o ícone e a coluna Tipo do explorador e o calendário mostram esse tipo. Arrastar um card no kanban agrupado por tipo só muda o tipo quando o card pode tê-lo (D-111). Não há mais página Tipos de card nas Configurações nem chip de tipo no editor do card. | No código e no disco continua `CardShape` e `shape`. Um card de antes com `type` e sem `shape` recebe, uma vez, a forma que o tipo tinha (D-105); o `type` e os `types` da trilha somem na gravação seguinte. As propriedades que os cards já tinham ficam. |
| **Formas permitidas por card** (D-111, 07/12/2026) | A forma só é oferecida quando o card tem o que ela mostra. **Módulo:** sempre oferecida; um card com grafo interno é **só** Módulo, porque o grafo de dentro precisa do botão de abrir. **Assunto, Atividade e Nota:** sempre oferecidas, porque mostram o que todo card tem ou pode ganhar (título, nota, estado, tarefas e datas). **Vídeo:** só para card com pelo menos um vídeo, porque a forma é a miniatura e o play; tirado o último vídeo, o card volta a Assunto. Com vários cards selecionados, Forma › só deixa as formas válidas para todos; as outras ficam em cinza. O mesmo vale no chip de forma do editor do card. Trocar o tipo nunca força uma forma inválida: o card fica com a que tinha. **Novo › Vídeo** (grafo, explorador e kanban) nasce pedindo o link no mesmo campo em que se digitaria o nome; com Enter num link do YouTube, o app busca título, canal, miniatura, data e duração, e o título do card passa a ser o do vídeo. Esc, campo vazio ou algo que não é link desfaz a criação, sem deixar card Vídeo vazio. **Adicionar › Tarefa, Data, Bibliografia e Vídeo** abrem o editor do card, mesmo se ele estiver aberto em outro card, com a seção aberta e o foco no campo de digitar dela (Data já cria a data de hoje, aberta para editar). **Novo ›** (espaço do grafo, card do grafo, explorador, + da trilha e paleta) lista primeiro **Card, Atividade, Módulo, Nota e Vídeo**, cada um com o ícone da sua forma em 16 px à esquerda do nome, como o New do IntelliJ; depois de uma linha vêm os tipos da trilha, com os seus ícones. Cada item cria o card já na forma e abre o campo do nome (Vídeo pede o link). Ao lado de um card, Card dependente e Card pré-requisito ficam no lugar de Card. **Forma ›** e **Tipo ›** seguem o mesmo padrão: ícone à esquerda e os nomes alinhados mesmo quando um item não tem ícone (Nenhum). | Regra das telas, não do arquivo: uma forma já gravada fora dessas regras continua sendo lida. |
| **Clique duplo num card** | Abre o editor do card no lugar dele, sobre o grafo escurecido (5.7). | **Pronto** ou Esc fecha. |
| **Arrastar da alça de um card até outro** | Cria uma conexão de dependência. | Só entre cards da mesma trilha: um alvo de outra trilha, ou que não é card, não acende. Uma conexão que fecharia um ciclo é recusada. Os estados são reavaliados na hora (seção 3). |
| **Apagar uma conexão** | Selecionar a seta e Delete (proposta). | Os estados são reavaliados. |
| **Escrever uma referência na nota** | Cria o link automático (4.3). | Sugere notas e arquivos de todas as trilhas. Apagar a referência apaga o link. |
| **Buscar no grafo** | Traz os resultados (arquivos da trilha, arquivos só pelo caminho, livros da biblioteca) para perto dos cards em foco. | Não muda nada até o usuário soltar o resultado. |
| **Soltar um elemento num card** | Cria um link manual; o card de destino acende enquanto o elemento está em cima. | Guardado em `.properties/cards/<id>.yaml` da trilha; não aparece no texto da nota. |
| **Soltar um arquivo de fora num card** | Cria o link manual com o card na hora, sem perguntar nada (decidido em 07/11/2026). | O arquivo entra guardado só pelo caminho, na pasta onde o card está, e dá para movê-lo para a pasta depois (proposta). |
| **Soltar um arquivo de fora no espaço** | Pergunta: **mover** para a pasta, ou **deixar onde está** e guardar só o caminho. | O arquivo entra na pasta da trilha, ou na do grafo interno aberto. Nos dois casos aparece como se estivesse na pasta (2.4). |
| **Nota fantasma: Criar card** (botão tracejado) | Cria um card no grafo interno, com uma nota própria para aprofundar a divisão. | Se o card ainda não tem pasta, ela é criada e ele ganha grafo interno. A divisão continua na nota principal. |
| **Nota fantasma: ×** | Recusa a sugestão. | A recusa fica no arquivo do card, para a fantasma não voltar; se a divisão mudar de nome, ela volta (proposta). |
| **Ocultar sugestões** (16/12/2026) | Depois de três × seguidos (no máximo 45 s entre um e outro), aparece embaixo do grafo "Ocultar sugestões?" com **1 dia**, **1 semana** e **Até reativar**. | Some sozinho em 12 s. Enquanto ocultas, nenhuma nota fantasma aparece. Configurações › Editor › **Sugestões de cards** liga e desliga de novo; o prazo fica em `ghostsHiddenUntil` no settings. |
| **Clicar num EPUB** | Abre o livro do jeito da nota: espia na borda direita e a aba **<** abre ao lado. Para ler de verdade, **Continuar leitura** abre o leitor (2.6) numa aba (proposta). | O texto reflui na largura do painel. Sumário para pular de capítulo; abre na última posição de leitura. Não tem clique duplo para editor (o EPUB não é uma nota). |
| **Elemento não encontrado** | O arquivo cujo caminho quebrou aparece como "não encontrado". | Nunca é apagado sozinho; o usuário pode apontar o caminho novo ou tirar o elemento (proposta). |

### 5.4 Compor documento

| Interação | O que acontece | Regra |
|---|---|---|
| **Compor documento** | Abre o painel, pelo menu do olho do grafo ou por Comandos. Os cards já selecionados entram na ordem das conexões. | Enquanto o painel está aberto, um clique num card só o escolhe. Esc ou × fecham. |
| **Escolher o caminho** | Clicar nos cards em ordem, ou num card e depois noutro (o app pega o caminho de conexões entre eles). Cada card escolhido ganha um número, e clicar de novo o tira. | Seção 4.2. |
| **Painel Compor documento** | Título, o tipo do documento (`article`, `report` ou `book`; começa pelo da trilha), as partes em ordem (alça para reordenar, × para tirar) e a chave **Unificar LaTeX**. Ligada, as notas viram um só .tex na classe escolhida: cada nota é um `\chapter` (report, book) ou um `\section` (article), os títulos dela descem um nível e a bibliografia é uma só no fim. Desligada, cada nota é compilada como é, com a sua lista, e os PDFs vêm um depois do outro; o tipo não vale. | Módulo não entra no documento: só cards com nota própria são escolhidos (16/12/2026). O resultado é só um PDF, mostrado ao lado e salvo onde o usuário quiser. Não vira card nem elemento do grafo, e nada fica em `.kvasir/`. Um duplo clique no PDF leva à nota e à linha, nos dois modos. Um erro diz a nota e a linha. |

### 5.5 Kanban

| Interação | O que acontece | Regra |
|---|---|---|
| **Arrastar um card para outra coluna** | Troca o valor da propriedade agrupada. | Sempre funciona, mesmo com dependências pendentes. Para uma coluna de categoria Concluído, é o "forçar concluído"; se depois uma dependência deixar de estar concluída, a indicação automática passa por cima (seção 3). O lugar dentro da coluna vem do botão Ordenar. |
| **Coluna Sem valor** | Junta os cards sem essa propriedade e só aparece quando há algum (18/12/2026). | Arrastar para ela tira o valor; arrastar dela para outra coluna dá o valor ao card. |
| **Agrupar por** | Escolhe Estado, outra seleção (Semestre, Prioridade...) ou Tipo. **Nova seleção…** cria uma seleção nas configurações. | Agrupado por Tipo, arrastar troca o tipo, que muda só nome e ícone (`cards-e-notas.md`). A faixa do card sempre mostra o estado. |
| **+ no cabeçalho da coluna** ou **Novo card** | Cria um card já com o valor da coluna e abre o editor de card novo. | O card novo vai para a raiz da trilha. |
| **··· no cabeçalho da coluna** | Edita a opção (nome e cor) (proposta). | Mudar a opção muda todos os cards que a usam. A categoria não se escolhe (ver Estados e seleções). |
| **Cartão** | Título, ícone e tipo, a próxima data e o progresso. | As propriedades do cartão são escolhidas na visualização (`Kanban.cartao`). |

### 5.6 Lista

| Interação | O que acontece | Regra |
|---|---|---|
| **Clicar no cabeçalho** | Ordena pela coluna; clicar de novo inverte. | É a única forma de ordenar a lista (o botão Ordenar é só do kanban). Fica guardado na visualização. |
| **Colunas** | O botão Colunas lista as propriedades: clicar mostra ou esconde (olho ou ×) e arrastar muda a ordem; arrastar o cabeçalho também muda. Título é sempre a primeira. Uma lista nova mostra Tipo, Estado, Progresso e Próxima data. | Fica guardado na visualização (`Lista.colunas`). |
| **Célula com "—"** | O card não tem essa propriedade. | Conta como "está vazia" nos filtros. |
| **Coluna Próxima data** | Mostra a Data mais próxima a partir de hoje, com o nome. | Valor calculado, não guardado. |
| **Novo card** (embaixo da última linha) | Cria um card na raiz da trilha e abre o editor. | Igual ao kanban. |
| **Clique e clique duplo numa linha** | Clique seleciona; clique duplo ou Enter abre o card e a nota, igual ao grafo e ao kanban. | Títulos e textos são ordenados como se lê em português: Álgebra fica com o A, Cálculo antes de Circuitos. |

### 5.7 Calendário

| Interação | O que acontece | Regra |
|---|---|---|
| **Setas e Hoje** | Navega entre os meses (ou semanas) e volta para hoje. | |
| **Cada data num dia** | Aparece como "nome da data · card", na cor da trilha do card. Um card com várias datas aparece em cada dia. | Seção 2.3. Datas de todas as trilhas aparecem juntas. |
| **Lista de calendários** (uma caixa por trilha, com a cor) | Mostra ou esconde as datas de cada trilha. | Igual aos "Meus calendários" do Google. A cor da trilha é escolhida aqui (proposta). |
| **Data de um card concluído** | Aparece com ✓. | O ✓ vem da categoria do estado do card (proposta). |
| **Arrastar da lateral Sem data para um dia** | Cria uma propriedade Data no card, naquele dia. | O nome da data nova abre em edição na própria etiqueta (proposta). A lateral lista os cards sem nenhuma Data. |
| **Arrastar uma data para outro dia** | Move só aquela data; o nome e a hora continuam. | O card continua nos outros dias em que tem datas. |
| **Semana** | Datas sem hora ficam na faixa do dia inteiro; datas com hora ficam no horário. | Soltar num horário define a hora; soltar na faixa do dia inteiro tira a hora (proposta). |
| **Clique duplo numa data** | Abre o editor do card na seção Datas (proposta). | |
| **Evento importado do Google** | Aparece no dia como nota fantasma: translúcido, contorno tracejado, só com o título e a hora. | Seção 6. Aparece no calendário de todas as trilhas. Fica só no calendário: não entra no grafo até virar card. |
| **Fantasma de evento: Criar card** | Cria um card com uma propriedade Data ligada ao evento e abre o editor de card novo. | O card vai para a trilha do calendário aberto. A Data guarda o id do evento, então as mudanças seguem a sincronização. |
| **Fantasma de evento: ×** | Recusa o evento. | A recusa fica em `.kvasir/calendar/events.yaml`; o evento não volta, mesmo se mudar no Google. |

### 5.8 Editor do card

| Interação | O que acontece | Regra |
|---|---|---|
| **Título** | Edita o título do card. | Renomeia a nota e a pasta juntas (2.4). |
| **Abrir nota** | Abre o `.tex` ou o `.md` do card. | |
| **Estado e seleções** (Semestre...) | Cada chip abre as opções. | O estado escolhido vale até uma dependência mudar (seção 3). O tipo não tem chip: muda pelo clique direito, em **Tipo** (D-117). |
| **Card de forma Vídeo** | Mostra a miniatura inteira, em 16:9 na largura do card, com o play no meio, a duração no canto de baixo e o check no de cima. Abaixo dela, uma barra com o título em até duas linhas e, menores e mais apagados, o canal e a data de publicação do primeiro vídeo da propriedade Vídeos (06/12/2026). O play abre o vídeo no navegador; o check do canto marca o card como concluído, e clicar de novo desmarca. | O vídeo nunca toca dentro do app. Ao desmarcar, o card volta ao estado de antes, e as regras dos pré-requisitos valem para ele e para os dependentes. Clique duplo, mesmo no play, abre a edição. Sem vídeo ou sem internet, miniatura neutra com o título do card na barra. No zoom médio, a miniatura e o título. O card é mais alto que o comum, e a disposição abre espaço para ele. A forma expandida está em 5.3 (D-106). **Novo › Vídeo** cria o card já com a forma. |
| **Cor da nota** (só em card com forma de nota) | Uma paleta com as cinco cores e **sem cor**. | A cor fica no card e também colore as marcações ligadas a ele no leitor (D-86). A fita foi sorteada ao criar e não muda. |
| **Tarefas** | Alça reordena, a caixa marca, o texto edita no lugar, × remove, **+ Adicionar tarefa**. | Marcar ou desmarcar recalcula o progresso, que pode mudar o estado (seção 3). A ordem das tarefas é do card. |
| **Datas** | Cada data tem nome, dia e hora opcional. **Adicionar data** (e Adicionar › Data no menu) abre na hora o calendário para o dia; escolhido o dia, a data nasce e o foco vai para o nome, todo selecionado, e Enter confirma; fechado sem dia, nenhuma data é criada (07/12/2026). Na repetição **Toda semana**, o dia da data já vem marcado; cada dia (S T Q Q S S D) liga e desliga com um clique, preenchido na cor de destaque quando ligado, e grava o BYDAY; o último dia marcado não desliga. O término fica numa linha e a contagem ou o dia em outra, para nada ser cortado. Depois de adicionar uma tarefa, um vídeo ou uma obra, o campo continua com o foco para a próxima. | Seção 2.3. |
| **Bibliografia** | ★ marca principal ou complementar. O campo "Adicionar da Biblioteca" busca por título ou autor, e o que já está no card não aparece na busca. Clicar na obra abre o leitor; × remove. | A obra é guardada pela chave da Estante (o caminho dentro da Biblioteca), com o título e o autor, para continuar visível como fantasma se o arquivo sumir (D-85). O card só ganha Bibliografia com a primeira obra e perde com a última. A busca online por ISBN ou DOI fica para depois; quando vier, um livro novo entra na Biblioteca (2.6) e depois no card. |
| **Vídeos** | Colar o link do YouTube traz a miniatura, o título, o canal, a data de publicação e a duração. Clicar no vídeo abre o navegador; × remove. | O título e o canal vêm do oEmbed do YouTube, e a data e a duração, da página do vídeo. Sem internet, o link fica no card e a busca tenta de novo a cada cinco minutos. As miniaturas ficam em `.kvasir/cache/videos/`. O card só ganha Vídeos com o primeiro link e perde com o último. |
| **Relacionados** | **Vincular nota, livro ou repositório.** No card expandido, os vinculados à mão aparecem primeiro e depois até 3 encontrados sozinhos, com o motivo; clicar leva ao card. | Vincular cria um link manual (2.2). Os automáticos seguem a regra de 2.2 e não ficam guardados no card. |
| **Campos do editor** | Todos os campos aparecem, vazios ou não: os chips de tipo e seleções ("Sem tipo", "Semestre: —"; o estado muda só no kanban, D-103), Tarefas, Datas e, no fim, um campo **Texto** livre. O card só ganha a propriedade quando o campo é preenchido: a primeira tarefa traz as tarefas e a barra de progresso, e tirar a última tira as duas; apagar o texto tira a propriedade. | Substitui o **+** de Propriedades (decidido em 19/11/2026). Um card novo nasce só com o estado (D-101). |
| **Ctrl F na nota** | Abre a busca no texto do `.tex` (ou do `.md`), com as ocorrências destacadas. ↵ vai para a próxima, Shift ↵ volta, Esc fecha. **Substituir** (uma ou todas) na mesma barra (proposta). | No grafo e no explorador, Ctrl F busca um arquivo na trilha; Ctrl Espaço abre o runner (decidido em 30/11/2026). |
| **Excluir card** | Manda tudo para a lixeira do sistema: a nota, a pasta do grafo interno (com o que tem dentro) e o arquivo do card em `.kvasir/` (decidido em 07/11/2026). | Pede confirmação antes (proposta). Como vai para a lixeira, dá para recuperar por lá. As conexões e os links que apontavam para o card somem junto. |
| **Pronto ou Esc** | Fecha o editor. | Cada mudança é gravada na hora em `.properties/cards/<id>.yaml` da trilha (proposta). |

### 5.9 Notas, LaTeX e bibliografia

| Interação | O que acontece | Regra |
|---|---|---|
| **Ctrl S ou Compilar no `.tex`** | Compila fora da thread do JavaFX; o visor fica no último PDF bom com "Compilando…". | Seção 4.1. Digitar só grava o texto (~1 s depois de parar), não compila (D-80). Ao abrir a nota, o papel mostra o último PDF compilado. |
| **Clique duplo num ponto do PDF** | Abre o editor LaTeX já posicionado no trecho do `.tex` que gerou aquele ponto, com o cursor na linha. | Vale no PDF espiando, ao lado e no documento composto (aí abre a nota da parte certa). Usa o SyncTeX gerado na compilação. Sem SyncTeX (compilação antiga ou com erro), abre a nota no começo. |
| **Ctrl + clique numa linha do `.tex`** | Realça no PDF o trecho que saiu daquela linha e rola o papel até ele. | Se o texto mudou depois da última compilação, a linha é seguida até o lugar em que estava. |
| **Digitar no `.md`** | O editor fica à esquerda e o papel à direita. O texto se salva sozinho a cada pausa; o papel só muda com **Compilar** ou **Ctrl S**, como no `.tex` (D-80), quando o Markdown vira HTML no WebView. | Seção 4.5. Fórmulas `$…$` e `$$…$$` são desenhadas no HTML (proposta: KaTeX). Uma referência `[[…]]` vira link, como em 4.3. |
| **Clique duplo no papel do `.md`** | Abre o editor do `.md` no bloco (parágrafo, título, item) que gerou aquele ponto. | Cada bloco do HTML guarda a linha do `.md` de onde veio. Funciona no papel do WebView. No PDF exportado, não (proposta). |
| **Gerar o PDF de um `.md`** | O PDF sai do mesmo HTML do papel, com o mesmo visual. | Só quando precisa de um arquivo: exportar, imprimir ou entrar num documento composto. Na tela o `.md` sempre mostra o HTML. |
| **Erro de compilação** | Marca a linha no editor, mostra o log resumido embaixo e mantém o PDF anterior. | Nada trava a edição. Um erro dentro do preâmbulo da trilha aparece como erro do preâmbulo, com o botão para abri-lo. |
| **Inserir citação** | Lista as obras da Bibliografia do card primeiro e, depois de uma linha, o resto da Biblioteca. Escolher uma insere `\cite{chave}` no cursor. | A chave é o sobrenome do primeiro autor com o ano (`stewart2013`), a mesma do BibTeX que a Estante copia. |
| **Editar o preâmbulo da trilha** | Abre a tela do preâmbulo (`\documentclass`, `\usepackage`, comandos). | O editor da nota mostra de `\begin{document}` a `\end{document}`; o preâmbulo não inclui `\begin{document}`. Ao salvar, o app grava o arquivo completo: preâmbulo da trilha, `\title` do título do card, `\author` e a nota (D-78). Mudar o preâmbulo vale para cada nota na próxima gravação. |
| **Zoom no papel** | − e + na barra do papel, ou Ctrl e a roda do mouse, reduzem e aumentam o PDF. | De 25% a 300%, começando em 70%. O zoom não muda o PDF, só a tela. |
| **Salvar PDF** | Grava uma cópia do PDF compilado onde o usuário escolher. | O PDF de trabalho fica no cache de `.kvasir/` (D-53). |
| **Buscar livro** | Busca por título, autor, ISBN ou DOI na Biblioteca e online. Aberta pela Bibliografia de um card, a obra escolhida entra nele. | Uma Biblioteca só, em `.kvasir/library/`, para todas as trilhas e grafos internos (D-85, D-96). Uma obra achada online não tem arquivo: fica em `.kvasir/references.yaml`, e um clique nela abre a página na web. A Estante só mostra o que tem arquivo. |
| **Compilar uma nota com `\cite`** | O `.bib` da trilha recebe as obras citadas e as da Bibliografia dos cards, e a nota termina com a lista de referências. | O app só acrescenta entradas: o que o usuário editar no `.bib` fica. Uma nota ou preâmbulo com bibliografia própria não muda. |
| **Modo Vim** (D-108, 06/12/2026) | Ligado em Configurações › Editor (desligado por padrão), o editor do `.tex` abre no modo normal. **Modos:** normal, inserção, visual (de caracteres `v` e de linhas `V`) e comando (`:`). **Movimentos:** `h j k l`, `w b e`, `0 ^ $`, `gg G`, `f t F T` com `;` e `,`, `%` e contagens (`3w`, `5j`). **Operadores:** `d c y` com movimentos e com os objetos `iw aw i{ a{ i( a( i" a" i$ a$`, dobrados (`dd cc yy`) e `D C Y`. **Também:** `i a I A o O`, `p P`, `u` e Ctrl R, `.`, `r x X`, `J`, `> <` (e `>> <<`), `/ ?` com `n N`, registros `"a`…`"z` e `"+` (área de transferência), `:w` (compila), `:q` (fecha a nota), `:wq` e `:número`. O modo aparece na barra de status embaixo do editor: NORMAL, INSERÇÃO, VISUAL, VISUAL LINHA ou o comando sendo digitado. | No modo de inserção o editor é o de sempre: autocomplete, Enter inteligente, Tab da tabela e indentação automática continuam valendo. Esc fecha primeiro o popup do autocomplete, se houver um aberto; sem nada aberto, volta ao modo normal. Os atalhos com Ctrl (Ctrl S, Ctrl F, Ctrl B…) continuam valendo em qualquer modo. Desfazer volta uma mudança inteira (um `dw`, ou tudo o que foi digitado numa inserção). |
| **Tabela** (barra do editor do `.tex`, 07/12/2026) | Uma grade para escolher linhas e colunas; a tabela entra com um **·** em cada célula, e Tab, Shift Tab e Enter andam entre elas, alinham as colunas e criam linha nova no fim. O que se digita, cola ou completa numa célula que só tem o **·** toma o lugar dele, venha o cursor de clique, setas, Tab, Enter ou Vim; espaço não conta. | Ao compilar, a célula que ainda só tem o **·** sai vazia no PDF: o app troca o · por um espaço só na cópia que vai para o compilador, sem mexer na nota, e as linhas e colunas ficam no mesmo lugar para a sincronia entre o texto e o PDF. A nota guarda o · como guia enquanto a célula está por preencher; um · fora de tabela é só um ponto. |
| **Arrastar imagens para o editor do `.tex`** (07/12/2026) | Enquanto as imagens passam sobre o texto, uma barra vertical de 2 px na cor de destaque fica no caractere sob o mouse, onde elas vão entrar; ela segue cada movimento, inclusive nas linhas quebradas só na tela e com o editor rolado, e some ao sair do editor ou ao soltar. Perto da borda de cima ou de baixo, o texto rola sozinho. Ao soltar, cada imagem vai para a pasta do card e entra uma figura no lugar. | A barra fica numa camada própria acima do texto, sem pegar o mouse, porque o cursor do texto não pisca enquanto o foco está no programa de onde se arrasta. |

### 5.10 Configurações

As Configurações abrem num painel sem a moldura do Windows (Figma, Telas, Configurações, 07/12/2026): à esquerda, "Configurações" no topo e as categorias, cada uma com o seu ícone, em três grupos com o título pequeno e apagado, como no Obsidian (23/12/2026): **Kvasir** (o que vale para o app todo), **Trilha** (com a trilha a escolher logo abaixo do título; as páginas do grupo valem para ela) e **Módulos** (a página de cada módulo só aparece enquanto ele está ligado); à direita, o título da página com o **x** de fechar. Esc fecha, e o painel se arrasta pelo título. **Diálogos:** o app tem um diálogo só, no mesmo visual (Figma, Diálogo — Adicionar arquivo): painel escuro sem moldura do sistema nem ícones do JavaFX, título e **x** em cima, o texto ou o campo no meio e os botões embaixo à direita, o principal em destaque (azul, ou vermelho quando apaga) e os outros neutros. Enter dá a resposta principal e Esc fecha sem resposta. Ele serve para excluir, desfazer link, apagar trilha (com o nome digitado), nota alterada por fora, adicionar arquivo (as duas escolhas em linhas, como no Figma) e o nome ou a nota de um marcador no leitor. Seletores de data e de cor, sliders e listas seguem o mesmo tema.

| Aba | O que tem | Regra |
|---|---|---|
| **Geral** | Pasta do acervo, formato (só `.tex` por enquanto) e autor padrão das notas novas, o que fazer ao adicionar arquivos, cards internos no explorador e a lista de propriedades órfãs para religar. | Uma órfã é um card cuja nota sumiu do disco. Religar é escolher o `.tex` certo dentro do acervo; as órfãs nunca são apagadas sozinhas. O autor entra no `\author` de toda nota; um `\author` escrito na nota vence. |
| **Estados e seleções** (07/12/2026) | Estados com cor e nome, em ordem que se muda com as setas, e **Novo estado**, sem escolher categoria; seleções com nome e opções em fichas, cada uma com o seu x, e **+ opção**. | Os quatro estados de base (Bloqueado, Disponível, Em andamento e Concluído) guardam o comportamento mesmo renomeados ou com outra cor, e não têm lixeira: não se excluem. Todo estado criado pelo usuário conta como em andamento. Um estado já gravado com outra categoria continua valendo, só a tela não a mostra mais. Excluir um estado criado leva os cards para outro em andamento. Excluir uma opção ou seleção tira essa seleção dos cards. |
| **Editor** (16/12/2026, junto com o LaTeX) | Modo Vim (desligado por padrão), sugestões de cards e, abaixo, o que era a página LaTeX: Tectonic embutido ou o TeX da máquina (latexmk, ou pdflatex, achado no PATH), cada um com o caminho onde foi achado; o que falta fica cinza e "não encontrado". Compila só com Ctrl S ou o botão Compilar (D-80). | Seção 5.9 (D-108). O Vim vale para o editor do `.tex` e muda na hora nas notas abertas. Com o TeX da máquina, as pastas de figuras e a `.bib` entram por `TEXINPUTS` e `BIBINPUTS`. |
| **Ações** (D-118, 16/12/2026) | O que o clique duplo e o Enter fazem em cada tipo, um seletor por linha. **Módulo:** Abrir nota, Abrir grafo interno ou Expandir. **Assunto** e **Nota:** Abrir nota ou Expandir. **Atividade:** Abrir nota, Expandir ou Marcar como feita. **Vídeo:** Abrir nota, Tocar vídeo ou Expandir. **Projeto:** Abrir nota, Abrir repositório ou Expandir. **Arquivo:** Abrir no app ou Abrir com o programa padrão. **Baralho:** Abrir baralho ou Estudar. | O padrão dos cards é Abrir nota (o editor do card e a nota juntos), o do arquivo é Abrir no app e o do baralho, Abrir baralho. Vale no grafo, no kanban e na lista; Expandir só no grafo, e fora dele a nota abre. Marcar como feita alterna, como o check do card. Sem vídeo ou sem repositório, a nota abre. Fica em `cardActions` nas configurações, só o que difere do padrão. |
| **Nota** (grupo Trilha, 23/12/2026) | O formato padrão da nota (`.md` ou `.tex`) e o preâmbulo LaTeX da trilha escolhida. | Parâmetros › Preâmbulo, no clique direito da trilha, abre aqui com ela escolhida. |
| **Visualização padrão** | Trilha nova abre em grafo, kanban, lista ou calendário; disposição, fundo, mostrar links, mostrar conexões e concluídos (normais, apagados, ocultos). | Cada trilha pode mudar depois. |
| **Grafo** (grupo Módulos) | Espessura das setas e o que a roda do mouse faz no grafo (mover na horizontal, na vertical, zoom); embaixo, em **Avançado**, fechado, os ajustes do laboratório: folgas da disposição por dependência, distância entre anéis da radial, as forças da simulação (repulsão, força e comprimento da mola, gravidade, atrito, atração da pasta). O resfriamento (0,08), o raio magnético (200) e as trocas do zoom semântico (14%, 41,25% e 70,25%) são fixos. Prévia ao vivo e **Restaurar padrões**. | Valem para todas as trilhas (proposta). Valores e faixas em `grafo-e-conexoes.md`, "Ajustes do grafo". |
| **Calendário** | Conectar a conta do Google, escolher quais calendários do Google são importados, e ligar ou desligar a sincronização. | Seção 6. Cada trilha exporta para um calendário do Google com o seu nome e cor. |
| **Módulos** | Uma caixa por módulo da barra, como no clique direito (D-84). | Desligar um módulo tira a página dele das Configurações. |
| **Biblioteca** | Por padrão `.kvasir/library/`, ignorada pelo git. **Usar uma pasta externa** aponta para outra pasta e **Voltar à pasta do acervo** desfaz (D-96). | Mudar a pasta não move os arquivos; a Estante passa a ler a pasta nova. |
| **Aparência** | Tema em miniaturas: Escuro; Claro e Sistema aparecem desligados por enquanto. Barra de módulos e painel lateral à direita. | |
| **Atalhos** | Todos editáveis, em grupos (Geral, Módulos, Nota) com busca; as teclas aparecem como teclas. Clicar grava a combinação nova (Esc cancela, Backspace deixa sem atalho), cada linha mudada tem o seu desfazer, e **Restaurar padrões** volta todos. **Mostrar nos menus** (ligado por padrão) esconde as teclas ao lado dos itens de todos os menus; os atalhos continuam valendo. | Conflitos aparecem em vermelho com "também em …". Os atalhos ficam num registro só (`Shortcuts`), que a barra de módulos, os menus e a paleta leem. |

### 5.11 Flashcards e baralhos (decidido em 19/11/2026, refeito em 10/12/2026, D-115)

O módulo **Flashcards** fica na barra de módulos (**Shift+B**; **Ctrl+Shift+B** de qualquer lugar) e funciona como o Anki: uma lista de baralhos, a página de cada baralho e a revisão. Não há colunas por fase. Figma, Ideias, 291:19313 (Flashcards e baralhos estilo Anki). Nenhuma dessas telas tem texto explicativo.

| Tela | O que mostra | Regra |
|---|---|---|
| **L1 Lista** | No topo, **Flashcards**, quantos baralhos há, a busca (baralho ou card), **Novo baralho** e **Estudar tudo · N**. Colunas **Baralho**, **Novos**, **Aprendendo**, **Revisar** e **Ligado a**. Cada linha tem a lombada na cor do baralho, o ícone, o nome, as três contagens em mono e negrito (Novos em azul, Aprendendo em vermelho, Revisar em verde, zero em cinza) e os chips dos cards ligados (+N quando não cabem). À direita, **Estudar** na linha com o mouse ou selecionada, ou **em dia** em verde quando nada vence. | O botão de ícones **Lista \| Capas** troca para L2. |
| **L2 Capas** | Os mesmos baralhos em capas, como a Estante. | |
| **Filtro** | **Todos**, **Com pendentes** e **Em dia**, um divisor e **Todas as trilhas ▾**, iguais aos da Estante. | Com pendentes = algo vence hoje. |
| **D1 Página do baralho** | Os flashcards do baralho, **Estudar**, e a Agenda e o Histórico de cada flashcard. | Sem a seção "Ligado a" e sem o gráfico dos 7 dias. Agenda e Histórico mostram o flashcard inteiro, sem seletor de pergunta. |
| **R1 Pergunta** | A frente do flashcard e **Mostrar resposta** (**Espaço**). | A ordem: aprendendo vencidos, revisões vencidas, novos, respeitando os limites diários. |
| **R2 Resposta** | A resposta embaixo da pergunta e **De novo**, **Difícil**, **Bom** e **Fácil** (teclas **1** a **4**), cada um com o intervalo do FSRS. | Cada resposta é gravada na hora. Uma pergunta que continua aprendendo hoje volta na mesma sessão. Em **Alternativas**, escolher uma (clique ou número) mostra a resposta, com a escolhida errada em vermelho e a certa em verde. Na **Oclusão**, a região perguntada tem borda vermelha e as outras ficam cobertas no estilo de cada uma. **Editar** abre os campos do flashcard (E2) ao lado, e fechar mostra a pergunta de novo. |
| **R3 Fim da sessão** | Anel verde com um visto, **<Baralho> em dia**, revisadas, tempo e acertos (%), **Próxima revisão amanhã · N cartas**, e os botões **Voltar ao baralho** e **Estudar <próximo baralho com pendentes> · N** (principal). | |
| **E1 Criar** (janela, C1 a C5) | Uma janela com o tipo em chips, os campos do tipo e a prévia; uma variante por tipo: Básico, Lacuna, Resposta, Alternativas, Oclusão. | Sem contador de "adicionados nesta janela". A janela continua aberta para o próximo flashcard. |
| **E2 Editar** (painel lateral, X1 a X5) | Clique duplo num flashcard: os mesmos campos de E1, num painel à direita da página do baralho, com excluir e fechar; uma variante por tipo. | Grava enquanto se digita. |
| **Tab e troca de tipo** | Tab passa ao próximo campo. Trocar o tipo leva o texto da Frente e do Verso para os campos correspondentes do novo tipo. | Ver 2.3.3. |
| **Imagens** | Botão de imagem ao lado do campo, ou Ctrl V com uma imagem copiada. | Vão para `Flashcards/` na Biblioteca (D-96); o flashcard guarda o caminho. |
| **G1 Grafo** | Clique direito no espaço vazio › **Adicionar** › **Baralho** › escolher o baralho: o nó aparece onde foi o clique. Arrastar um link do nó até um card liga os dois, com uma linha tracejada. | Só aparece no grafo onde foi posto. A linha tracejada não é dependência nem link manual. Tirar o nó não apaga o baralho. |
| **Sepultar** | Tira a pergunta da sessão até amanhã (tecla `-`). | Não mexe no agendamento. |
| **Menus** | **Baralho** (lista, capa e grafo): Estudar (Enter), Novo flashcard (Ctrl N), Abrir, Renomear (F2), Copiar (Ctrl C), Ligar a card ou Mostrar no grafo (no grafo, Tirar do grafo), Mover › trilha, Exportar e Excluir (Del). **Vazio da lista:** Novo baralho, Importar, Colar (Ctrl V) e Selecionar tudo (Ctrl A). **Flashcard:** Editar (Enter), Marcar como › Estudado ou Não estudado, Suspender (Reativar quando todos estão suspensos), Copiar (Ctrl C), Mover › baralho, Histórico, Reiniciar e Excluir (Del). **Vazio da página:** Novo flashcard (Ctrl N), Colar (Ctrl V) e Selecionar tudo (Ctrl A). | Ctrl+clique escolhe vários. Excluir um baralho pergunta antes, porque leva os flashcards; excluir flashcards não pergunta e mostra **Desfazer** (ou Ctrl Z). Colar um baralho faz "<nome> (cópia)" com tudo novo. Mover um baralho tira ele dos grafos e dos cards da trilha antiga. Suspenso sai da revisão sem perder o progresso. Ligar a card põe o baralho no grafo da trilha e abre esse grafo. |
| **Exportar e Importar** | Um arquivo `.baralho` (YAML) com o baralho, os flashcards com o progresso e as imagens dentro. | Importar cria um baralho novo na trilha aberta, sem grafo e sem cards ligados. |

### 5.12 Estante (decidido em 28/11/2026)

| Interação | O que acontece | Regra |
|---|---|---|
| **Grade ou Carrossel** | Troca entre as capas em grade e uma fileira por trilha. | Fica guardado (proposta). |
| **Chips Todos, Lendo, Não iniciados, Lidos** e **Todas as trilhas** | Filtram as capas. | Só desenho. |
| **Chips Tudo, Livros, Slides, Artigos** | Escolhem o tipo de documento; Tudo mostra uma prateleira por tipo. | Decidido em 29/11/2026. |
| **Clicar numa capa** | Abre o painel à direita com os dados do livro, o progresso e **Continuar leitura**. | Sem marcações nem notas no painel (D-85). |
| **Continuar leitura** (ou clique duplo na capa) | Abre o leitor numa aba, na última posição. | Slides abrem no leitor de slides; artigos, no leitor de livros. |

### 5.13 Leitor (decidido em 28/11/2026)

| Interação | O que acontece | Regra |
|---|---|---|
| **Clicar no meio da página** | Mostra ou esconde os controles. | Modo teatro (D-86). |
| **Setas, ← → ou roda do mouse** | Passa a página (ou rola, na rolagem infinita). | A posição de leitura é guardada sozinha. |
| **Barra de progresso** | Mostra a página, o capítulo e quanto falta para o fim dele; arrastar pula. | |
| **Sumário, Buscar, Marcações** | Abrem a gaveta na aba certa, ou a busca; clicar de novo fecha. | |
| **Marcador** (estrela) | Marca ou desmarca a página atual. | A aba Marcadores lista todos. |
| **Ajustar** (só em PDF) | Encaixa a página inteira na altura; o clique seguinte encaixa na largura, e assim alterna. | O ícone mostra o próximo ajuste. Escolher as margens no Aa desfaz o ajuste. Guardado por arquivo. |
| **Girar** (só em PDF) | Gira todas as páginas 90° para a esquerda, sem sair da página atual. | Seleção, marcações e marcadores giram junto. Guardado por arquivo. |
| **Ctrl + roda do mouse** (só em PDF) | Aumenta ou diminui a página. | Parte do ajuste atual; não é guardado. |
| **Selecionar um trecho** | Marca com a cor da nota e permite escrever um comentário. | A marcação é uma nota com fita (D-82). |
| **Aa** | Tema, estilo da página, fonte, tamanho, espaçamento, margens, alinhamento e modo de leitura. | O padrão é Livro TeX nos livros e Artigo TeX nos artigos; cada um guarda a sua escolha de estilo. |

### 5.14 Versões (D-87, implementado em 17/12/2026)

| Interação | O que acontece | Regra |
|---|---|---|
| **Salvar versão** | Guarda as mudanças daquela trilha. | Uma linha por trilha, sem termos de git (2.7). |
| **Baixar** e **Publicar** | Trazem as novidades ou mandam a trilha que só existe neste computador. | A Biblioteca nunca vai junto (D-85, D-96). |
| **Sincronizar tudo** | Faz as duas coisas em todas as trilhas. | |
| **Importar trilha** (D-87; nome de 16/12/2026) | Abre o mesmo popup do **+** do explorador: um link de repositório git (clona a trilha de outra pessoa como submódulo) ou um .zip feito por **Exportar trilha**. | Os livros dela aparecem como links sem arquivo. |

### 5.15 Propostas da IA (M-15 a M-21, 18/12/2026)

| Interação | O que acontece | Regra |
|---|---|---|
| **A IA propõe um card** | Aparece no grafo do nível dele um card fantasma, tingido de teal com borda tracejada, com **✓** e **✕** no canto de cima. | Teal é um estado próprio das propostas, fora dos estados da trilha. As setas de que ele depende são teal e tracejadas. |
| **A IA propõe mudar um card** | Uma cópia fantasma com a versão nova (título, tarefas, estado) aparece ao lado do original, na mesma coluna. | ✓ troca o card pelo da cópia; ✕ descarta a cópia. Uma mudança só de dependências não faz cópia: as setas novas aparecem teal e tracejadas entre os dois cards, com ✓ e ✕ no meio. |
| **A IA propõe apagar um card** | O próprio card fica coberto de hachuras teal, com ✓ e ✕. | ✓ apaga, religando a cadeia; ✕ mantém. |
| **A IA propõe um baralho** | O baralho aparece como fantasma teal no grafo, ligado aos cards dele. | ✓ aceita o baralho com todos os flashcards. |
| **A IA propõe flashcards num baralho que existe** | Linhas teal no fim da página do baralho, cada uma com ✓ e ✕. | Cada flashcard é aceito ou recusado sozinho. |
| **Clique duplo num fantasma** | Abre o que pode mudar antes de aceitar: título e nota. | O botão direito tem Aceitar, Editar e Recusar. |
| **✓ ou ✕ com vários selecionados** | Vale para todos os fantasmas selecionados. | Aceitar um card aceita antes o que ele cita (o card pai, o estado novo). Recusar um card recusa o que depende dele. |
| **Menu do fundo do grafo** | **Aceitar todas as propostas** e **Recusar todas**, só quando há propostas. | Valem para todas as trilhas. |
| **Origem IA** | Nada na tela. O filtro das vistas tem **Origem › IA**, e a busca aceita `origem:ia`. | Fica em `.kvasir/ai/origin.yaml`. |

---

## 6. Sincronização com o Google Calendar (futuro, opcional)

> **Não entra na primeira versão** (decidido em 07/11/2026). O que entra já é o modelo de datas da seção 2.3.2, que torna esta sincronização possível depois sem mudar os dados. As regras abaixo são o plano para quando ela vier.

As datas dos cards vão para o Google Calendar, e os eventos do Google Calendar entram no app como **notas fantasmas**, para o usuário transformar em cards e aprofundar.

### 6.1 Regras

- **Saída (app → Google):** cada **Data** de card vira um evento, com os campos da tabela em 2.3.2. **Cada trilha vira um calendário próprio no Google**, com o nome e a cor da trilha, e os eventos de um card vão para o calendário da trilha dele. O id do evento fica na Data, em `.kvasir/cards/<id>`.
- **Entrada (Google → app):** os eventos dos calendários escolhidos entram como **EventoImportado**, uma nota fantasma que mora no calendário. Nada vira card sozinho: **Criar card** transforma, **×** recusa.
- **Evento que já veio do app** não volta como fantasma: o app reconhece o id e só atualiza a Data.
- **Mudou no app:** a data muda no Google na próxima sincronização.
- **Mudou no Google** um evento ligado a uma Data: a Data muda no app (decidido em 07/11/2026). A sincronização vale nas duas direções.
- **Os dois mudaram** desde a última sincronização: vale a mudança mais recente, e o app avisa no próprio evento (proposta).
- **Apagou no app:** o evento é apagado no Google.
- **Apagou no Google:** a Data **não** é apagada. Ela perde a ligação e fica marcada "removida do Google", porque o app nunca apaga dado do usuário sozinho. O usuário decide se apaga ou se manda de novo.
- **Sem internet:** tudo continua funcionando; a sincronização roda quando a conexão volta, em segundo plano, fora da thread do JavaFX.
- **Nada é regra:** um card ligado a um evento continua editável como qualquer outro, e as datas sem ligação funcionam do mesmo jeito.

### 6.2 Sequência

```mermaid
sequenceDiagram
    participant A as App (segundo plano)
    participant S as .kvasir/
    participant G as Google Calendar
    actor U as Usuário
    participant Cal as Calendário

    A->>G: pede as mudanças desde o último syncToken
    G-->>A: eventos novos, mudados e apagados
    loop cada evento
        alt mesmo UID de uma Data
            A->>S: atualiza a Data (ou marca "removida do Google")
        else recusado antes
            A->>A: ignora
        else novo
            A->>S: guarda como EventoImportado
        end
    end
    A->>G: envia as Datas que mudaram no app
    G-->>A: ids dos eventos criados
    A->>S: grava os ids nas Datas e o syncToken novo
    A->>Cal: Platform.runLater: redesenha
    Cal-->>U: fantasmas novos nos dias
    U->>Cal: Criar card numa fantasma
    Cal->>S: card novo com Data ligada ao evento
```

---

## Perguntas que a modelagem levantou

Nenhuma pergunta aberta no momento.

