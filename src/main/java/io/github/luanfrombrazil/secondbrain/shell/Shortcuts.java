package io.github.luanfrombrazil.secondbrain.shell;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Every shortcut of the app in one place (modelagem 5.10, Atalhos): each action has its keys by
 * default, the user may give it others in Configurações, and two actions with the same keys are
 * marked as a conflict. Whoever handles a key asks here whether it is the action's.
 */
public final class Shortcuts {

    /**
     * One action that has a shortcut.
     *
     * @param group the heading it is listed under in Configurações
     * @param keys  the keys it comes with, or null for none
     */
    public record Action(String id, String name, String group, KeyCombination keys) {
    }

    public static final String NEW_NOTE = "new-note";
    public static final String NEW_TRACK = "new-track";
    public static final String GO_TO_FILE = "go-to-file";
    public static final String COMMANDS = "commands";
    public static final String FIND = "find";
    public static final String UNDO = "undo";
    public static final String REDO = "redo";
    public static final String OPEN_CARD = "open-card";
    public static final String CLOSE_EDITOR = "close-editor";
    public static final String DELETE = "delete";
    public static final String COMPILE = "compile";
    public static final String REFORMAT = "reformat";
    public static final String OPEN_NOTE = "open-note";
    public static final String RENAME = "rename";
    public static final String DUPLICATE = "duplicate";
    public static final String CUT = "cut";
    public static final String COPY = "copy";
    public static final String PASTE = "paste";
    public static final String SHOW_IN_FOLDER = "show-in-folder";
    public static final String COPY_PATH = "copy-path";
    public static final String CONTEXT_MENU = "context-menu";
    public static final String SELECT_ALL = "select-all";
    public static final String LEVEL_UP = "level-up";
    public static final String FIT = "fit";
    public static final String BOLD = "bold";
    public static final String ITALIC = "italic";
    /** Registered in Windows itself, so it works in any program (desk.WindowsKeys). */
    public static final String CAPTURE = "capture";
    public static final String CLOSE_TAB = "close-tab";
    public static final String REOPEN_TAB = "reopen-tab";

    /** The shortcut of a module of the bar: this and its id. */
    public static final String MODULE = "module.";

    private static final String GENERAL = "Geral";
    private static final String MODULES = "Módulos";
    private static final String NOTE = "Nota";
    private static final String CARDS = "Cards";
    private static final String GRAPH = "Grafo";

    private static final Map<String, Action> ACTIONS = new LinkedHashMap<>();
    private static final Map<String, KeyCombination> CHOSEN = new HashMap<>();
    /** An action the user left without keys. */
    private static final KeyCombination NONE = KeyCombination.NO_MATCH;
    private static final List<Runnable> LISTENERS = new ArrayList<>();

