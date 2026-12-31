package io.github.luanfrombrazil.kvasir.deck;

import io.github.luanfrombrazil.kvasir.log.Log;
import io.github.luanfrombrazil.kvasir.vault.Vault;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * The pictures of the flashcards: files in the flashcards folder beside the decks of their track
 * (its .properties, or .kvasir for a deck of no track), each kept in its flashcard by its name
 * alone. The name says nothing of the track or the vault, so the pictures go wherever the deck
 * goes: in the track's .zip or repository, in a .baralho, or to another track with the deck.
 */
public final class DeckPictures {

    private static final String FOLDER = "flashcards";
    private static final List<String> KINDS = List.of(".png", ".jpg", ".jpeg");

    private final Path root;
    private final Path library;

    /**
     * @param library the Biblioteca outside the vault, where pictures were kept before they went
     *                by name, or null
     */
    public DeckPictures(Path vaultRoot, Path library) {
        this.root = vaultRoot.toAbsolutePath().normalize();
        this.library = library == null ? null : library.toAbsolutePath().normalize();
    }

    /** The folder of the pictures of the decks of the track. */
    public Path folder(String trackId) {
        return Vault.dataFolder(root, trackId).resolve(FOLDER);
    }

    /** The file of a picture of the deck, or null when it is not there. */
    public Path file(Deck deck, String picture) {
        try {
            if (!isName(picture)) {
                return before(picture);
            }
            Path file = folder(deck.track()).resolve(picture);
            return Files.isRegularFile(file) ? file : null;
        } catch (InvalidPathException e) {
            return null;
        }
    }

    /**
     * A new file for a picture of the deck, in its folder: its name, which the flashcard keeps, is
     * new, and ends in the name of the file it comes from, if any.
     */
    public Path newFile(Deck deck, String from) throws IOException {
        Path folder = folder(deck.track());
        Files.createDirectories(folder);
        return folder.resolve(UUID.randomUUID() + (from == null ? ".png" : "-" + from));
    }

    /**
     * Flashcards went from a deck of one track to a deck of another (the whole deck, some of its
     * flashcards, or deleted ones put back in a deck that moved meanwhile): their pictures go with
     * them. A picture another deck of the first track still shows stays there as well.
     *
     * @param decks every deck, as they are after the move
     */
    public void carry(Collection<Flashcard> moved, String fromTrack, String toTrack, Collection<Deck> decks)
            throws IOException {
        Path from = folder(fromTrack);
        Set<String> stillShown = new LinkedHashSet<>();
        decks.stream().filter(deck -> folder(deck.track()).equals(from))
                .forEach(deck -> stillShown.addAll(of(deck.flashcards())));
        take(moved, fromTrack, toTrack, stillShown::contains);
    }

    /** Copies of flashcards were put in a deck of another track: their pictures are copied there. */
    public void bring(Collection<Flashcard> copies, String fromTrack, String toTrack) throws IOException {
        take(copies, fromTrack, toTrack, picture -> true);
    }

    /** The pictures go from one folder to the other; those to keep are copied, the others moved. */
    private void take(Collection<Flashcard> flashcards, String fromTrack, String toTrack, Predicate<String> keep)
            throws IOException {
        Path from = folder(fromTrack);
        Path to = folder(toTrack);
        if (from.equals(to)) {
            return;
        }
        for (String picture : of(flashcards)) {
            try {
                Path old = from.resolve(picture);
                Path now = to.resolve(picture);
                if (!isName(picture) || !Files.isRegularFile(old)) {
                    continue;
                }
                Files.createDirectories(to);
                if (Files.exists(now)) {
                    if (!keep.test(picture)) {
                        Files.delete(old);
                    }
                } else if (keep.test(picture)) {
                    Files.copy(old, now);
                } else {
                    Files.move(old, now);
                }
            } catch (InvalidPathException e) {
                Log.error("Picture name not valid here: " + picture, e);
            }
        }
    }

    /**
     * A deck written before its pictures went by name: each path, from the vault's root or
     * absolute, becomes the name of a copy in the deck's folder. A picture that is not there yet,
     * or cannot be copied, keeps its path, to be tried again the next time.
     *
     * @return whether a path changed, so that the deck is written again
     */
    boolean settle(Deck deck) {
        Path folder = folder(deck.track());
        boolean changed = false;
        for (Flashcard flashcard : deck.flashcards()) {
            changed |= rename(flashcard, path -> {
                if (isName(path)) {
                    return path;
                }
                try {
                    Path now = folder.resolve(name(path));
                    if (!Files.exists(now)) {
                        Path old = before(path);
                        if (old == null) {
                            return path;
                        }
                        Files.createDirectories(folder);
                        Files.copy(old, now);
                    }
                    return name(path);
                } catch (IOException | InvalidPathException e) {
                    Log.error("Picture not copied to its deck's track: " + path, e);
                    return path;
                }
            });
        }
        return changed;
    }

    /**
     * The file a path from before the names points at, or null: only a picture inside the vault
     * or the Biblioteca outside it, where the app kept them, so a deck from someone else cannot
     * bring any other file of the computer into the track.
     */
    private Path before(String path) {
        Path file = root.resolve(path).toAbsolutePath().normalize();
        boolean ours = file.startsWith(root) || library != null && file.startsWith(library);
        return ours && file.getFileName() != null && isPicture(file.getFileName().toString())
                && Files.isRegularFile(file) ? file : null;
    }

    /** Whether the file is of a kind of picture a flashcard shows: PNG or JPG. */
    static boolean isPicture(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return KINDS.stream().anyMatch(lower::endsWith);
    }

    private static boolean isName(String picture) {
        return name(picture).equals(picture);
    }

    /** Each picture of the flashcard as the function names it; whether one changed. */
    static boolean rename(Flashcard flashcard, UnaryOperator<String> named) {
        boolean changed = false;
        if (flashcard.image() != null) {
            String name = named.apply(flashcard.image());
            changed = !name.equals(flashcard.image());
            flashcard.setImage(name);
        }
        for (List<String> pictures : List.of(flashcard.frontImages(), flashcard.backImages())) {
            for (int i = 0; i < pictures.size(); i++) {
                String name = named.apply(pictures.get(i));
                changed |= !name.equals(pictures.get(i));
                pictures.set(i, name);
            }
        }
        return changed;
    }

    /**
     * The name of the picture's file: the last part of a path, with / or \ as on any system, and
     * after a drive (C:foto.png), so that a name never points out of the deck's folder.
     */
    static String name(String path) {
        int cut = Math.max(Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\')), path.lastIndexOf(':'));
        return path.substring(cut + 1);
    }

    /** The pictures the flashcards show. */
    static Set<String> of(Collection<Flashcard> flashcards) {
        Set<String> names = new LinkedHashSet<>();
        for (Flashcard flashcard : flashcards) {
            names.addAll(flashcard.frontImages());
            names.addAll(flashcard.backImages());
            if (flashcard.image() != null) {
                names.add(flashcard.image());
            }
        }
        return names;
    }
}
