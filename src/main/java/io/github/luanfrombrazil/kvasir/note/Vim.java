package io.github.luanfrombrazil.kvasir.note;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Vim mode of the note editor (modelagem 5.9, D-108). It only knows the text and the caret
 * through a {@link Host}, so it works the same on any editor and in the tests. Keys come one at
 * a time: a character as itself, and {@code <Esc>}, {@code <CR>}, {@code <BS>} and {@code <C-r>}.
 * In the insert mode the keys belong to the editor, with its autocomplete and smart Enter; the
 * engine only takes note of them, for {@code .}, and waits for Esc.
 */
public final class Vim {

    public enum Mode { NORMAL, INSERT, VISUAL, VISUAL_LINE, COMMAND }

    /** What the engine changes. */
    public interface Host {
        String text();

        int caret();

        void moveTo(int position);

        /** Selects from anchor to caret, the caret where the second one is. */
        void select(int anchor, int caret);

        void replace(int start, int end, String text);

        void undo();

        void redo();

        /** The next change is a step of its own for undo. */
        void breakUndo();

        String clipboard();

        void setClipboard(String text);

        /** {@code w}, {@code q}, {@code wq}: what is typed after {@code :}. */
        void command(String command);

        /** The mode changed, or what is being typed: for the status bar. */
        void shown(Mode mode, String text);
    }

    private static final String INDENT = "  ";

    private record Register(String text, boolean lines) {
    }

    private enum Kind { EXCLUSIVE, INCLUSIVE, LINES }

    /** Where a motion goes; null target when it cannot. */
    private record Motion(int target, Kind kind) {
    }

    /** Not enough keys yet. */
    private static final Object WAIT = new Object();
    /** Keys that make no command. */
    private static final Object FAIL = new Object();

    private final Host host;
    private Mode mode = Mode.NORMAL;
    private final List<String> pending = new ArrayList<>();
    private final Map<Character, Register> registers = new HashMap<>();
    private int anchor;
    /** The caret of the visual mode. */
    private int head;
    private int column = -1;
    private char lastFind;
    private String lastFindKind;
    private String search = "";
    private boolean searchBack;
    private final StringBuilder typing = new StringBuilder();
    private char prompt;

    /** The keys of the change being made, and of the last one, for {@code .}. */
    private List<String> recording;
    private List<String> lastChange = List.of();
    private boolean repeating;
    private boolean changed;

    public Vim(Host host) {
        this.host = host;
    }

    public Mode mode() {
        return mode;
    }

    /** Back to the normal mode, as when the editor opens. */
    public void reset() {
        pending.clear();
        typing.setLength(0);
        setMode(Mode.NORMAL);
        host.moveTo(clampNormal(host.caret()));
    }

    /**
     * One key.
     *
     * @return whether the engine took it; in the insert mode only Esc is taken
     */
    public boolean key(String key) {
        if (recording != null && !repeating) {
            recording.add(key);
        }
        return switch (mode) {
            case INSERT -> insertKey(key);
            case COMMAND -> commandKey(key);
            case VISUAL, VISUAL_LINE -> visualKey(key);
            case NORMAL -> normalKey(key);
        };
    }

    // Insert

    private boolean insertKey(String key) {
        if ("<Esc>".equals(key)) {
            host.breakUndo();
            if (recording != null && !repeating) {
                lastChange = List.copyOf(recording);
                recording = null;
            }
            int caret = host.caret();
            setMode(Mode.NORMAL);
            String text = host.text();
            host.moveTo(clampNormal(caret > lineStart(text, caret) ? caret - 1 : caret));
            return true;
        }
        if (repeating) {
            int caret = host.caret();
            switch (key) {
                case "<CR>" -> host.replace(caret, caret, "\n" + indentOf(host.text(), caret));
                case "<BS>" -> {
                    if (caret > 0) {
                        host.replace(caret - 1, caret, "");
                    }
                }
                default -> {
                    if (key.length() == 1) {
                        host.replace(caret, caret, key);
                    }
                }
            }
        }
        return false;
    }

    // Command line: ":" and the searches "/" and "?"

    private boolean commandKey(String key) {
        switch (key) {
            case "<Esc>" -> {
                typing.setLength(0);
                setMode(Mode.NORMAL);
            }
            case "<BS>" -> {
                if (typing.isEmpty()) {
                    setMode(Mode.NORMAL);
                } else {
                    typing.setLength(typing.length() - 1);
                    show();
                }
            }
            case "<CR>" -> {
                String typed = typing.toString();
                typing.setLength(0);
                setMode(Mode.NORMAL);
                if (prompt == ':') {
                    runCommand(typed.strip());
                } else {
                    if (!typed.isEmpty()) {
                        search = typed;
                    }
                    searchBack = prompt == '?';
                    Integer found = find(host.text(), host.caret(), searchBack, 1);
                    if (found != null) {
                        host.moveTo(found);
                    }
                }
            }
            default -> {
                if (key.length() == 1) {
                    typing.append(key);
                    show();
                }
            }
        }
        return true;
    }

