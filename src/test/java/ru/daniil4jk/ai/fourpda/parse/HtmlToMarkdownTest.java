package ru.daniil4jk.ai.fourpda.parse;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.Test;

import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HtmlToMarkdownTest {

    private static Element body(String html) {
        return Jsoup.parse("<body>" + html + "</body>", "https://4pda.to/forum/").body();
    }

    private static HtmlToMarkdown renderer(long pid, int number) {
        return new HtmlToMarkdown(value -> value == pid ? OptionalInt.of(number) : OptionalInt.empty());
    }

    @Test
    void rendersSpoilerAsDetails() {
        Element body = body("<div class=\"post-block spoil close\">"
                + "<div class=\"block-title\">Фото</div>"
                + "<div class=\"block-body\">текст</div></div>");
        String markdown = HtmlToMarkdown.withoutReferences().render(body);
        assertEquals("<details><summary>Фото</summary>\n\nтекст\n\n</details>", markdown);
    }

    @Test
    void rendersQuoteWithPostNumber() {
        Element body = body("<div class=\"post-block quote\"><div class=\"block-title\">вася @ 06.11.2012, 22:32 "
                + "<a href=\"/forum/index.php?act=findpost&amp;pid=16820755\"><img src=\"/i.gif\" alt=\"*\"/></a></div>"
                + "<div class=\"block-body\">цитата</div></div>");
        String markdown = renderer(16820755L, 1).render(body);
        assertEquals("> **#1 вася @ 06.11.2012, 22:32**\n> цитата", markdown);
    }

    @Test
    void replacesPostLinkWithNumber() {
        Element body = body("<p>см. <a href=\"/forum/index.php?act=findpost&amp;pid=100\">вот</a></p>");
        assertEquals("см. [вот](#7)", renderer(100L, 7).render(body));
        assertEquals("см. [вот](https://4pda.to/forum/index.php?act=findpost&pid=100)",
                HtmlToMarkdown.withoutReferences().render(body));
    }

    @Test
    void turnsReplyArrowIntoNumber() {
        String html = "<a href=\"/forum/index.php?act=findpost&amp;pid=100\" title=\"Перейти к сообщению\">"
                + "<img alt=\"*\" src=\"/a.gif\"/></a> <b>Петя,</b><br/>привет";
        assertEquals("#7 **Петя,**\nпривет", renderer(100L, 7).render(body(html)));
        assertEquals("**Петя,**\nпривет", HtmlToMarkdown.withoutReferences().render(body(html)));
    }

    @Test
    void rendersCodeBlock() {
        Element body = body("<div class=\"post-block code box\"><div class=\"block-title\"></div>"
                + "<div class=\"block-body noemoticons\">root:$1$x<br />line2</div></div>");
        assertEquals("```\nroot:$1$x\nline2\n```", HtmlToMarkdown.withoutReferences().render(body));
    }

    @Test
    void rendersAttachmentLink() {
        Element body = body("<a class=\"ipb-attach attach-file\" href=\"https://4pda.to/forum/dl/post/1/a.zip\">"
                + "<img src=\"/icon.gif\"/>a.zip</a>");
        assertEquals("[a.zip](https://4pda.to/forum/dl/post/1/a.zip)",
                HtmlToMarkdown.withoutReferences().render(body));
    }

    @Test
    void rendersListAndImageAndDropsEditNotes() {
        Element body = body("<ul><li>раз</li><li>два</li></ul>"
                + "<img src=\"https://4pda.to/s/x.png\" alt=\"img\"/>"
                + "<span class=\"edit\">Сообщение отредактировал</span>"
                + "<div class=\"post-edit-reason noemoticons\">Причина</div>");
        assertEquals("- раз\n- два\n\n![img](https://4pda.to/s/x.png)",
                HtmlToMarkdown.withoutReferences().render(body));
    }
}
