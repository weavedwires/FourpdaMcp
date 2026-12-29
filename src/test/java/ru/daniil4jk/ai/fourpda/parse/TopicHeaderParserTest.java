package ru.daniil4jk.ai.fourpda.parse;

import org.junit.jupiter.api.Test;
import ru.daniil4jk.ai.fourpda.domain.TopicHeader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TopicHeaderParserTest {

    @Test
    void readsTitleAndForumId() throws IOException {
        String html;
        try (InputStream stream = getClass().getResourceAsStream("/topic-page-1.html")) {
            html = new String(stream.readAllBytes(), Charset.forName("windows-1251"));
        }
        TopicHeader header = new TopicHeaderParser().parse(html);

        assertEquals("Smartlabs SML-282 Base, SML-292 Premium - Обсуждение", header.title());
        assertEquals(640, header.forumId());
    }
}
