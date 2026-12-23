package io.github.luanfrombrazil.kvasir.bibliography;

import io.github.luanfrombrazil.kvasir.library.LibraryItem;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Fills what a document of the Biblioteca does not say about itself (author, publisher, year)
 * with what the online search finds for it. Only empty fields are filled: what the file says
 * always stays. A work found online is only used when its title matches the document's title
 * and, when the document names an author, one of the authors matches too.
 */
public final class MissingDetails {

    private MissingDetails() {
    }

    /** Whether the document lacks something the search could give. Slides are left as they are. */
    public static boolean lacking(LibraryItem item) {
        return item.kind() != LibraryItem.Kind.SLIDES
                && (item.author() == null || item.publisher() == null || item.year() == null);
    }

    /** The document with its empty fields filled, or the same document when nothing fits. */
    public static LibraryItem complete(LibraryItem item, BookSource source) throws IOException {
        if (!lacking(item)) {
            return item;
        }
        String query = item.doi() != null ? item.doi()
                : item.author() == null ? item.title() : item.title() + " " + item.author();
        Reference found = best(item, source.find(query));
        if (found == null) {
            return item;
        }
        return new LibraryItem(item.file(), item.kind(), item.format(), item.title(),
                item.author() != null ? item.author() : found.author(),
                item.publisher() != null ? item.publisher() : found.publisher(),
                item.year() != null ? item.year() : found.year(),
                item.pages(), item.summary(), item.doi() != null ? item.doi() : found.doi());
    }

    /** The first work that is this document, or null. */
    static Reference best(LibraryItem item, List<Reference> works) {
        for (Reference work : works) {
            boolean sameDoi = item.doi() != null && work.doi() != null && item.doi().equalsIgnoreCase(work.doi());
            if (sameDoi || sameTitle(item.title(), work.title()) && sameAuthor(item.author(), work.author())) {
                return work;
            }
        }
        return null;
    }

    /**
     * Whether every word of one title is in the other: "Cálculo, vol. 1" is "calculo vol1 stewart"
     * (a title taken from the file name), but "Cálculo" is not "Álgebra Linear".
     */
    static boolean sameTitle(String mine, String theirs) {
        if (mine == null || theirs == null) {
            return false;
        }
        String a = compact(mine);
        String b = compact(theirs);
        if (a.isEmpty() || b.isEmpty()) {
            return false;
        }
        return a.equals(b) || words(theirs).stream().allMatch(a::contains) || words(mine).stream().allMatch(b::contains);
    }

    /** Whether some surname is in both; a document with no author takes any. */
    static boolean sameAuthor(String mine, String theirs) {
        if (mine == null) {
            return true;
        }
        if (theirs == null) {
            return false;
        }
        Set<String> names = words(theirs);
        return words(mine).stream().anyMatch(word -> word.length() > 2 && names.contains(word));
    }

    private static Set<String> words(String text) {
        return Arrays.stream(Reference.plain(text).split("[^a-z0-9]+"))
                .filter(word -> !word.isEmpty())
                .collect(Collectors.toSet());
    }

    private static String compact(String text) {
        return Reference.plain(text).replaceAll("[^a-z0-9]+", "");
    }
}
