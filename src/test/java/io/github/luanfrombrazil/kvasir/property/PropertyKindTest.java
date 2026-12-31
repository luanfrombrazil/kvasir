package io.github.luanfrombrazil.kvasir.property;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PropertyKindTest {

    @Test
    void everyKindIsFoundByItsNameAndReadsItsOwnData() {
        List<Property> samples = List.of(new StateProperty("todo"), new ProgressProperty(), new TasksProperty(),
                new TextProperty("Texto", "a"), new SelectionProperty("s", "o"), new VideosProperty(),
                new RepositoryProperty(new RepositoryProperty.Repository("https://github.com/a/b")),
                new BibliographyProperty());
        for (Property sample : samples) {
            PropertyKind<?> kind = PropertyKind.named(sample.kind()).orElseThrow();
            assertEquals(sample.getClass(), kind.type());
            assertInstanceOf(kind.type(), kind.read(sample.toData()));
        }
        assertInstanceOf(UnknownProperty.class, Properties.fromData("later", Map.of()).orElseThrow());
    }

    @Test
    void aListIsEmptyWithNoItemAndTheBarComesWithTheTasks() {
        TasksProperty tasks = PropertyKind.TASKS.create();
        assertTrue(PropertyKind.TASKS.isEmpty(tasks));
        tasks.add("Ler");
        assertEquals(1, PropertyKind.TASKS.count(tasks));
        assertFalse(PropertyKind.TASKS.isEmpty(tasks));
        assertEquals(List.of(PropertyKind.PROGRESS), PropertyKind.TASKS.companions());
        // A single value is never empty.
        assertFalse(PropertyKind.STATE.isEmpty(new StateProperty("todo")));
    }
}
