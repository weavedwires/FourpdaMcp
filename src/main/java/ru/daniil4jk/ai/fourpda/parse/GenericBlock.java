package ru.daniil4jk.ai.fourpda.parse;

import org.jsoup.nodes.Element;

public class GenericBlock extends PostBlock {

    public GenericBlock(Element block) {
        super(block);
    }

    @Override
    public void render(StringBuilder out, HtmlToMarkdown renderer) {
        out.append("\n\n");
        String title = title();
        if (!title.isBlank()) {
            out.append("**").append(title).append("**\n\n");
        }
        if (bodyEl != null) {
            out.append(renderer.content(bodyEl));
        }
        out.append("\n\n");
    }
}
