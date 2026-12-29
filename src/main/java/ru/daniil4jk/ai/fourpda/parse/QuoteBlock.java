package ru.daniil4jk.ai.fourpda.parse;

import org.jsoup.nodes.Element;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import java.util.stream.Collectors;

public class QuoteBlock extends PostBlock {

    public QuoteBlock(Element block) {
        super(block);
    }

    @Override
    public void render(StringBuilder out, HtmlToMarkdown renderer) {
        String head = quoteHead(renderer);
        List<String> lines = new ArrayList<>();
        if (!head.isBlank()) {
            lines.add("**" + head + "**");
        }
        if (bodyEl != null) {
            lines.addAll(renderer.content(bodyEl).lines().toList());
        }
        if (lines.isEmpty()) {
            return;
        }
        String quoted = lines.stream()
                .map(line -> line.isBlank() ? ">" : "> " + line)
                .collect(Collectors.joining("\n"));
        out.append("\n\n").append(quoted).append("\n\n");
    }

    private String quoteHead(HtmlToMarkdown renderer) {
        String title = title();
        String number = "";
        if (titleEl != null) {
            Element anchor = titleEl.selectFirst("a[href]");
            if (anchor != null) {
                OptionalLong pid = PostLinks.pid(anchor.attr("href"));
                if (pid.isPresent()) {
                    number = renderer.numberLabel(pid.getAsLong());
                }
            }
        }
        if (number.isEmpty()) {
            return title;
        }
        return title.isBlank() ? number : number + " " + title;
    }
}