    private void runCommand(String typed) {
        if (typed.matches("\\d+")) {
            String text = host.text();
            host.moveTo(firstNonBlank(text, lineStartOf(text, Integer.parseInt(typed) - 1)));
        } else if (!typed.isEmpty()) {
            host.command(typed);
        }
    }

    // Normal

    private boolean normalKey(String key) {
        if (pending.isEmpty() && key.equals(".")) {
            recording = null;
            repeat();
            show();
            return true;
        }
        if (pending.isEmpty()) {
            recording = new ArrayList<>(List.of(key));
            changed = false;
        }
        pending.add(key);
        Object result;
        try {
            result = normal(pending);
        } catch (RuntimeException wrong) {
            result = FAIL;
        }
        if (result == WAIT) {
            show();
            return true;
        }
        pending.clear();
        if (result != FAIL && changed && !repeating) {
            if (mode == Mode.NORMAL) {
                lastChange = List.copyOf(recording);
                recording = null;
            }
            // In the insert mode it goes on until Esc.
        } else if (mode != Mode.INSERT) {
            recording = null;
        }
        show();
        return true;
    }

    /** Runs the command in the keys, or says that more keys are needed. */
    private Object normal(List<String> keys) {
        int i = 0;
        char register = '"';
        if (keys.get(i).equals("\"")) {
            if (keys.size() < 2) {
                return WAIT;
            }
            register = keys.get(1).charAt(0);
            i = 2;
        }
        int[] read = count(keys, i);
        int count = Math.max(1, read[0]);
        boolean counted = read[0] > 0;
        i = read[1];
        if (i >= keys.size()) {
            return WAIT;
        }
        String key = keys.get(i);
        String text = host.text();
        int caret = host.caret();
        switch (key) {
            case "d", "c", "y", ">", "<" -> {
                return operator(keys, i, key, count, register);
            }
            case "<Esc>" -> {
                return null;
            }
            case "i" -> insertAt(caret);
            case "a" -> insertAt(caret < lineEnd(text, caret) ? caret + 1 : caret);
            case "I" -> insertAt(firstNonBlank(text, caret));
            case "A" -> insertAt(lineEnd(text, caret));
            case "o" -> {
                begin();
                int end = lineEnd(text, caret);
                String indent = indentOf(text, caret);
                host.replace(end, end, "\n" + indent);
                insertAt(end + 1 + indent.length());
            }
            case "O" -> {
                begin();
                int start = lineStart(text, caret);
                String indent = indentOf(text, caret);
                host.replace(start, start, indent + "\n");
                insertAt(start + indent.length());
            }
            case "v" -> startVisual(Mode.VISUAL);
            case "V" -> startVisual(Mode.VISUAL_LINE);
            case ":", "/", "?" -> {
                prompt = key.charAt(0);
                typing.setLength(0);
                setMode(Mode.COMMAND);
            }
            case "u" -> {
                for (int n = 0; n < count; n++) {
                    host.undo();
                }
                host.moveTo(clampNormal(host.caret()));
            }
            case "<C-r>" -> {
                for (int n = 0; n < count; n++) {
                    host.redo();
                }
                host.moveTo(clampNormal(host.caret()));
            }
            case "." -> {
                // The keys of the change go through key() again, which must find nothing pending.
                keys.clear();
                for (int n = 0; n < count; n++) {
                    repeat();
                }
                changed = false;
            }
            case "x" -> {
                int end = Math.min(caret + count, lineEnd(text, caret));
                if (end > caret) {
                    cut(register, caret, end, false);
                    host.moveTo(clampNormal(caret));
                }
            }
            case "X" -> {
                int start = Math.max(lineStart(text, caret), caret - count);
                if (start < caret) {
                    cut(register, start, caret, false);
                    host.moveTo(start);
                }
            }
            case "s" -> {
                int end = Math.min(caret + count, lineEnd(text, caret));
                cut(register, caret, end, false);
                insertAt(caret);
            }
            case "D", "C" -> {
                int end = lineEnd(text, lineStartOf(text, lineOf(text, caret) + count - 1));
                cut(register, caret, end, false);
                if (key.equals("C")) {
                    insertAt(caret);
                } else {
                    host.moveTo(clampNormal(caret));
                }
            }
            case "S" -> {
                return operator(List.of("c", "c"), 0, "c", count, register);
            }
            case "Y" -> {
                return operator(List.of("y", "y"), 0, "y", count, register);
            }
            case "p", "P" -> put(register, key.equals("p"), count);
            case "J" -> join(caret, Math.max(2, count));
            case "~" -> {
                int end = Math.min(caret + count, lineEnd(text, caret));
                StringBuilder swapped = new StringBuilder();
                for (char c : text.substring(caret, end).toCharArray()) {
                    swapped.append(Character.isUpperCase(c) ? Character.toLowerCase(c) : Character.toUpperCase(c));
                }
                change(caret, end, swapped.toString());
                host.moveTo(clampNormal(end));
            }
            case "r" -> {
                if (keys.size() <= i + 1) {
                    return WAIT;
                }
                String with = keys.get(i + 1);
                if (with.length() != 1 || caret + count > lineEnd(text, caret)) {
                    return FAIL;
                }
                change(caret, caret + count, with.repeat(count));
                host.moveTo(caret + count - 1);
            }
            default -> {
                Object motion = motion(keys, i, count, counted, false);
                if (!(motion instanceof Motion m)) {
                    return motion;
                }
                if (!key.equals("j") && !key.equals("k")) {
                    column = -1;
                }
                host.moveTo(clampNormal(m.target()));
            }
        }
        return null;
    }