    static {
        define(NEW_NOTE, "Nova nota (nos Flashcards, novo flashcard)", GENERAL, ctrl(KeyCode.N));
        define(NEW_TRACK, "Nova trilha", GENERAL, ctrlShift(KeyCode.N));
        define(GO_TO_FILE, "Ir para arquivo", GENERAL, ctrl(KeyCode.SPACE));
        define(COMMANDS, "Paleta de comandos", GENERAL, ctrl(KeyCode.P));
        define(FIND, "Buscar", GENERAL, ctrl(KeyCode.F));
        define(UNDO, "Desfazer", GENERAL, ctrl(KeyCode.Z));
        define(REDO, "Refazer", GENERAL, ctrl(KeyCode.Y));
        define(OPEN_CARD, "Abrir o card selecionado", GENERAL, new KeyCodeCombination(KeyCode.ENTER));
        define(CLOSE_EDITOR, "Fechar o editor do card", GENERAL, new KeyCodeCombination(KeyCode.ESCAPE));
        define(DELETE, "Excluir", GENERAL, new KeyCodeCombination(KeyCode.DELETE));
        define(CLOSE_TAB, "Fechar aba", GENERAL, ctrl(KeyCode.W));
        define(REOPEN_TAB, "Reabrir aba fechada", GENERAL, ctrlShift(KeyCode.T));
        define(CAPTURE, "Caixa de entrada, em qualquer programa", GENERAL,
                new KeyCodeCombination(KeyCode.SPACE, KeyCombination.CONTROL_DOWN, KeyCombination.ALT_DOWN));
        define(OPEN_NOTE, "Abrir a nota do card", CARDS, ctrl(KeyCode.ENTER));
        define(RENAME, "Renomear", CARDS, new KeyCodeCombination(KeyCode.F2));
        define(DUPLICATE, "Duplicar", CARDS, ctrl(KeyCode.D));
        define(CUT, "Recortar", CARDS, ctrl(KeyCode.X));
        define(COPY, "Copiar", CARDS, ctrl(KeyCode.C));
        define(PASTE, "Colar", CARDS, ctrl(KeyCode.V));
        define(SHOW_IN_FOLDER, "Mostrar na pasta do Windows", CARDS,
                new KeyCodeCombination(KeyCode.R, KeyCombination.SHIFT_DOWN, KeyCombination.ALT_DOWN));
        define(COPY_PATH, "Copiar caminho", CARDS,
                new KeyCodeCombination(KeyCode.C, KeyCombination.SHIFT_DOWN, KeyCombination.ALT_DOWN));
        define(CONTEXT_MENU, "Menu do item selecionado", CARDS, new KeyCodeCombination(KeyCode.F10, KeyCombination.SHIFT_DOWN));
        define(SELECT_ALL, "Selecionar tudo", GRAPH, ctrl(KeyCode.A));
        define(LEVEL_UP, "Voltar ao nível de cima", GRAPH, new KeyCodeCombination(KeyCode.LEFT, KeyCombination.ALT_DOWN));
        define(FIT, "Ajustar à tela", GRAPH, ctrl(KeyCode.DIGIT0));
        define(MODULE + "explorer", "Explorador", MODULES, ctrlShift(KeyCode.E));
        define(MODULE + "graph", "Grafo", MODULES, ctrlShift(KeyCode.G));
        define(MODULE + "kanban", "Kanban", MODULES, ctrlShift(KeyCode.K));
        define(MODULE + "list", "Lista", MODULES, ctrlShift(KeyCode.I));
        define(MODULE + "calendar", "Calendário", MODULES, ctrlShift(KeyCode.C));
        define(MODULE + "shelf", "Estante", MODULES, ctrlShift(KeyCode.L));
        define(MODULE + "deck", "Flashcards", MODULES, ctrlShift(KeyCode.B));
        define(COMPILE, "Compilar a nota", NOTE, ctrl(KeyCode.S));
        define(REFORMAT, "Indentar a nota inteira", NOTE, ctrlShift(KeyCode.F));
        define(BOLD, "Negrito", NOTE, ctrl(KeyCode.B));
        define(ITALIC, "Itálico", NOTE, ctrl(KeyCode.I));
    }

    private Shortcuts() {
    }

    public static KeyCombination ctrl(KeyCode code) {
        return new KeyCodeCombination(code, KeyCombination.SHORTCUT_DOWN);
    }

    public static KeyCombination ctrlShift(KeyCode code) {
        return new KeyCodeCombination(code, KeyCombination.SHORTCUT_DOWN, KeyCombination.SHIFT_DOWN);
    }

    /** Adds an action, or keeps the one already there with that id. */
    public static synchronized Action define(String id, String name, String group, KeyCombination keys) {
        return ACTIONS.computeIfAbsent(id, key -> new Action(id, name, group, keys));
    }

    /** The actions in the order they are listed. */
    public static synchronized List<Action> actions() {
        return List.copyOf(ACTIONS.values());
    }

    /** The keys of the action now, or null when it has none. */
    public static synchronized KeyCombination of(String id) {
        KeyCombination keys = CHOSEN.containsKey(id) ? CHOSEN.get(id) : ACTIONS.containsKey(id) ? ACTIONS.get(id).keys() : null;
        return keys == NONE ? null : keys;
    }

    /** Whether the key pressed is the action's. */
    public static boolean matches(String id, KeyEvent event) {
        KeyCombination keys = of(id);
        return keys != null && keys.match(event);
    }

    /** "Ctrl Shift E": the keys with spaces, as written everywhere in the screens; empty without keys. */
    public static String text(String id) {
        return text(of(id));
    }

    public static String text(KeyCombination keys) {
        return keys == null ? "" : keys.getDisplayText().replace('+', ' ');
    }

