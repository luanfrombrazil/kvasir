# Implementação

A ordem em que o app é construído. Cada fase só começa depois de a anterior estar aprovada.

| Fase | Entrega |
|---|---|
| **0. Base** | Branch `dev`, `.gitignore`, projeto Maven novo, JUnit |
| **1. Laboratório do grafo** | Dados de exemplo e controles para ajustar ao vivo as disposições, a física e o zoom semântico |
| **2. Núcleo** | Acervo e `.kvasir/` em YAML, modelo novo, bloqueios, ciclos, religar a cadeia. O grafo passa a usar dados reais, com explorador, criar card e conexão, e desfazer |
| **3. Notas** | Só `.tex`: editor, Tectonic embutido, PDF no papel lateral, preâmbulo comum |
| **4. Ligações** | Links e `\nota`, notas fantasmas, arquivos no grafo, mudanças por fora, estado de erro |
| **5. Módulos** | Um por vez: editor do card e propriedades, kanban, lista e filtros, calendário, flashcards e baralho, bibliografia e compor documento, SyncTeX e EPUB, runner, busca na trilha e paleta, barra de módulos e tela inicial, Biblioteca, Estante e leitor, foco, caixa de entrada, nota diária e lembretes, instalador. Versões veio depois, na branch `tools` |
| **Acabamento visual** | Quando boa parte do app já funcionar: deixar botões, barras, explorador, fontes e cores iguais à página Telas do Figma. Até lá o visual é provisório |
| **Ferramentas (branch `tools`, 17/12/2026)** | Notas `.md` com papel HTML e KaTeX, Versões com git (D-87) e servidor MCP (M-1 a M-21: propostas como cards fantasma no grafo e três prompts fixos). Estado em [estado-atual.md](estado-atual.md) |

## Branches

O trabalho das fases 0 a 4 fica em `dev`. A partir da fase 5, cada módulo sai de `dev` num branch próprio. O acabamento visual fica em `visual`, que já recebeu o kanban, o calendário, as formas dos cards (`card-shapes`), as colunas de encaixe (`colunas`) e os botões da janela (`window-icons`).

## Rodar

```
mvn javafx:run
```

Para abrir o laboratório do grafo, que continua disponível para testes:

```
mvn javafx:run -Plab
```

No laboratório: arrastar move a tela, a roda do mouse dá zoom, clique duplo no vazio cria um card solto. **Copiar valores** copia os parâmetros atuais, que viram os padrões depois de aprovados.

Para gerar imagens da tela em `target/captures/`:

```
mvn test -Dcapture=true -Dtest=ScreenshotTest
```