    /** d, c, y, &gt; and &lt;, with a motion, a text object, or doubled for whole lines. */
    private Object operator(List<String> keys, int i, String op, int count, char register) {
        int[] read = count(keys, i + 1);
        if (read[0] > 0) {
            count *= read[0];
        }
        int j = read[1];
        if (j >= keys.size()) {
            return WAIT;
        }
        String text = host.text();
        int caret = host.caret();
        String next = keys.get(j);
        int start;
        int end;
        boolean lines;
        if (next.equals(op)) {
            int line = lineOf(text, caret);
            start = lineStart(text, caret);
            end = lineEnd(text, lineStartOf(text, line + count - 1));
            lines = true;
        } else if (next.equals("i") || next.equals("a")) {
            if (j + 1 >= keys.size()) {
                return WAIT;
            }
            int[] range = object(text, caret, next.equals("i"), keys.get(j + 1), count);
            if (range == null) {
                return FAIL;
            }
            start = range[0];
            end = range[1];
            lines = false;
        } else {
            // cw on a word changes to its end, as ce.
            String motionKey = next;
            if (op.equals("c") && (next.equals("w") || next.equals("W")) && caret < text.length()
                    && !Character.isWhitespace(text.charAt(caret))) {
                motionKey = next.equals("w") ? "e" : "E";
            }
            List<String> motionKeys = new ArrayList<>(keys.subList(0, j));
            motionKeys.add(motionKey);
            motionKeys.addAll(keys.subList(j + 1, keys.size()));
            Object found = motion(motionKeys, j, count, read[0] > 0, true);
            if (!(found instanceof Motion m)) {
                return found;
            }
            int target = m.target();
            if ((next.equals("w") || next.equals("W")) && lineOf(text, target) > lineOf(text, caret)) {
                // dw on the last word of a line stops at its end.
                target = Math.max(caret, lineEnd(text, caret));
                m = new Motion(target, Kind.EXCLUSIVE);
            }
            lines = m.kind() == Kind.LINES;
            start = Math.min(caret, target);
            end = Math.max(caret, target) + (m.kind() == Kind.INCLUSIVE ? 1 : 0);
            if (lines) {
                start = lineStart(text, start);
                end = lineEnd(text, end);
            }
            end = Math.min(end, text.length());
        }
        apply(op, register, start, end, lines);
        return null;
    }

    /** The operator on [start, end); with lines, end is the end of the last line, without its \n. */
    private void apply(String op, char register, int start, int end, boolean lines) {
        String text = host.text();
        switch (op) {
            case "y" -> {
                store(register, lines ? text.substring(start, end) + "\n" : text.substring(start, end), lines, true);
                host.moveTo(clampNormal(start));
            }
            case "d" -> {
                if (lines) {
                    store(register, text.substring(start, end) + "\n", true, false);
                    int from = start;
                    int to = end < text.length() ? end + 1 : end;
                    if (to == end && from > 0) {
                        from--;
                    }
                    change(from, to, "");
                    String now = host.text();
                    host.moveTo(firstNonBlank(now, Math.min(from == start ? start : from + 1, now.length())));
                } else {
                    cut(register, start, end, false);
                    host.moveTo(clampNormal(start));
                }
            }
            case "c" -> {
                if (lines) {
                    store(register, text.substring(start, end) + "\n", true, false);
                    int from = start + indentOf(text, start).length();
                    begin();
                    host.replace(from, Math.max(from, end), "");
                    insertAt(from);
                } else {
                    store(register, text.substring(start, end), false, false);
                    begin();
                    host.replace(start, end, "");
                    insertAt(start);
                }
            }
            case ">", "<" -> {
                int first = lineOf(text, start);
                int last = lineOf(text, Math.max(start, lines ? end : end - 1));
                shift(first, last, op.equals(">"));
            }
            default -> {
            }
        }
    }

