package io.github.luanfrombrazil.kvasir.vault;

/**
 * A file shown in the graph: a PDF, an image, anything. It is either linked to a card and shown
 * next to it, or placed on its own in a graph, where it can be linked to cards later.
 *
 * @param path     relative to the vault when the file was moved into it; absolute when only the path is kept
 * @param moved    whether the file lives inside the vault
 * @param trackId  for a placed file, the track whose graph shows it; null for a file attached to a card
 * @param parentId for a placed file inside an inner graph, the card that owns that graph
 * @param point    for a placed file, where it was dropped, as {x, y}
 */
public record FileElement(String id, String name, String path, boolean moved,
                          String trackId, String parentId, double[] point) {

    public boolean placed() {
        return trackId != null;
    }
}
