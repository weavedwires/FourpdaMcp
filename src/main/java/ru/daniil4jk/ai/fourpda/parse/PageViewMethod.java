package ru.daniil4jk.ai.fourpda.parse;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import ru.daniil4jk.ai.fourpda.util.UrlQuery;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Regular view: {@code index.php?showtopic=<topic>&st=<offset>}, 20 posts per page, posts carry pid and number. */
public class PageViewMethod extends ViewParsingMethod {

    public static final int STEP = 20;
    private static final String BASE = SITE + "/forum/index.php?showtopic=";

    @Override
    public int step() {
        return STEP;
    }

    @Override
    public String url(int forumId, int topicId, int offset) {
        return BASE + topicId + (offset == 0 ? "" : "&st=" + offset);
    }

    @Override
    public int lastOffset(Document page) {
        int last = 0;
        for (Element anchor : page.select("a[href]")) {
            String href = anchor.attr("href");
            if (!href.contains("showtopic=") || !href.contains("st=")) {
                continue;
            }
            Map<String, String> params = UrlQuery.params(URI.create(href).getRawQuery());
            String st = params.get("st");
            if (st != null && st.matches("\\d+")) {
                last = Math.max(last, Integer.parseInt(st));
            }
        }
        return last;
    }

    @Override
    protected List<Entry> extract(Document document) {
        List<Entry> entries = new ArrayList<>();
        for (Element block : document.select("div[data-post]")) {
            long pid = Long.parseLong(block.attr("data-post"));
            Element dateEl = block.selectFirst("span.post_date");
            Element body = block.selectFirst("div#post-main-" + pid);
            if (dateEl == null || body == null) {
                continue;
            }
            String date = dateEl.text().split("\\|")[0].trim();
            int number = 0;
            Element link = dateEl.selectFirst("a");
            if (link != null) {
                String raw = link.text().replace("#", "").trim();
                if (raw.matches("\\d+")) {
                    number = Integer.parseInt(raw);
                }
            }
            Element nick = block.selectFirst("span.post_nick a");
            String author = "";
            if (nick != null) {
                nick.select("i").remove();
                author = nick.text().trim();
            }
            entries.add(new Entry(number, pid, author, date, body));
        }
        return entries;
    }
}