    // Visual

    private void startVisual(Mode visual) {
        anchor = host.caret();
        setMode(visual);
        showSelection();
    }

    private boolean visualKey(String key) {
        // The editor's caret is at the end of the selection; the one of the visual mode is on a character.
        host.moveTo(head);
        pending.add(key);
        Object result;
        try {
            result = visual(pending);
        } catch (RuntimeException wrong) {
            result = FAIL;
        }
        if (result != WAIT) {
            pending.clear();
        }
        if ((result == WAIT || result == FAIL) && (mode == Mode.VISUAL || mode == Mode.VISUAL_LINE)) {
            host.moveTo(head);
            showSelection();
        }
        show();
        return true;
    }

    private Object visual(List<String> keys) {
        char register = '"';
        int i = 0;
        if (keys.getFirst().equals("\"")) {
            if (keys.size() < 2) {
                return WAIT;
            }
            register = keys.get(1).charAt(0);
            i = 2;
        }
        int[] read = count(keys, i);
        int count = Math.max(1, read[0]);
        i = read[1];
        if (i >= keys.size()) {
            return WAIT;
        }
        String key = keys.get(i);
        String text = host.text();
        int caret = host.caret();
        int[] range = selected(text, caret);
        boolean lines = mode == Mode.VISUAL_LINE;
        switch (key) {
            case "<Esc>" -> leaveVisual(caret);
            case "v", "V" -> {
                Mode wanted = key.equals("v") ? Mode.VISUAL : Mode.VISUAL_LINE;
                if (mode == wanted) {
                    leaveVisual(caret);
                } else {
                    setMode(wanted);
                    showSelection();
                }
            }
            case "o" -> {
                int old = anchor;
                anchor = caret;
                host.moveTo(old);
                showSelection();
            }
            case "d", "x", "y", "c", ">", "<" -> {
                String op = key.equals("x") ? "d" : key;
                setMode(Mode.NORMAL);
                host.moveTo(range[0]);
                begin();
                apply(op, register, range[0], lines ? lineEnd(text, Math.max(anchor, caret)) : range[1], lines);
            }
            case "J" -> {
                setMode(Mode.NORMAL);
                join(range[0], Math.max(2, lineOf(text, range[1] - 1) - lineOf(text, range[0]) + 1));
            }
            case "p", "P" -> {
                Register put = register(register);
                setMode(Mode.NORMAL);
                begin();
                String with = put == null ? "" : put.text();
                if (lines && !with.endsWith("\n")) {
                    with += "\n";
                }
                store('"', text.substring(range[0], range[1]), lines, false);
                host.replace(range[0], range[1], with);
                host.moveTo(clampNormal(range[0]));
            }
            case ":" -> {
                prompt = ':';
                typing.setLength(0);
                setMode(Mode.COMMAND);
            }
            case "i", "a" -> {
                if (i + 1 >= keys.size()) {
                    return WAIT;
                }
                int[] object = object(text, caret, key.equals("i"), keys.get(i + 1), count);
                if (object == null || object[1] <= object[0]) {
                    return FAIL;
                }
                anchor = object[0];
                host.moveTo(object[1] - 1);
                showSelection();
            }
            default -> {
                Object motion = motion(keys, i, count, read[0] > 0, false);
                if (!(motion instanceof Motion m)) {
                    return motion;
                }
                host.moveTo(Math.min(m.target(), Math.max(0, text.length())));
                showSelection();
            }
        }
        return null;
    }

    private void leaveVisual(int caret) {
        setMode(Mode.NORMAL);
        host.moveTo(clampNormal(caret));
    }

    /** What the visual mode covers: [start, end), whole lines in the line mode, \n included. */
    private int[] selected(String text, int caret) {
        int start = Math.min(anchor, caret);
        int end = Math.min(text.length(), Math.max(anchor, caret) + 1);
        if (mode == Mode.VISUAL_LINE) {
            start = lineStart(text, start);
            end = Math.min(text.length(), lineEnd(text, Math.max(anchor, caret)) + 1);
        }
        return new int[]{start, end};
    }

    private void showSelection() {
        String text = host.text();
        int caret = Math.min(host.caret(), text.length());
        head = caret;
        if (mode == Mode.VISUAL_LINE) {
            int[] range = selected(text, caret);
            int end = Math.min(range[1], lineEnd(text, Math.max(anchor, caret)));
            if (caret >= anchor) {
                host.select(range[0], end);
            } else {
                host.select(end, range[0]);
            }
        } else if (caret >= anchor) {
            host.select(anchor, Math.min(text.length(), caret + 1));
        } else {
            host.select(Math.min(text.length(), anchor + 1), caret);
        }
    }

