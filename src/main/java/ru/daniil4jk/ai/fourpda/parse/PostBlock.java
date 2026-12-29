package ru.daniil4jk.ai.fourpda.parse;

import org.jsoup.nodes.Element;

/** A {@code div.post-block} of a post body: spoiler, quote, code or a generic notice. */
public abstract class PostBlock {

    protected final Element block;
    protected final Element titleEl;
    protected final Element bodyEl;

    protected PostBlock(Element block) {
        this.block = block;
        this.titleEl = directChild(block, "block-title");
        this.bodyEl = directChild(block, "block-body");
    }

    public static PostBlock of(Element block) {
        if (block.hasClass("spoil")) {
            return new SpoilerBlock(block);
        }
        if (block.hasClass("quote")) {
            return new QuoteBlock(block);
        }
        if (block.hasClass("code")) {
            return new CodeBlock(block);
        }
        return new GenericBlock(block);
    }

    public abstract void render(StringBuilder out, HtmlToMarkdown renderer);

    protected String title() {
        return titleEl == null ? "" : HtmlToMarkdown.cleanInline(titleEl.text());
    }

    private static Element directChild(Element parent, String className) {
        for (Element child : parent.children()) {
            if (child.hasClass(className)) {
                return child;
            }
        }
        return null;
    }
}