    /** Gives the action other keys; null leaves it without any. */
    public static void set(String id, KeyCombination keys) {
        synchronized (Shortcuts.class) {
            Action action = ACTIONS.get(id);
            KeyCombination value = keys == null ? NONE : keys;
            if (action != null && value.equals(action.keys() == null ? NONE : action.keys())) {
                CHOSEN.remove(id);
            } else {
                CHOSEN.put(id, value);
            }
        }
        changed();
    }

    /** Back to the keys it came with. */
    public static void reset(String id) {
        synchronized (Shortcuts.class) {
            CHOSEN.remove(id);
        }
        changed();
    }

    public static void resetAll() {
        synchronized (Shortcuts.class) {
            CHOSEN.clear();
        }
        changed();
    }

    /** Whether the action has keys other than the ones it came with. */
    public static synchronized boolean changedByUser(String id) {
        return CHOSEN.containsKey(id);
    }

    /** The actions whose keys some other action also has. */
    public static synchronized Set<String> conflicts() {
        Map<String, List<String>> byKeys = new HashMap<>();
        for (String id : ACTIONS.keySet()) {
            KeyCombination keys = of(id);
            if (keys != null) {
                byKeys.computeIfAbsent(keys.getName(), k -> new ArrayList<>()).add(id);
            }
        }
        Set<String> conflicts = new LinkedHashSet<>();
        byKeys.values().stream().filter(ids -> ids.size() > 1).forEach(conflicts::addAll);
        return conflicts;
    }

    /** The other actions that have these keys. */
    public static synchronized List<String> using(KeyCombination keys, String except) {
        if (keys == null) {
            return List.of();
        }
        return ACTIONS.keySet().stream().filter(id -> !id.equals(except))
                .filter(id -> of(id) != null && of(id).getName().equals(keys.getName())).toList();
    }

    /** The choices of the user, to keep in the settings: the action's id and its keys, empty for none. */
    public static synchronized Map<String, Object> toData() {
        Map<String, Object> data = new LinkedHashMap<>();
        CHOSEN.forEach((id, keys) -> data.put(id, keys == NONE ? "" : keys.getName()));
        return data;
    }

    /** Reads the choices kept in the settings; a value that is not a shortcut is left out. */
    public static void load(Map<?, ?> data) {
        synchronized (Shortcuts.class) {
            CHOSEN.clear();
            if (data != null) {
                data.forEach((id, value) -> {
                    if (id instanceof String key && value instanceof String text) {
                        try {
                            CHOSEN.put(key, text.isBlank() ? NONE : KeyCombination.valueOf(text));
                        } catch (IllegalArgumentException wrong) {
                            // a shortcut that cannot be read keeps the one it came with
                        }
                    }
                });
            }
        }
        changed();
    }

    /** Called after any change, such as to write the new keys on the module bar. */
    public static void addListener(Runnable listener) {
        synchronized (LISTENERS) {
            LISTENERS.add(listener);
        }
    }

    public static void removeListener(Runnable listener) {
        synchronized (LISTENERS) {
            LISTENERS.remove(listener);
        }
    }

    private static void changed() {
        List<Runnable> copy;
        synchronized (LISTENERS) {
            copy = List.copyOf(LISTENERS);
        }
        copy.forEach(Runnable::run);
    }

    /**
     * The keys of a key pressed, as a shortcut: the modifiers held and the key. Null for a modifier
     * alone, which is not a shortcut yet.
     */
    public static KeyCombination fromEvent(KeyEvent event) {
        KeyCode code = event.getCode();
        if (code == null || code.isModifierKey() || code == KeyCode.UNDEFINED) {
            return null;
        }
        List<KeyCombination.Modifier> modifiers = new ArrayList<>();
        if (event.isShortcutDown()) {
            modifiers.add(KeyCombination.SHORTCUT_DOWN);
        }
        if (event.isShiftDown()) {
            modifiers.add(KeyCombination.SHIFT_DOWN);
        }
        if (event.isAltDown()) {
            modifiers.add(KeyCombination.ALT_DOWN);
        }
        return new KeyCodeCombination(code, modifiers.toArray(KeyCombination.Modifier[]::new));
    }
}