    // Motions

    /**
     * A motion of the keys from i.
     *
     * @param operating for an operator: l may go past the last character, onto the end of the line
     * @return a {@link Motion}, WAIT or FAIL
     */
    private Object motion(List<String> keys, int i, int count, boolean counted, boolean operating) {
        String text = host.text();
        int caret = Math.min(host.caret(), text.length());
        String key = keys.get(i);
        switch (key) {
            case "h", "<BS>" -> {
                return new Motion(Math.max(lineStart(text, caret), caret - count), Kind.EXCLUSIVE);
            }
            case "l", " " -> {
                int end = lineEnd(text, caret);
                return new Motion(Math.min(caret + count, operating ? end : Math.max(lineStart(text, caret), end - 1)),
                        Kind.EXCLUSIVE);
            }
            case "j", "k", "<CR>", "+", "-" -> {
                int line = lineOf(text, caret) + (key.equals("j") || key.equals("<CR>") || key.equals("+") ? count : -count);
                line = Math.max(0, Math.min(line, lineCount(text) - 1));
                int start = lineStartOf(text, line);
                if (key.length() > 1 || key.equals("+") || key.equals("-")) {
                    return new Motion(firstNonBlank(text, start), Kind.LINES);
                }
                if (column < 0) {
                    column = caret - lineStart(text, caret);
                }
                return new Motion(Math.min(start + column, lineEnd(text, start)), Kind.LINES);
            }
            case "w", "W" -> {
                int at = caret;
                for (int n = 0; n < count; n++) {
                    at = nextWord(text, at, key.equals("W"));
                }
                return new Motion(at, Kind.EXCLUSIVE);
            }
            case "e", "E" -> {
                int at = caret;
                for (int n = 0; n < count; n++) {
                    at = wordEnd(text, at, key.equals("E"));
                }
                return new Motion(at, Kind.INCLUSIVE);
            }
            case "b", "B" -> {
                int at = caret;
                for (int n = 0; n < count; n++) {
                    at = previousWord(text, at, key.equals("B"));
                }
                return new Motion(at, Kind.EXCLUSIVE);
            }
            case "0" -> {
                return new Motion(lineStart(text, caret), Kind.EXCLUSIVE);
            }
            case "^" -> {
                return new Motion(firstNonBlank(text, caret), Kind.EXCLUSIVE);
            }
            case "$" -> {
                int start = lineStartOf(text, Math.min(lineCount(text) - 1, lineOf(text, caret) + count - 1));
                int end = lineEnd(text, start);
                return new Motion(Math.max(start, end - 1), end > start ? Kind.INCLUSIVE : Kind.EXCLUSIVE);
            }
            case "G" -> {
                int line = counted ? count - 1 : lineCount(text) - 1;
                return new Motion(firstNonBlank(text, lineStartOf(text, line)), Kind.LINES);
            }
            case "g" -> {
                if (i + 1 >= keys.size()) {
                    return WAIT;
                }
                if (!keys.get(i + 1).equals("g")) {
                    return FAIL;
                }
                return new Motion(firstNonBlank(text, lineStartOf(text, counted ? count - 1 : 0)), Kind.LINES);
            }
            case "f", "t", "F", "T" -> {
                if (i + 1 >= keys.size()) {
                    return WAIT;
                }
                String target = keys.get(i + 1);
                if (target.length() != 1) {
                    return FAIL;
                }
                lastFind = target.charAt(0);
                lastFindKind = key;
                return findInLine(text, caret, key, lastFind, count);
            }
            case ";", "," -> {
                if (lastFindKind == null) {
                    return FAIL;
                }
                String kind = key.equals(";") ? lastFindKind
                        : switch (lastFindKind) {
                    case "f" -> "F";
                    case "F" -> "f";
                    case "t" -> "T";
                    default -> "t";
                };
                return findInLine(text, caret, kind, lastFind, count);
            }
            case "%" -> {
                Integer match = matching(text, caret);
                return match == null ? FAIL : new Motion(match, Kind.INCLUSIVE);
            }
            case "n", "N" -> {
                Integer found = find(text, caret, key.equals("n") == searchBack, count);
                return found == null ? FAIL : new Motion(found, Kind.EXCLUSIVE);
            }
            default -> {
                return FAIL;
            }
        }
    }

    private Object findInLine(String text, int caret, String kind, char wanted, int count) {
        int start = lineStart(text, caret);
        int end = lineEnd(text, caret);
        int at = caret;
        boolean forward = kind.equals("f") || kind.equals("t");
        boolean till = kind.equals("t") || kind.equals("T");
        for (int n = 0; n < count; n++) {
            int from = at + (forward ? 1 : -1);
            // Repeating a t from just before the character looks past it.
            if (till && n == 0) {
                from += forward ? 1 : -1;
            }
            int found = -1;
            for (int p = from; forward ? p < end : p >= start; p += forward ? 1 : -1) {
                if (text.charAt(p) == wanted) {
                    found = p;
                    break;
                }
            }
            if (found < 0) {
                return FAIL;
            }
            at = found;
        }
        if (till) {
            at += forward ? -1 : 1;
        }
        return new Motion(at, forward ? Kind.INCLUSIVE : Kind.EXCLUSIVE);
    }

