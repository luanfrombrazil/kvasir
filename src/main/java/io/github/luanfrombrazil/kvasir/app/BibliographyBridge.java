package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.bibliography.BibFile;
import io.github.luanfrombrazil.kvasir.bibliography.Reference;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardTree;
import io.github.luanfrombrazil.kvasir.library.LibraryItem;
import io.github.luanfrombrazil.kvasir.note.NoteDocument;
import io.github.luanfrombrazil.kvasir.property.BibliographyProperty;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The works that can be cited: the files of the Biblioteca and the ones found online, kept in
 * .kvasir/references.yaml. Writes the .bib of each track from them (D-56).
 */
final class BibliographyBridge {

    private static final String REFERENCES = "references";

    private final Vault vault;
    private final Supplier<List<Reference>> files;
    private final Map<String, Reference> added = new LinkedHashMap<>();

    /** @param files the works of the Biblioteca that have a file */
    BibliographyBridge(Vault vault, Supplier<List<Reference>> files) throws IOException {
        this.vault = vault;
        this.files = files;
        vault.readData(REFERENCES).forEach((id, data) -> {
            if (data instanceof Map<?, ?> map) {
                added.put(id, Reference.of(id, map));
            }
        });
    }

    static Reference reference(LibraryItem item, Path library) {
        return new Reference(item.key(library), item.title(), item.author(), item.publisher(), item.year(), null, item.doi(),
                item.kind() == LibraryItem.Kind.ARTICLE, true);
    }

    List<Reference> works() {
        List<Reference> all = new ArrayList<>(files.get());
        all.addAll(added.values());
        return all;
    }

    /** A work found online, kept without a file; null when it is not one. */
    Reference added(String id) {
        return added.get(id);
    }

    void add(Reference work) throws IOException {
        added.put(work.id(), work);
        save();
    }

    void remove(String id) throws IOException {
        added.remove(id);
        save();
    }

    private void save() throws IOException {
        Map<String, Object> data = new LinkedHashMap<>();
        added.forEach((id, work) -> data.put(id, work.toData()));
        vault.saveData(REFERENCES, data);
    }

    /** In how many cards of the vault each work is, by its id. */
    Map<String, Integer> uses() {
        Map<String, Integer> uses = new LinkedHashMap<>();
        vault.tracks().forEach(track -> count(track.cards(), uses));
        return uses;
    }

    private static void count(List<Card> cards, Map<String, Integer> uses) {
        for (Card card : CardTree.all(cards)) {
            card.property(BibliographyProperty.class)
                    .ifPresent(b -> b.works().forEach(work -> uses.merge(work.key(), 1, Integer::sum)));
        }
    }

    /** Each work by the key that cites it in the track: the one in the .bib, or a free one. */
    Map<String, Reference> keys(Track track) throws IOException {
        return keys(BibFile.read(vault.bibFile(track)));
    }

    /** The key that cites this work in the track; with no track, the one it has in a .bib still empty. */
    Optional<String> key(String id, Track track) throws IOException {
        Map<String, Reference> keys = track == null ? keys(new BibFile("")) : keys(track);
        return keys.entrySet().stream().filter(entry -> entry.getValue().id().equals(id)).map(Map.Entry::getKey).findFirst();
    }

    private Map<String, Reference> keys(BibFile bib) {
        Map<String, Reference> keys = new LinkedHashMap<>();
        for (Reference work : works()) {
            String base = BibFile.citeKey(work.author(), work.year());
            String key = bib.keyOf(work).orElse(null);
            for (int i = 0; key == null; i++) {
                // stewart2013, stewart2013b, stewart2013c...
                String next = base + (i == 0 ? "" : i < 26 ? String.valueOf((char) ('a' + i)) : "-" + i);
                key = bib.entry(next).isEmpty() && !keys.containsKey(next) ? next : null;
            }
            keys.put(key, work);
        }
        return keys;
    }

    /** Brings the .bib of the track up to date: the works of its cards and the ones cited in the text. */
    BibFile write(Track track, Set<String> cited) throws IOException {
        Path file = vault.bibFile(track);
        BibFile bib = BibFile.read(file);
        Set<String> inCards = new HashSet<>();
        Map<String, Integer> uses = new LinkedHashMap<>();
        count(track.cards(), uses);
        inCards.addAll(uses.keySet());
        keys(bib).forEach((key, work) -> {
            if (bib.entry(key).isEmpty() && (cited.contains(key) || inCards.contains(work.id()))) {
                bib.add(key, work);
            }
        });
        bib.save(file);
        return bib;
    }

    /** Puts the .bib beside a text about to be compiled, when it cites. */
    void prepare(Track track, String source, Path folder) throws IOException {
        prepare(track, NoteDocument.cited(source), folder);
    }

    /** The same for keys already read, as those of a .md, which cites as [@key]. */
    void prepare(Track track, Set<String> cited, Path folder) throws IOException {
        if (cited.isEmpty()) {
            return;
        }
        write(track, cited);
        Path file = vault.bibFile(track);
        if (Files.exists(file)) {
            Files.createDirectories(folder);
            Files.copy(file, folder.resolve(NoteDocument.BIBLIOGRAPHY + ".bib"), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** The references of these keys as a list in LaTeX, each key with a prefix; empty when none is known. */
    static String list(BibFile bib, Set<String> keys, String prefix) {
        StringBuilder items = new StringBuilder();
        for (String key : keys) {
            bib.entry(key).ifPresent(entry -> items.append("\\bibitem{").append(prefix).append(key).append("} ")
                    .append(BibFile.line(entry)).append('\n'));
        }
        return items.isEmpty() ? "" : "\\begin{thebibliography}{99}\n" + items + "\\end{thebibliography}\n";
    }
}
