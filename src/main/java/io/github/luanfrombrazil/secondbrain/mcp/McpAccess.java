package io.github.luanfrombrazil.secondbrain.mcp;

import java.util.List;
import java.util.Map;

/**
 * What the AI can reach through the MCP server, answered by the app. Reading sees only the
 * tracks with "Compartilhar com IA" on (M-3) and the whole Biblioteca, read only (M-5, M-6). Writing
 * only proposes: each change goes into the draft the user accepts or refuses (M-2, M-4, M-9).
 * A refusal or a bad argument is an {@link McpException}, shown to the AI as the tool's error.
 */
public interface McpAccess {

    /** The tracks the AI may see: id, name, how many cards. */
    List<Map<String, Object>> tracks();

    /** A track: its states, selections and the tree of its cards. */
    Map<String, Object> track(String trackId);

    /** A card: its title, properties, dependencies, links, inner cards and its note's text. */
    Map<String, Object> card(String cardId);

    /** The whole text of a card's note. */
    String note(String cardId);

    /** Cards whose title or note has the words, in the visible tracks or in one of them. */
    List<Map<String, Object>> search(String query, String trackId);

    /** The study of a track (M-11): states, dates, the reviews of its flashcards, focus sessions. */
    Map<String, Object> progress(String trackId);

    /** The documents of the Biblioteca: path, kind and title. */
    List<Map<String, Object>> library();

    /** The text of a document of the Biblioteca, pages (PDF) or chapters (EPUB) from first to last, from 1. */
    String libraryText(String path, int first, int last);

    /** The user's highlights and notes in the documents of the Biblioteca, or in one of them. */
    List<Map<String, Object>> highlights(String path);

    /** Puts a change into the draft and gives it as it was kept, with its id. */
    Map<String, Object> propose(Draft.Change change);

    /** The changes waiting for the user. */
    List<Map<String, Object>> draft();

    /** Takes back a change the AI proposed, or all of them with null. */
    void withdraw(String changeId);

    /**
     * Compiles a .tex apart from the real files (M-10): the note of a card, or the text proposed
     * for it in the draft, or the given text.
     */
    Compiled compile(String cardId, String text, int maxPages);

    /** What a compilation gave: whether it worked, its errors, and its first pages as PNG. */
    record Compiled(boolean ok, List<String> problems, List<byte[]> pages, int pageCount) {
    }
}