    private Integer find(String text, int caret, boolean back, int count) {
        if (search.isEmpty()) {
            return null;
        }
        int at = caret;
        for (int n = 0; n < count; n++) {
            int found = back ? text.lastIndexOf(search, at - 1) : text.indexOf(search, at + 1);
            if (found < 0) {
                // The search goes round the end, as in Vim.
                found = back ? text.lastIndexOf(search) : text.indexOf(search);
            }
            if (found < 0) {
                return null;
            }
            at = found;
        }
        return at;
    }

    private static Integer matching(String text, int caret) {
        String brackets = "([{)]}";
        int end = lineEnd(text, caret);
        int at = caret;
        while (at < end && brackets.indexOf(text.charAt(at)) < 0) {
            at++;
        }
        if (at >= end) {
            return null;
        }
        char c = text.charAt(at);
        int kind = brackets.indexOf(c);
        char open = brackets.charAt(kind % 3);
        char close = brackets.charAt(kind % 3 + 3);
        boolean forward = kind < 3;
        int depth = 0;
        for (int p = at; forward ? p < text.length() : p >= 0; p += forward ? 1 : -1) {
            char here = text.charAt(p);
            if (here == open) {
                depth += forward ? 1 : -1;
            } else if (here == close) {
                depth += forward ? -1 : 1;
            }
            if (depth == 0) {
                return p;
            }
        }
        return null;
    }

    // Words: letters, digits and _ are a word; other marks are a word of their own; W counts only spaces.

    private static int kindOf(char c, boolean big) {
        if (Character.isWhitespace(c)) {
            return 0;
        }
        if (big || Character.isLetterOrDigit(c) || c == '_') {
            return 1;
        }
        return 2;
    }

    private static int nextWord(String text, int at, boolean big) {
        int n = text.length();
        if (at >= n) {
            return n;
        }
        int kind = kindOf(text.charAt(at), big);
        int p = at;
        if (kind != 0) {
            while (p < n && kindOf(text.charAt(p), big) == kind) {
                p++;
            }
        }
        while (p < n && Character.isWhitespace(text.charAt(p))) {
            // An empty line is a word of its own.
            if (text.charAt(p) == '\n' && p + 1 < n && text.charAt(p + 1) == '\n' && p > at) {
                return p + 1;
            }
            p++;
        }
        return p;
    }

    private static int wordEnd(String text, int at, boolean big) {
        int n = text.length();
        int p = at + 1;
        while (p < n && Character.isWhitespace(text.charAt(p))) {
            p++;
        }
        if (p >= n) {
            return Math.max(0, n - 1);
        }
        int kind = kindOf(text.charAt(p), big);
        while (p + 1 < n && kindOf(text.charAt(p + 1), big) == kind) {
            p++;
        }
        return p;
    }

    private static int previousWord(String text, int at, boolean big) {
        int p = at - 1;
        while (p > 0 && Character.isWhitespace(text.charAt(p))) {
            p--;
        }
        if (p <= 0) {
            return 0;
        }
        int kind = kindOf(text.charAt(p), big);
        while (p > 0 && kindOf(text.charAt(p - 1), big) == kind) {
            p--;
        }
        return p;
    }

    // Text objects

    /** iw aw, i{ a{, i( a(, i[ a[, i" a", i$ a$: [start, end) of the object at the caret. */
    static int[] object(String text, int caret, boolean inner, String which, int count) {
        return switch (which) {
            case "w", "W" -> word(text, caret, inner, which.equals("W"));
            case "{", "}", "B" -> pair(text, caret, '{', '}', inner, count);
            case "(", ")", "b" -> pair(text, caret, '(', ')', inner, count);
            case "[", "]" -> pair(text, caret, '[', ']', inner, count);
            case "\"", "'", "$" -> quoted(text, caret, which.charAt(0), inner);
            default -> null;
        };
    }

