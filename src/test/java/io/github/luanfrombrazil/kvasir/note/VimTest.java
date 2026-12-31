package io.github.luanfrombrazil.kvasir.note;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VimTest {

    /** A text with a caret, as the editor: insert-mode keys are typed into it, as the editor would. */
    private static final class Buffer implements Vim.Host {
        String text;
        int caret;
        int anchor = -1;
        String clipboard = "";
        String shown = "";
        final List<String> commands = new ArrayList<>();
        final Deque<String[]> undo = new ArrayDeque<>();
        final Deque<String[]> redo = new ArrayDeque<>();
        boolean merge;
        final Vim vim = new Vim(this);

        Buffer(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return text;
        }

        @Override
        public int caret() {
            return caret;
        }

        @Override
        public void moveTo(int position) {
            caret = position;
            anchor = -1;
        }

        @Override
        public void select(int anchor, int caret) {
            this.anchor = anchor;
            this.caret = caret;
        }

        @Override
        public void replace(int start, int end, String with) {
            if (!merge) {
                undo.push(new String[]{text, String.valueOf(caret)});
                merge = true;
            }
            redo.clear();
            text = text.substring(0, start) + with + text.substring(end);
            caret = start + with.length();
        }

        @Override
        public void undo() {
            if (!undo.isEmpty()) {
                redo.push(new String[]{text, String.valueOf(caret)});
                String[] back = undo.pop();
                text = back[0];
                caret = Integer.parseInt(back[1]);
            }
            merge = false;
        }

        @Override
        public void redo() {
            if (!redo.isEmpty()) {
                undo.push(new String[]{text, String.valueOf(caret)});
                String[] again = redo.pop();
                text = again[0];
                caret = Integer.parseInt(again[1]);
            }
            merge = false;
        }

        @Override
        public void breakUndo() {
            merge = false;
        }

        @Override
        public String clipboard() {
            return clipboard;
        }

        @Override
        public void setClipboard(String text) {
            clipboard = text;
        }

        @Override
        public void command(String command) {
            commands.add(command);
        }

        @Override
        public void shown(Vim.Mode mode, String text) {
            shown = text;
        }

        /** Keys as in Vim: <Esc>, <CR>, <BS> and <C-r> are one key each. */
        Buffer keys(String keys) {
            for (int i = 0; i < keys.length(); i++) {
                String key;
                if (keys.charAt(i) == '<' && keys.indexOf('>', i) > i + 1) {
                    key = keys.substring(i, keys.indexOf('>', i) + 1);
                    i = keys.indexOf('>', i);
                } else {
                    key = String.valueOf(keys.charAt(i));
                }
                if (!vim.key(key)) {
                    // The editor types it.
                    switch (key) {
                        case "<CR>" -> replace(caret, caret, "\n");
                        case "<BS>" -> replace(caret - 1, caret, "");
                        default -> replace(caret, caret, key);
                    }
                }
            }
            return this;
        }

        Buffer at(int position) {
            caret = position;
            return this;
        }
    }

    @Test
    void wordMotionsAndCounts() {
        Buffer b = new Buffer("um dois tres quatro");
        b.keys("w");
        assertEquals(3, b.caret);
        b.keys("2w");
        assertEquals(13, b.caret);
        b.keys("b");
        assertEquals(8, b.caret);
        b.keys("e");
        assertEquals(11, b.caret);
        b.keys("$");
        assertEquals(18, b.caret);
        b.keys("0");
        assertEquals(0, b.caret);
    }

    @Test
    void linesKeepTheColumn() {
        Buffer b = new Buffer("abcdef\nab\nabcdef");
        b.at(4).keys("j");
        assertEquals(8, b.caret);
        b.keys("j");
        assertEquals(14, b.caret);
        b.keys("gg");
        assertEquals(0, b.caret);
        b.keys("G");
        assertEquals(10, b.caret);
        b.keys("2G");
        assertEquals(7, b.caret);
    }

    @Test
    void deleteChangeAndYankWithMotions() {
        Buffer b = new Buffer("um dois tres");
        b.keys("dw");
        assertEquals("dois tres", b.text);
        b.keys("cwtrês<Esc>");
        assertEquals("três tres", b.text);
        assertEquals(Vim.Mode.NORMAL, b.vim.mode());
        b.keys("0yeP");
        assertEquals("trêstrês tres", b.text);
        b.keys("u");
        assertEquals("três tres", b.text);
        b.keys("<C-r>");
        assertEquals("trêstrês tres", b.text);
    }

    @Test
    void theLastWordOfALineIsDeletedWithoutTheNextLine() {
        Buffer b = new Buffer("a fim\nlinha");
        b.at(2).keys("dw");
        assertEquals("a \nlinha", b.text);
    }

    @Test
    void wholeLinesAndPut() {
        Buffer b = new Buffer("um\ndois\ntres");
        b.keys("ddp");
        assertEquals("dois\num\ntres", b.text);
        b.keys("gg2yyGp");
        assertEquals("dois\num\ntres\ndois\num", b.text);
        b.keys("ggdG");
        assertEquals("", b.text);
    }

    @Test
    void textObjects() {
        Buffer b = new Buffer("\\frac{a+b}{c} e $x^2$ e (um (dois) tres)");
        b.at(7).keys("ci{z<Esc>");
        assertEquals("\\frac{z}{c} e $x^2$ e (um (dois) tres)", b.text);
        b.at(16).keys("di$");
        assertEquals("\\frac{z}{c} e $$ e (um (dois) tres)", b.text);
        b.at(26).keys("da(");
        assertEquals("\\frac{z}{c} e $$ e (um  tres)", b.text);
        b.at(1).keys("diw");
        assertEquals("\\{z}{c} e $$ e (um  tres)", b.text);
    }

    @Test
    void theInsideOfABlockOverSeveralLines() {
        Buffer b = new Buffer("\\begin{x}{\n  a\n  b\n}");
        b.at(13).keys("di{");
        assertEquals("\\begin{x}{\n}", b.text);
    }

    @Test
    void dotRepeatsTheLastChange() {
        Buffer b = new Buffer("a b c d");
        b.keys("x.");
        assertEquals("b c d", b.text);
        b.keys("ciwX<Esc>w.");
        assertEquals("X X d", b.text);
        b.keys("AY<Esc>j.");
        assertEquals("X X dYY", b.text);
    }

    @Test
    void aCountBeforeTheDotRepeatsThatManyTimes() {
        Buffer b = new Buffer("abcdef");
        b.keys("x2.");
        assertEquals("def", b.text);
        b = new Buffer("um dois tres quatro cinco");
        b.keys("dw2.");
        assertEquals("quatro cinco", b.text);
        b.keys("\"a.");
        assertEquals("cinco", b.text);
    }

    @Test
    void openReplaceJoinAndShift() {
        Buffer b = new Buffer("  um\ndois");
        b.keys("onovo<Esc>");
        assertEquals("  um\n  novo\ndois", b.text);
        b.keys("ggJ");
        assertEquals("  um novo\ndois", b.text);
        b.keys("j0rD");
        assertEquals("  um novo\nDois", b.text);
        b.keys(">>");
        assertEquals("  um novo\n  Dois", b.text);
        b.keys("<<k<<");
        assertEquals("um novo\nDois", b.text);
        b.keys("Oantes<Esc>");
        assertEquals("antes\num novo\nDois", b.text);
    }

    @Test
    void visualModes() {
        Buffer b = new Buffer("um dois tres\nquatro\ncinco");
        b.keys("wvey");
        assertEquals(Vim.Mode.NORMAL, b.vim.mode());
        b.keys("$p");
        assertEquals("um dois tresdois\nquatro\ncinco", b.text);
        b.keys("jVjd");
        assertEquals("um dois tresdois", b.text);
        b.keys("0viwd");
        assertEquals(" dois tresdois", b.text);
        b.keys("v");
        assertEquals(Vim.Mode.VISUAL, b.vim.mode());
        assertEquals("VISUAL", b.shown);
        b.keys("<Esc>");
        assertEquals("NORMAL", b.shown);
    }

    @Test
    void findSearchAndBrackets() {
        Buffer b = new Buffer("f(a, g(b), c) e f(x)");
        b.keys("fg");
        assertEquals(5, b.caret);
        b.keys("0%");
        assertEquals(12, b.caret);
        b.keys("0t,");
        assertEquals(2, b.caret);
        b.keys(";");
        assertEquals(8, b.caret);
        b.keys("/f(<CR>");
        assertEquals(16, b.caret);
        b.keys("n");
        assertEquals(0, b.caret);
        b.keys("dt)");
        assertEquals(")", b.text.substring(0, 1));
    }

    @Test
    void registersAndTheClipboard() {
        Buffer b = new Buffer("um dois");
        b.keys("\"ayiww\"byiw0\"bP");
        assertEquals("doisum dois", b.text);
        b.keys("\"+yy");
        assertEquals("doisum dois\n", b.clipboard);
        b.clipboard = "novo";
        b.keys("$\"+p");
        assertEquals("doisum doisnovo", b.text);
    }

    @Test
    void commandsGoToTheEditor() {
        Buffer b = new Buffer("um\ndois\ntres");
        b.keys(":w<CR>");
        b.keys(":q<CR>");
        assertEquals(List.of("w", "q"), b.commands);
        b.keys(":3<CR>");
        assertEquals(8, b.caret);
        b.keys(":wq");
        assertEquals(":wq", b.shown);
        b.keys("<Esc>");
        assertEquals(2, b.commands.size());
    }

    @Test
    void insertKeysBelongToTheEditor() {
        Buffer b = new Buffer("");
        assertTrue(b.vim.key("i"));
        assertFalse(b.vim.key("x"));
        assertFalse(b.vim.key("<CR>"));
        assertTrue(b.vim.key("<Esc>"));
        assertEquals(Vim.Mode.NORMAL, b.vim.mode());
    }

    @Test
    void anUnfinishedCommandShowsItsKeys() {
        Buffer b = new Buffer("um dois");
        b.keys("2d");
        assertEquals("NORMAL   2d", b.shown);
        b.keys("<Esc>");
        assertEquals("um dois", b.text);
    }
}
