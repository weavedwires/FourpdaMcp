package ru.daniil4jk.ai.fourpda.store;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TopicStoreTest {

    @TempDir
    Path directory;

    @Test
    void keepsPostsLinksAndTopicFacts() {
        try (TopicStore store = TopicStore.open(directory, 42)) {
            store.savePosts(List.of(
                    new TopicStore.PostRecord(1001L, 1, "alice", "01.01.20, 10:00", "hello", Set.of(2, 3)),
                    new TopicStore.PostRecord(1002L, 2, "bob", "01.01.20, 10:05", "re: #1", Set.of())));

            assertEquals(2, store.count());
            TopicStore.PostRecord first = store.byNumber(1).orElseThrow();
            assertEquals(1001L, first.pid());
            assertEquals("alice", first.author());
            assertEquals("hello", first.text());
            assertEquals(Set.of(2, 3), first.references());
            assertEquals(1002L, store.byPid(1002L).orElseThrow().pid());
            assertEquals(List.of(1, 2), store.all().stream().map(TopicStore.PostRecord::number).toList());

            store.saveIds(Map.of(1001L, 1, 1002L, 2));
            assertEquals(OptionalInt.of(2), store.numberByPid(1002L));
            assertEquals(OptionalLong.of(1001L), store.pidByNumber(1));
            assertEquals(2, store.ids().size());

            store.setMeta("title", "Topic");
            store.setMeta("title", "Topic 2");
            assertEquals("Topic 2", store.meta("title").orElseThrow());
            assertTrue(store.meta("missing").isEmpty());
        }
    }

    @Test
    void overwritesPostAndItsLinks() {
        try (TopicStore store = TopicStore.open(directory, 43)) {
            store.savePosts(List.of(new TopicStore.PostRecord(1L, 1, "a", "d", "old", Set.of(2))));
            store.savePosts(List.of(new TopicStore.PostRecord(1L, 1, "a", "d", "new", Set.of(3, 4))));

            TopicStore.PostRecord record = store.byNumber(1).orElseThrow();
            assertEquals("new", record.text());
            assertEquals(Set.of(3, 4), record.references());
            assertEquals(1, store.count());
        }
    }
}