    private static int[] word(String text, int caret, boolean inner, boolean big) {
        int n = text.length();
        if (n == 0) {
            return null;
        }
        int at = Math.min(caret, n - 1);
        int kind = kindOf(text.charAt(at), big);
        int start = at;
        int end = at + 1;
        int lineStart = lineStart(text, at);
        int lineEnd = lineEnd(text, at);
        while (start > lineStart && kindOf(text.charAt(start - 1), big) == kind) {
            start--;
        }
        while (end < lineEnd && kindOf(text.charAt(end), big) == kind) {
            end++;
        }
        if (!inner && kind != 0) {
            int after = end;
            while (after < lineEnd && text.charAt(after) == ' ' || after < lineEnd && text.charAt(after) == '\t') {
                after++;
            }
            if (after > end) {
                end = after;
            } else {
                while (start > lineStart && (text.charAt(start - 1) == ' ' || text.charAt(start - 1) == '\t')) {
                    start--;
                }
            }
        }
        return new int[]{start, end};
    }

    private static int[] pair(String text, int caret, char open, char close, boolean inner, int count) {
        int from = Math.min(caret, text.length() - 1);
        int left = -1;
        int depth = 0;
        int needed = count;
        for (int p = from; p >= 0; p--) {
            char c = text.charAt(p);
            if (c == close && p != from) {
                depth++;
            } else if (c == open) {
                if (depth == 0) {
                    if (--needed == 0) {
                        left = p;
                        break;
                    }
                } else {
                    depth--;
                }
            }
        }
        if (left < 0) {
            return null;
        }
        depth = 0;
        int right = -1;
        for (int p = left; p < text.length(); p++) {
            char c = text.charAt(p);
            if (c == open) {
                depth++;
            } else if (c == close && --depth == 0) {
                right = p;
                break;
            }
        }
        if (right < 0) {
            return null;
        }
        if (!inner) {
            return new int[]{left, right + 1};
        }
        int start = left + 1;
        int end = right;
        // Over several lines, the inside is the lines between the braces.
        if (start < text.length() && text.charAt(start) == '\n') {
            start++;
            int lineStart = lineStart(text, end);
            if (text.substring(lineStart, end).isBlank() && lineStart > start) {
                end = lineStart;
            }
        }
        return new int[]{start, Math.max(start, end)};
    }

    private static int[] quoted(String text, int caret, char quote, boolean inner) {
        int lineStart = lineStart(text, caret);
        int lineEnd = lineEnd(text, caret);
        List<Integer> marks = new ArrayList<>();
        for (int p = lineStart; p < lineEnd; p++) {
            if (text.charAt(p) == quote && (p == lineStart || text.charAt(p - 1) != '\\')) {
                marks.add(p);
            }
        }
        for (int k = 0; k + 1 < marks.size(); k += 2) {
            int left = marks.get(k);
            int right = marks.get(k + 1);
            if (caret >= left && caret <= right || caret < left) {
                return inner ? new int[]{left + 1, right} : new int[]{left, right + 1};
            }
        }
        return null;
    }

    // Changes

    private void begin() {
        changed = true;
        host.breakUndo();
    }

    private void change(int start, int end, String with) {
        begin();
        host.replace(start, end, with);
        host.breakUndo();
    }

    private void cut(char register, int start, int end, boolean lines) {
        String text = host.text();
        store(register, text.substring(start, end), lines, false);
        change(start, end, "");
    }

    private void insertAt(int position) {
        changed = true;
        host.moveTo(position);
        setMode(Mode.INSERT);
    }

    private void put(char register, boolean after, int count) {
        Register put = register(register);
        if (put == null || put.text().isEmpty()) {
            return;
        }
        String text = host.text();
        int caret = host.caret();
        String many = put.text().repeat(count);
        if (put.lines()) {
            int at;
            if (after) {
                int end = lineEnd(text, caret);
                if (end >= text.length()) {
                    change(end, end, "\n" + many.substring(0, many.length() - 1));
                    host.moveTo(firstNonBlank(host.text(), end + 1));
                    return;
                }
                at = end + 1;
            } else {
                at = lineStart(text, caret);
            }
            change(at, at, many);
            host.moveTo(firstNonBlank(host.text(), at));
        } else {
            int at = after && caret < lineEnd(text, caret) ? caret + 1 : caret;
            change(at, at, many);
            host.moveTo(Math.max(at, at + many.length() - 1));
        }
    }

    private void join(int caret, int lines) {
        String text = host.text();
        int line = lineOf(text, caret);
        int last = Math.min(lineCount(text) - 1, line + lines - 1);
        if (last == line) {
            return;
        }
        int start = lineStart(text, caret);
        int end = lineEnd(text, lineStartOf(text, last));
        StringBuilder joined = new StringBuilder();
        int cursor = 0;
        String[] parts = text.substring(start, end).split("\n", -1);
        for (int k = 0; k < parts.length; k++) {
            String part = k == 0 ? parts[k].stripTrailing() : parts[k].strip();
            if (k > 0 && !part.isEmpty() && !joined.isEmpty() && !part.startsWith(")")) {
                joined.append(' ');
            }
            if (k == parts.length - 1) {
                cursor = joined.length() - 1;
            }
            joined.append(part);
        }
        change(start, end, joined.toString());
        host.moveTo(start + Math.max(0, cursor));
    }

