package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.config.UserConfig;
import io.github.luanfrombrazil.kvasir.deck.Deck;
import io.github.luanfrombrazil.kvasir.mcp.Draft;
import io.github.luanfrombrazil.kvasir.mcp.DraftApplier;
import io.github.luanfrombrazil.kvasir.mcp.McpConnect;
import io.github.luanfrombrazil.kvasir.mcp.McpServer;
import io.github.luanfrombrazil.kvasir.mcp.McpTools;
import io.github.luanfrombrazil.kvasir.mcp.VaultAccess;
import io.github.luanfrombrazil.kvasir.ui.AppDialog;
import io.github.luanfrombrazil.kvasir.vault.Vault;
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
import java.util.Objects;
import java.util.concurrent.Executor;

/**
 * The AI in the app (M-1 to M-12): the MCP server, which lives while the app is open and the
 * switch of Configurações is on; what the AI proposed, which the graph draws as teal ghosts to
 * accept or refuse (M-15 to M-21); and the page IA (MCP) of Configurações, with the token and
 * the buttons Conectar.
 */
final class AiBridge {

    /** What the app gives the AI and what it does after the user accepts. */
    interface Host extends DraftApplier.Decks {
        Path libraryFolder();

        List<io.github.luanfrombrazil.kvasir.library.LibraryItem> libraryItems();

        Map<String, Object> reading();

        /** The editor of the track, the one whose undo the user's own edits go to. */
        LevelEditor editorFor(io.github.luanfrombrazil.kvasir.track.Track track) throws IOException;

        /** Before accepted changes delete these cards; false keeps them all, as when the open note of one could not be saved. */
        boolean mayDelete(List<String> cardIds);

        /** An accepted change edited these tracks, or the decks: the app shows them again. */
        void tracksChanged(java.util.Set<String> trackIds, boolean decks);

        /** Accepted cards with videos or a repository to fetch; the Vídeos named take their video's title. */
        void mediaAdded(java.util.Set<String> cardIds, java.util.Set<String> videoTitles);

        void problem(String text);

        Window window();
    }

    private final Vault vault;
    private final Host host;
    private final Executor app;
    /** Called when the proposals change: the graph and the deck page draw them again. */
    private Runnable proposalsChanged = () -> {
    };
    private VaultAccess access;
    private McpServer server;
    private String failure;
    /** Called when the server starts or stops: the robot on the bar pulses while it runs. */
    private Runnable runningChanged = () -> {
    };

