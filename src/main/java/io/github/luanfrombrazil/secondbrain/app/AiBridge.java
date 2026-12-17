package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.config.UserConfig;
import io.github.luanfrombrazil.secondbrain.deck.Deck;
import io.github.luanfrombrazil.secondbrain.mcp.Draft;
import io.github.luanfrombrazil.secondbrain.mcp.DraftApplier;
import io.github.luanfrombrazil.secondbrain.mcp.McpConnect;
import io.github.luanfrombrazil.secondbrain.mcp.McpServer;
import io.github.luanfrombrazil.secondbrain.mcp.McpTools;
import io.github.luanfrombrazil.secondbrain.mcp.VaultAccess;
import io.github.luanfrombrazil.secondbrain.ui.AppDialog;
import io.github.luanfrombrazil.secondbrain.vault.Vault;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

/**
 * The AI in the app (M-1 to M-12): the MCP server, which lives while the app is open and the
 * switch of Configurações is on; the draft of what the AI proposed, with its bar over the graph;
 * and the page IA (MCP) of Configurações, with the token and the buttons Conectar.
 */
final class AiBridge {

    /** What the app gives the AI and what it does after the user accepts. */
    interface Host extends DraftApplier.Decks {
        Path libraryFolder();

        List<io.github.luanfrombrazil.secondbrain.library.LibraryItem> libraryItems();

        Map<String, Object> reading();

        /** The tracks changed on disk by an accepted change: the app reads them again. */
        void tracksChanged(java.util.Set<String> trackIds, boolean decks);

        void problem(String text);

        Window window();
    }

    private final Vault vault;
    private final Host host;
    private final Executor app;
    private final DraftBar bar;
    private VaultAccess access;
    private McpServer server;
    private String failure;

    AiBridge(Vault vault, Host host, Executor app) {
        this.vault = vault;
        this.host = host;
        this.app = app;
        this.bar = new DraftBar(new DraftBar.Host() {
            @Override
            public void acceptAll() {
                act(applier -> applier.acceptAll(access.currentDraft()));
            }

            @Override
            public void refuseAll() {
                access.currentDraft().clear();
                saved();
            }

            @Override
            public void accept(String changeId) {
                act(applier -> applier.accept(access.currentDraft(), changeId));
            }

            @Override
            public void refuse(String changeId) {
                access.currentDraft().remove(changeId);
                saved();
            }

            @Override
            public void edit(Draft.Change change) {
                AiBridge.this.edit(change);
            }
        });
        try {
            access = new VaultAccess(vault, new VaultAccess.Host() {
                @Override
                public List<Deck> decks() {
                    return host.all();
                }

                @Override
                public Path libraryFolder() {
                    return host.libraryFolder();
                }

                @Override
                public List<io.github.luanfrombrazil.secondbrain.library.LibraryItem> libraryItems() {
                    return host.libraryItems();
                }

                @Override
                public Map<String, Object> reading() {
                    return host.reading();
                }

                @Override
                public void draftChanged() {
                    showDraft();
                }
            }, app);
        } catch (IOException e) {
            host.problem("Não deu para ler o rascunho da IA: " + e.getMessage());
        }
        showDraft();
    }

    /** The bar of the draft, to put over the graph. */
    DraftBar bar() {
        return bar;
    }

    VaultAccess access() {
        return access;
    }

    private interface Accepting {
        DraftApplier.Outcome run(DraftApplier applier) throws IOException;
    }

    private void act(Accepting accepting) {
        DraftApplier.Outcome outcome;
        try {
            outcome = accepting.run(new DraftApplier(vault, host));
        } catch (IOException | RuntimeException e) {
            host.problem("Não deu para aceitar: " + e.getMessage());
            saved();
            return;
        }
        saved();
        host.tracksChanged(outcome.tracks(), outcome.decks());
        if (!outcome.problems().isEmpty()) {
            host.problem(String.join("\n", outcome.problems()));
        }
    }

    private void saved() {
        try {
            access.saveDraft();
        } catch (IOException e) {
            host.problem("Não deu para guardar o rascunho: " + e.getMessage());
        }
        showDraft();
    }

    private void showDraft() {
        bar.show(access == null ? List.of() : access.currentDraft().changes());
    }

    /** Editar: the fields the user may change before accepting (M-8). */
    private void edit(Draft.Change change) {
        Map<String, String> fields = DraftApplier.editable(change);
        AppDialog dialog = new AppDialog(host.window(), "Editar: " + change.describe());
        VBox content = new VBox(8);
        Map<String, TextInputControl> inputs = new LinkedHashMap<>();
        fields.forEach((key, label) -> {
            Object value = change.fields().get(key);
            TextInputControl input = key.equals("note") || key.equals("text") ? new TextArea() : new TextField();
            input.setText(value == null ? "" : String.valueOf(value));
            if (input instanceof TextArea area) {
                area.setPrefRowCount(16);
                area.setPrefColumnCount(60);
                area.getStyleClass().add("tex-code");
            }
            inputs.put(key, input);
            content.getChildren().addAll(new Label(label), input);
        });
        dialog.content(content);
        dialog.cancel();
        dialog.button("save", "Guardar", AppDialog.Kind.PRIMARY);
        if (!dialog.showAndWait().orElse("").equals("save")) {
            return;
        }
        Draft.Change edited = change;
        for (Map.Entry<String, TextInputControl> entry : inputs.entrySet()) {
            String text = entry.getValue().getText();
            edited = edited.with(entry.getKey(), text == null || text.isBlank() ? null : text);
        }
        access.currentDraft().replace(edited);
        saved();
    }

    // The server

    /** Starts the server when the switch is on; called once the app is open. */
    void startIfOn() {
        if (UserConfig.mcpOn()) {
            start();
        }
    }

