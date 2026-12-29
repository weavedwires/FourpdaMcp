package ru.daniil4jk.ai.fourpda.parse;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import ru.daniil4jk.ai.fourpda.util.UrlQuery;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Printer view: {@code index.php?act=print&view=printer&f=<forum>&t=<topic>&st=<offset>}, 500 posts per page. */
public class PrintViewMethod extends ViewParsingMethod {

    public static final int STEP = 500;
    private static final String BASE = SITE + "/forum/index.php?act=print&view=printer";

    @Override
    public int step() {
        return STEP;
    }

    @Override
    public String url(int forumId, int topicId, int offset) {
        String url = BASE + "&f=" + forumId + "&t=" + topicId;
        return offset == 0 ? url : url + "&st=" + offset;
    }

    @Override
    public int lastOffset(Document page) {
        int last = 0;
        for (Element anchor : page.select("a[href]")) {
            String href = anchor.attr("href");
            if (!href.contains("view=printer") || !href.contains("st=")) {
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
        for (Element block : document.select("div.printpost")) {
            Element head = block.selectFirst("h4");
            Element body = block.selectFirst("div.emoticons");
            if (head == null || body == null) {
                continue;
            }
            Element name = head.selectFirst("b");
            String author = name != null ? name.text().trim() : "";
            if (name != null) {
                name.remove();
            }
            String date = head.text().replaceFirst("^Автор:\\s*", "").trim();
            entries.add(new Entry(0, 0L, author, date, body));
        }
        return entries;
    }
}
