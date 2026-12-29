package ru.daniil4jk.ai.fourpda.parse;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ViewMethodsTest {

    private static final Charset WINDOWS_1251 = Charset.forName("windows-1251");

    private static String fixture(String name) throws IOException {
        try (InputStream stream = ViewMethodsTest.class.getResourceAsStream("/" + name)) {
            return new String(stream.readAllBytes(), WINDOWS_1251);
        }
    }

    @Test
    void printViewParsesWholePrinterPage() throws IOException {
        List<RawEntry> entries = new PrintViewMethod().parse(fixture("print-page-1.html"));

        assertEquals(501, entries.size());
        RawEntry first = entries.get(0);
        assertEquals("alex_awful", first.author());
        assertEquals("06.11.12, 21:32", first.date());
        assertTrue(first.references().contains(59064057L), "header links to posts by pid");
        RawEntry last = entries.get(500);
        assertEquals("activ", last.author());
        assertEquals("17.05.14, 12:16", last.date());
    }

    @Test
    void pageViewParsesFirstPageWithNumbersAndPids() throws IOException {
        List<RawEntry> entries = new PageViewMethod().parse(fixture("topic-page-1.html"));

        assertEquals(21, entries.size());
        assertEquals(1, entries.get(0).number());
        assertEquals(16820755L, entries.get(0).pid());
        assertEquals("alex_awful", entries.get(0).author());
        assertEquals(20, entries.get(19).number());
        assertEquals("pendragon749", entries.get(19).author());
        assertEquals("13.11.13, 13:33", entries.get(19).date());
        assertEquals(21, entries.get(20).number());
        assertEquals("alias095", entries.get(20).author());
    }

    @Test
    void bothViewsRenderTheSameMarkdown() throws IOException {
        List<RawEntry> printEntries = new PrintViewMethod().parse(fixture("print-page-1.html"));
        List<RawEntry> pageEntries = new PageViewMethod().parse(fixture("topic-page-1.html"));
        HtmlToMarkdown renderer = HtmlToMarkdown.withoutReferences();

        for (int i = 0; i < pageEntries.size(); i++) {
            String fromPrint = renderer.render(printEntries.get(i).body());
            String fromPage = renderer.render(pageEntries.get(i).body());
            assertEquals(fromPrint, fromPage, "post #" + (i + 1));
        }
    }

    @Test
    void firstPostMarkdownKeepsStructure() throws IOException {
        RawEntry first = new PrintViewMethod().parse(fixture("print-page-1.html")).get(0);
        String markdown = HtmlToMarkdown.withoutReferences().render(first.body());

        assertTrue(markdown.startsWith("Обсуждение **Smartlabs SML-282 Base, SML-292 Premium**"));
        assertTrue(markdown.contains("<details><summary>Технические характеристика</summary>"));
        assertTrue(markdown.contains("](http://www.smartlabs.tv/iptvstb/sml_282_base/)"));
        assertFalse(markdown.contains("post-edit-reason"));
    }

    @Test
    void lastOffsetComesFromPager() throws IOException {
        org.jsoup.nodes.Document printPage = org.jsoup.Jsoup.parse(fixture("print-page-1.html"));
        assertEquals(5000, new PrintViewMethod().lastOffset(printPage));

        org.jsoup.nodes.Document page = org.jsoup.Jsoup.parse(fixture("topic-page-1.html"));
        assertEquals(5300, new PageViewMethod().lastOffset(page));
    }
}
