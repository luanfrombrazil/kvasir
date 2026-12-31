package io.github.luanfrombrazil.kvasir.bibliography;

import java.io.IOException;
import java.util.List;

/** Finds works outside the Biblioteca. Never call it from the JavaFX thread. */
public interface BookSource {

    /** @param query a title, an author, an ISBN or a DOI */
    List<Reference> find(String query) throws IOException;
}
