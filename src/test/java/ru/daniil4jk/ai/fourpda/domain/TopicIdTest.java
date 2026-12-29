package ru.daniil4jk.ai.fourpda.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TopicIdTest {

    @Test
    void parsesBareId() {
        assertEquals(395962, TopicId.parse("395962").value());
    }

    @Test
    void parsesShowtopicUrl() {
        assertEquals(395962, TopicId.parse("https://4pda.to/forum/index.php?showtopic=395962").value());
        assertEquals(395962, TopicId.parse("https://4pda.to/forum/index.php?showtopic=395962&st=40").value());
    }

    @Test
    void parsesPathForm() {
        assertEquals(1111449, TopicId.parse("https://4pda.to/forum/index.php?t1111449.html").value());
    }

    @Test
    void rejectsGarbage() {
        assertThrows(IllegalArgumentException.class, () -> TopicId.parse("https://example.com/nothing"));
        assertThrows(IllegalArgumentException.class, () -> TopicId.parse("  "));
    }
}
