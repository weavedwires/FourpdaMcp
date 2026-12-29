package ru.daniil4jk.ai.fourpda.parse;

import org.jsoup.nodes.Element;

public class CodeBlock extends PostBlock {

    public CodeBlock(Element block) {
        super(block);
    }

    @Override
    public void render(StringBuilder out, HtmlToMarkdown renderer) {
        String code = bodyEl == null ? "" : HtmlToMarkdown.plainText(bodyEl);
        out.append("\n\n").append(HtmlToMarkdown.fence(code)).append("\n\n");
    }
}
