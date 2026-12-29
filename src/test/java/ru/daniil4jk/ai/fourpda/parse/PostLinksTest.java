package ru.daniil4jk.ai.fourpda.parse;

import org.junit.jupiter.api.Test;

import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PostLinksTest {

    @Test
    void extractsPidFromFindpostLinks() {
        assertEquals(OptionalLong.of(16820755), PostLinks.pid("/forum/index.php?act=findpost&pid=16820755"));
        assertEquals(OptionalLong.of(59064057),
                PostLinks.pid("https://4pda.to/forum/index.php?showtopic=395962&view=findpost&p=59064057"));
    }

    @Test
    void ignoresOtherLinks() {
        assertTrue(PostLinks.pid("https://4pda.to/forum/index.php?showtopic=395962").isEmpty());
        assertTrue(PostLinks.pid("https://4pda.to/forum/index.php?showtopic=395962&view=getnewpost").isEmpty());
        assertTrue(PostLinks.pid("").isEmpty());
        assertTrue(PostLinks.pid(null).isEmpty());
    }
}