    AiBridge(Vault vault, Host host, Executor app) {
        this.vault = vault;
        this.host = host;
        this.app = app;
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
                public List<io.github.luanfrombrazil.kvasir.library.LibraryItem> libraryItems() {
                    return host.libraryItems();
                }

                @Override
                public Map<String, Object> reading() {
                    return host.reading();
                }

                @Override
                public void draftChanged() {
                    proposalsChanged.run();
                }
            }, app);
        } catch (IOException e) {
            host.problem("Não deu para ler as propostas da IA: " + e.getMessage());
        }
    }

    void onRunningChanged(Runnable listener) {
        runningChanged = listener;
        listener.run();
    }

    void onProposalsChanged(Runnable listener) {
        proposalsChanged = listener;
    }

    /** What the AI proposed and waits for the user (M-15). */
    Draft draft() {
        return access == null ? new Draft() : access.currentDraft();
    }

    /** The check of one or more proposals (M-16, M-20), in the order the AI made them. */
    void accept(List<String> changeIds) {
        List<Draft.Change> chosen = draft().changes().stream().filter(change -> changeIds.contains(change.id())).toList();
        if (host.mayDelete(cardsDeleted(chosen))) {
            List<String> ordered = chosen.stream().map(Draft.Change::id).toList();
            act(applier -> applier.accept(access.currentDraft(), ordered));
        }
    }

    private static List<String> cardsDeleted(List<Draft.Change> changes) {
        return changes.stream().filter(change -> change.kind() == Draft.Kind.DELETE_CARD)
                .map(change -> change.text("card")).filter(Objects::nonNull).toList();
    }

    /** The X of one or more proposals, and those that depend on them. */
    void refuse(List<String> changeIds) {
        changeIds.forEach(id -> access.currentDraft().remove(id));
        saved();
    }

    /** Aceitar todas as propostas, on the menu of the graph's empty space (M-20). */
    void acceptAll() {
        if (host.mayDelete(cardsDeleted(draft().changes()))) {
            act(applier -> applier.acceptAll(access.currentDraft()));
        }
    }

    /** Recusar todas. */
    void refuseAll() {
        access.currentDraft().clear();
        saved();
    }

    /** The check of one proposed flashcard on the page of its deck (M-21). */
    void acceptFlashcard(String changeId, int index) {
        act(applier -> applier.acceptFlashcard(access.currentDraft(), changeId, index));
    }

    void refuseFlashcard(String changeId, int index) {
        DraftApplier.refuseFlashcard(access.currentDraft(), changeId, index);
        saved();
    }

    /** A double click on a ghost: what may change before accepting (M-16). */
    void edit(String changeId) {
        Draft.Change change = draft().find(changeId);
        if (change != null && !DraftApplier.editable(change).isEmpty()) {
            edit(change);
        }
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
            outcome = accepting.run(new DraftApplier(vault, host, host::editorFor));
        } catch (IOException | RuntimeException e) {
            host.problem("Não deu para aceitar: " + e.getMessage());
            saved();
            return;
        }
        saved();
        host.tracksChanged(outcome.tracks(), outcome.decks());
        if (!outcome.media().isEmpty()) {
            host.mediaAdded(outcome.media(), outcome.videoTitles());
        }
        if (!outcome.problems().isEmpty()) {
            host.problem(String.join("\n", outcome.problems()));
        }
    }

    private void saved() {
        try {
            access.saveDraft();
        } catch (IOException e) {
            host.problem("Não deu para guardar as propostas: " + e.getMessage());
        }
        showDraft();
    }

    private void showDraft() {
        proposalsChanged.run();
    }

    /** Editar: the fields the user may change before accepting (M-8, M-16). */
    private void edit(Draft.Change change) {
        Map<String, String> fields = DraftApplier.editable(change);
        AppDialog dialog = new AppDialog(host.window(), change.describe());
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
            McpServer started = new McpServer(new McpTools(access, texts()), UserConfig.mcpToken(), version());
            started.start(UserConfig.mcpPort());
            server = started;
            failure = null;
        } catch (IOException e) {
            failure = "Não deu para abrir a porta " + UserConfig.mcpPort() + ": " + e.getMessage();
            host.problem(failure);
        }
        runningChanged.run();
    }

    /** What the AI reads, as the user left it in user.yaml: read again at each request. */
    static io.github.luanfrombrazil.kvasir.mcp.McpTexts texts() {
        return new io.github.luanfrombrazil.kvasir.mcp.McpTexts(new io.github.luanfrombrazil.kvasir.mcp.McpTexts.Store() {
            @Override
            public Map<String, Object> read() {
                return UserConfig.mcpTexts();
            }

            @Override
            public void write(Map<String, Object> data) {
                try {
                    UserConfig.setMcpTexts(data);
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }
        });
    }

    void stop() {
        if (server != null) {
            server.close();
            server = null;
            runningChanged.run();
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
     * Code and Claude Desktop. Which tracks the AI sees is chosen on each track (Disponível para agentes).
     */
    Node page(Path home) {
        Label state = new Label();
        state.getStyleClass().add("settings-path");
        CheckBox on = new CheckBox();
        on.setSelected(UserConfig.mcpOn());
        Runnable showState = () -> state.setText(state());
        on.setOnAction(e -> {
            turn(on.isSelected());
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
        connected.setWrapText(true);
        HBox connect = new HBox(8);
        connect.setAlignment(Pos.CENTER_RIGHT);
        // Each client: the button while it does not know the server, "Claude Code ✓" once it does.
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> connect.getChildren().setAll(
                client("Claude Code", McpConnect.connected(McpConnect.claudeCodeFile(home)), () -> {
                    connected.setText(connect(home, true, false));
                    on.setSelected(UserConfig.mcpOn());
                    showState.run();
                    fill[0].run();
                }),
                client("Claude Desktop", McpConnect.connected(McpConnect.claudeDesktopFile()), () -> {
                    connected.setText(connect(home, false, true));
                    on.setSelected(UserConfig.mcpOn());
                    showState.run();
                    fill[0].run();
                }));
        fill[0].run();

        return new VBox(0, SettingsPages.row("Servidor MCP", new HBox(8, state, on)),
                SettingsPages.row("Porta", port), SettingsPages.row("Token", tokenRow),
                SettingsPages.row("Conectar", connect), SettingsPages.row("", connected),
                new McpTextsPage(texts()).build());
    }

    /** The line under the switch: where the server listens, why it could not, or Desligado. */
    String state() {
        return running() ? "Ligado em " + url() : failure != null ? failure : "Desligado";
    }

    /** The switch of the server, kept for the next time the app opens. */
    void turn(boolean on) {
        try {
            UserConfig.setMcpOn(on);
        } catch (IOException failed) {
            host.problem("Não deu para guardar: " + failed.getMessage());
        }
        if (on) {
            start();
        } else {
            stop();
        }
    }

    /** "Claude Code ✓" when it knows the server, or the button that connects it. */
    private static Node client(String name, boolean known, Runnable connect) {
        if (known) {
            Label done = new Label(name + " ✓");
            done.getStyleClass().add("settings-connected");
            return done;
        }
        Button button = new Button("Conectar ao " + name);
        button.setOnAction(e -> connect.run());
        return button;
    }

    /** Which of Claude Code and Claude Desktop know the server. */
    String connected(Path home) {
        return (McpConnect.connected(McpConnect.claudeCodeFile(home)) ? "Claude Code ✓" : "Claude Code —") + "   "
                + (McpConnect.connected(McpConnect.claudeDesktopFile()) ? "Claude Desktop ✓" : "Claude Desktop —");
    }

    /**
     * Conectar, of Configurações and of the robot's menu: turns the server on (a client connected
     * to a server that is off finds nothing), writes it into Claude Code and Claude Desktop, and
     * says what happened, or what is still to do, in one line.
     */
    String connect(Path home, boolean code, boolean desktop) {
        if (!running()) {
            turn(true);
        }
        List<String> said = new java.util.ArrayList<>();
        if (code) {
            said.add(write("Claude Code", () -> McpConnect.connectClaudeCode(McpConnect.claudeCodeFile(home), url(),
                    UserConfig.mcpToken()), "abra uma nova sessão"));
        }
        if (desktop) {
            said.add(McpConnect.hasNpx()
                    ? write("Claude Desktop", () -> McpConnect.connectClaudeDesktop(McpConnect.claudeDesktopFile(), url(),
                    UserConfig.mcpToken()), "reinicie o app")
                    : "Claude Desktop precisa do Node.js (npx)");
        }
        if (!running()) {
            said.add(failure != null ? failure : "servidor desligado");
        }
        return String.join("   ", said);
    }

    private String write(String client, Writing writing, String next) {
        try {
            writing.run();
            return client + " ✓ " + next;
        } catch (IOException e) {
            return client + ": " + e.getMessage();
        }
    }

    private interface Writing {
        void run() throws IOException;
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
