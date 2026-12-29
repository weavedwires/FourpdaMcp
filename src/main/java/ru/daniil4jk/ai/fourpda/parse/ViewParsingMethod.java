package ru.daniil4jk.ai.fourpda.parse;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;

/**
 * Common pipeline of both forum views: jsoup parses the page, the subclass picks
 * posts out of it, the base strips edit notes, collects referenced post ids and
 * wraps the result into {@link RawEntry}.
 */
public abstract class ViewParsingMethod {

    protected static final String SITE = "https://4pda.to";

    protected record Entry(int number, long pid, String author, String date, Element body) {
    }

    public abstract int step();

    public abstract String url(int forumId, int topicId, int offset);

    /** Highest page offset listed by the pager of the given page, 0 for a single page. */
    public abstract int lastOffset(Document page);

    public final List<RawEntry> parse(String html) {
        Document document = Jsoup.parse(html, SITE + "/forum/");
        List<RawEntry> entries = new ArrayList<>();
        for (Entry entry : extract(document)) {
            Element body = entry.body();
            body.select("span.edit, div.post-edit-reason").remove();
            entries.add(new RawEntry(entry.number(), entry.pid(), entry.author(), entry.date(),
                    body, references(body)));
        }
        return entries;
    }

    protected abstract List<Entry> extract(Document document);

    protected static Set<Long> references(Element body) {
        Set<Long> pids = new LinkedHashSet<>();
        for (Element anchor : body.select("a[href]")) {
            OptionalLong pid = PostLinks.pid(anchor.attr("href"));
            if (pid.isPresent()) {
                pids.add(pid.getAsLong());
            }
        }
        return pids;
    }
}
