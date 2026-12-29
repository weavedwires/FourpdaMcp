package ru.daniil4jk.ai.fourpda.parse;

import org.jsoup.nodes.Element;

public class SpoilerBlock extends PostBlock {

    public SpoilerBlock(Element block) {
        super(block);
    }

    @Override
    public void render(StringBuilder out, HtmlToMarkdown renderer) {
        String summary = title().isBlank() ? "Спойлер" : title();
        out.append("\n\n<details><summary>").append(summary).append("</summary>\n\n");
        if (bodyEl != null) {
            out.append(renderer.content(bodyEl));
        }
        out.append("\n\n</details>\n\n");
    }
}