    private void shift(int first, int last, boolean right) {
        String text = host.text();
        int start = lineStartOf(text, first);
        int end = lineEnd(text, lineStartOf(text, last));
        StringBuilder shifted = new StringBuilder();
        String[] lines = text.substring(start, end).split("\n", -1);
        for (int k = 0; k < lines.length; k++) {
            String line = lines[k];
            if (right) {
                shifted.append(line.isEmpty() ? line : INDENT + line);
            } else if (line.startsWith("\t")) {
                shifted.append(line.substring(1));
            } else {
                int spaces = 0;
                while (spaces < INDENT.length() && spaces < line.length() && line.charAt(spaces) == ' ') {
                    spaces++;
                }
                shifted.append(line.substring(spaces));
            }
            if (k < lines.length - 1) {
                shifted.append('\n');
            }
        }
        change(start, end, shifted.toString());
        host.moveTo(firstNonBlank(host.text(), start));
    }

    private void repeat() {
        if (lastChange.isEmpty()) {
            return;
        }
        List<String> keys = lastChange;
        repeating = true;
        try {
            for (String key : keys) {
                key(key);
            }
            if (mode == Mode.INSERT) {
                key("<Esc>");
            }
        } finally {
            repeating = false;
            recording = null;
        }
    }

    // Registers: " the unnamed one, 0 the last yank, a to z, and + the clipboard

    private void store(char register, String text, boolean lines, boolean yank) {
        Register value = new Register(text, lines);
        if (register == '+' || register == '*') {
            host.setClipboard(text);
        } else if (Character.isUpperCase(register)) {
            Register old = registers.get(Character.toLowerCase(register));
            value = old == null ? value : new Register(old.text() + text, old.lines() || lines);
            registers.put(Character.toLowerCase(register), value);
        } else if (register != '_') {
            registers.put(register, value);
        }
        if (register != '_') {
            registers.put('"', value);
            if (yank) {
                registers.put('0', value);
            }
        }
    }

    private Register register(char register) {
        if (register == '+' || register == '*') {
            String text = host.clipboard();
            return text == null ? null : new Register(text, text.endsWith("\n"));
        }
        return registers.get(Character.toLowerCase(register));
    }

    // Lines

    private static int lineStart(String text, int at) {
        return text.lastIndexOf('\n', Math.min(at, text.length()) - 1) + 1;
    }

    private static int lineEnd(String text, int at) {
        int end = text.indexOf('\n', Math.min(at, text.length()));
        return end < 0 ? text.length() : end;
    }

    private static int lineOf(String text, int at) {
        int line = 0;
        for (int p = 0; p < Math.min(at, text.length()); p++) {
            if (text.charAt(p) == '\n') {
                line++;
            }
        }
        return line;
    }

    private static int lineCount(String text) {
        return lineOf(text, text.length()) + 1;
    }

    private static int lineStartOf(String text, int line) {
        int at = 0;
        for (int n = 0; n < line; n++) {
            int next = text.indexOf('\n', at);
            if (next < 0) {
                return at;
            }
            at = next + 1;
        }
        return at;
    }

    private static int firstNonBlank(String text, int at) {
        int p = lineStart(text, at);
        int end = lineEnd(text, at);
        while (p < end && (text.charAt(p) == ' ' || text.charAt(p) == '\t')) {
            p++;
        }
        return p;
    }

    private static String indentOf(String text, int at) {
        int start = lineStart(text, at);
        return text.substring(start, firstNonBlank(text, at));
    }

    /** In the normal mode the caret is on a character, never after the last one of a line. */
    private int clampNormal(int at) {
        String text = host.text();
        at = Math.max(0, Math.min(at, text.length()));
        int start = lineStart(text, at);
        int end = lineEnd(text, at);
        return at >= end && end > start ? end - 1 : at;
    }

    private static int[] count(List<String> keys, int i) {
        int value = 0;
        while (i < keys.size() && keys.get(i).length() == 1 && Character.isDigit(keys.get(i).charAt(0))
                && !(value == 0 && keys.get(i).equals("0"))) {
            value = value * 10 + (keys.get(i).charAt(0) - '0');
            i++;
        }
        return new int[]{value, i};
    }

    // What the status bar says

    private void setMode(Mode next) {
        mode = next;
        show();
    }

    private void show() {
        String text = switch (mode) {
            case NORMAL -> "NORMAL";
            case INSERT -> "INSERÇÃO";
            case VISUAL -> "VISUAL";
            case VISUAL_LINE -> "VISUAL LINHA";
            case COMMAND -> prompt + typing.toString();
        };
        if (!pending.isEmpty() && mode != Mode.COMMAND) {
            text += "   " + String.join("", pending);
        }
        host.shown(mode, text);
    }
}