    boolean running() {
        return server != null;
    }

    /** Why the server could not start, or null. */
    String failure() {
        return failure;
    }

    void start() {
        stop();
        if (access == null) {
            return;
        }
        try {
            McpServer started = new McpServer(new McpTools(access), UserConfig.mcpToken(), version());
            started.start(UserConfig.mcpPort());
            server = started;
            failure = null;
        } catch (IOException e) {
            failure = "Não deu para abrir a porta " + UserConfig.mcpPort() + ": " + e.getMessage();
            host.problem(failure);
        }
    }

    void stop() {
        if (server != null) {
            server.close();
            server = null;
        }
    }

    String url() {
        return "http://127.0.0.1:" + UserConfig.mcpPort() + McpServer.PATH;
    }

    private static String version() {
        String version = AiBridge.class.getPackage().getImplementationVersion();
        return version == null ? "dev" : version;
    }

    // Configurações › IA (MCP)

    /**
     * The switch, the address, the token (to show, copy and make again) and Conectar for Claude
     * Code and Claude Desktop. Which tracks the AI sees is chosen on each track (IA pode ver).
     */
    Node page(Path home) {
        Label state = new Label();
        state.getStyleClass().add("settings-path");
        CheckBox on = new CheckBox();
        on.setSelected(UserConfig.mcpOn());
        Runnable showState = () -> state.setText(running() ? "Ligado em " + url()
                : failure != null ? failure : "Desligado");
        on.setOnAction(e -> {
            try {
                UserConfig.setMcpOn(on.isSelected());
            } catch (IOException failed) {
                host.problem("Não deu para guardar: " + failed.getMessage());
            }
            if (on.isSelected()) {
                start();
            } else {
                stop();
            }
            showState.run();
        });
        showState.run();

        TextField port = new TextField(Integer.toString(UserConfig.mcpPort()));
        port.setPrefColumnCount(6);
        Runnable keepPort = () -> {
            try {
                int chosen = Integer.parseInt(port.getText().strip());
                if (chosen != UserConfig.mcpPort() && chosen > 1024 && chosen < 65536) {
                    UserConfig.setMcpPort(chosen);
                    if (running()) {
                        start();
                    }
                    showState.run();
                }
            } catch (NumberFormatException | IOException failed) {
                port.setText(Integer.toString(UserConfig.mcpPort()));
            }
        };
        port.setOnAction(e -> keepPort.run());
        port.focusedProperty().addListener((o, was, focused) -> {
            if (!focused) {
                keepPort.run();
            }
        });

        Label token = new Label("••••••••••••");
        token.getStyleClass().add("settings-path");
        Button show = new Button("Mostrar");
        show.setOnAction(e -> {
            try {
                token.setText(UserConfig.mcpToken());
            } catch (IOException failed) {
                token.setText("Não deu para ler");
            }
        });
        Button copy = new Button("Copiar");
        copy.setOnAction(e -> {
            try {
                MainView.copyText(UserConfig.mcpToken());
            } catch (IOException failed) {
                host.problem(failed.getMessage());
            }
        });
        Button renew = new Button("Gerar outro");
        renew.setOnAction(e -> {
            try {
                token.setText(UserConfig.newMcpToken());
                if (running()) {
                    start();
                }
            } catch (IOException failed) {
                host.problem(failed.getMessage());
            }
        });
        HBox tokenRow = new HBox(8, token, show, copy, renew);
        tokenRow.setAlignment(Pos.CENTER_RIGHT);

        Label connected = new Label();
        connected.getStyleClass().add("settings-path");
        Path code = McpConnect.claudeCodeFile(home);
        Path desktop = McpConnect.claudeDesktopFile();
        Runnable showConnected = () -> connected.setText(
                (McpConnect.connected(code) ? "Claude Code ✓" : "Claude Code —") + "   "
                        + (McpConnect.connected(desktop) ? "Claude Desktop ✓" : "Claude Desktop —"));
        showConnected.run();
        Button connectCode = new Button("Conectar ao Claude Code");
        connectCode.setOnAction(e -> connect(() -> McpConnect.connectClaudeCode(code, url(), UserConfig.mcpToken()), showConnected));
        Button connectDesktop = new Button("Conectar ao Claude Desktop");
        connectDesktop.setOnAction(e -> connect(() -> McpConnect.connectClaudeDesktop(desktop, url(), UserConfig.mcpToken()), showConnected));
        HBox connect = new HBox(8, connectCode, connectDesktop);
        connect.setAlignment(Pos.CENTER_RIGHT);

        Label note = new Label("A IA só vê as trilhas com “IA pode ver” ligado (no menu da trilha) e a Biblioteca, só para ler. "
                + "Tudo o que ela propõe fica no rascunho, numa barra sobre o grafo, até você aceitar ou recusar. "
                + "O Claude Desktop precisa do Node.js (npx) para chegar ao app; reinicie-o depois de conectar.");
        note.setWrapText(true);
        note.getStyleClass().add("label-text");
        return new VBox(0, SettingsPages.row("Servidor MCP", new HBox(8, state, on)),
                SettingsPages.row("Porta", port), SettingsPages.row("Token", tokenRow),
                SettingsPages.row("Conectar", connect), SettingsPages.row("", connected), note);
    }

    private interface Writing {
        void run() throws IOException;
    }

    private void connect(Writing writing, Runnable after) {
        try {
            writing.run();
        } catch (IOException e) {
            host.problem("Não deu para conectar: " + e.getMessage());
        }
        after.run();
    }

    /** Runs on the app's thread, for the server's requests. */
    static Executor fxExecutor() {
        return command -> {
            if (Platform.isFxApplicationThread()) {
                command.run();
            } else {
                Platform.runLater(command);
            }
        };
    }
}
