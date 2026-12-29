package ru.daniil4jk.ai.fourpda.parse;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import ru.daniil4jk.ai.fourpda.domain.TopicHeader;
import ru.daniil4jk.ai.fourpda.util.UrlQuery;

import java.net.URI;
import java.util.Map;

/** Reads the topic title and the forum id out of a topic page. */
public class TopicHeaderParser {

    public TopicHeader parse(String html) {
        Document document = Jsoup.parse(html, ViewParsingMethod.SITE + "/forum/");
        String title = HtmlToMarkdown.cleanInline(document.title()).replaceFirst("\\s*-\\s*4PDA$", "");
        int forumId = forumId(document);
        return new TopicHeader(title, forumId);
    }

    private int forumId(Document document) {
        int forumId = 0;
        for (Element anchor : document.select("a[href*=showforum]")) {
            String href = anchor.attr("href");
            try {
                Map<String, String> params = UrlQuery.params(URI.create(href.startsWith("//") ? "https:" + href : href).getRawQuery());
                String value = params.get("showforum");
                if (value != null && value.matches("\\d+")) {
                    forumId = Integer.parseInt(value);
                }
            } catch (IllegalArgumentException ignored) {
                // not a parameter we understand — skip the link
            }
        }
        return forumId;
    }
}
