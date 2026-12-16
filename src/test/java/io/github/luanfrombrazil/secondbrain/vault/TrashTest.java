package io.github.luanfrombrazil.secondbrain.vault;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** On Linux the folder of a track goes to the shared trash, with the record that puts it back. */
class TrashTest {

    @TempDir
    Path root;

    @Test
    void aFolderGoesToTheTrashWithItsRecordAndASecondOneGetsAnotherName() throws Exception {
        Path trash = root.resolve("Trash");
        Path folder = Files.createDirectories(root.resolve("acervo").resolve("teste ç"));
        Files.writeString(folder.resolve("nota.tex"), "texto");

        Trash.move(folder, trash);

        assertFalse(Files.exists(folder));
        assertEquals("texto", Files.readString(trash.resolve("files").resolve("teste ç").resolve("nota.tex")));
        String record = Files.readString(trash.resolve("info").resolve("teste ç.trashinfo"));
        assertTrue(record.startsWith("[Trash Info]\nPath=/"), record);
        assertTrue(record.contains("/acervo/teste%20%C3%A7\n"), record);
        assertTrue(record.contains("DeletionDate="), record);

        Files.createDirectories(folder);
        Trash.move(folder, trash);
        assertTrue(Files.isDirectory(trash.resolve("files").resolve("teste ç.2")));
        assertTrue(Files.exists(trash.resolve("info").resolve("teste ç.2.trashinfo")));
    }
}
