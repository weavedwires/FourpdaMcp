package ru.daniil4jk.ai.fourpda.parse;

import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.regex.Pattern;

/**
 * Renders a post body (jsoup {@link Element}) to markdown: links to posts become
 * {@code #N}, images and attachments stay as markdown, block elements are
 * delegated to {@link PostBlock} subclasses.
 */
public class HtmlToMarkdown {

    public interface NumberResolver {
        OptionalInt number(long pid);
    }

    private static final NumberResolver NO_NUMBERS = pid -> OptionalInt.empty();
    private static final Pattern SPACES = Pattern.compile("[ \\t\\u00a0]+");
    private static final Pattern TRAILING_SPACES = Pattern.compile("[ \\t]+\\n");
    private static final Pattern MANY_NEWLINES = Pattern.compile("\\n{3,}");
    private static final Pattern FENCE_RUN = Pattern.compile("`+");

    private final NumberResolver numbers;

    public HtmlToMarkdown(NumberResolver numbers) {
        this.numbers = numbers;
    }

    public static HtmlToMarkdown withoutReferences() {
        return new HtmlToMarkdown(NO_NUMBERS);
    }

    public String render(Element body) {
        return clean(children(body));
    }

    String content(Element element) {
        return clean(children(element));
    }

    String children(Element element) {
        StringBuilder out = new StringBuilder();
        emitChildren(element, out);
        return out.toString();
    }

    String numberLabel(long pid) {
        OptionalInt number = numbers.number(pid);
        return number.isPresent() ? "#" + number.getAsInt() : "";
    }

    private void emitChildren(Element element, StringBuilder out) {
        for (Node node : element.childNodes()) {
            emit(node, out);
        }
    }

    private void emit(Node node, StringBuilder out) {
        if (node instanceof TextNode text) {
            out.append(text.getWholeText());
            return;
        }
        if (!(node instanceof Element element)) {
            return;
        }
        String tag = element.normalName();
        if (tag.equals("script") || tag.equals("style") || tag.equals("noscript")) {
            return;
        }
        if (tag.equals("span") && element.hasClass("edit")) {
            return;
        }
        if (element.hasClass("post-edit-reason")) {
            return;
        }
        switch (tag) {
            case "br" -> out.append('\n');
            case "img" -> appendImage(element, out);
            case "a" -> emitAnchor(element, out);
            case "div" -> {
                if (element.hasClass("post-block")) {
                    PostBlock.of(element).render(out, this);
                } else {
                    out.append('\n');
                    emitChildren(element, out);
                    out.append('\n');
                }
            }
            case "pre" -> out.append("\n\n").append(fence(plainText(element))).append("\n\n");
            case "b", "strong" -> wrap(element, out, "**");
            case "i", "em" -> wrap(element, out, "*");
            case "s", "strike", "del" -> wrap(element, out, "~~");
            case "ul" -> out.append("\n\n").append(listMarkdown(element, 0)).append("\n\n");
            case "ol" -> out.append("\n\n").append(listMarkdown(element, 0)).append("\n\n");
            case "table" -> {
                if (element.id().startsWith("ipb-attach-table")) {
                    emitChildren(element, out);
                } else {
                    emitTable(element, out);
                }
            }
            case "h1", "h2", "h3", "h4", "h5", "h6" -> emitHeading(element, out, Integer.parseInt(tag.substring(1)));
            case "blockquote" -> emitBlockquote(element, out);
            default -> emitChildren(element, out);
        }
    }

    private void appendImage(Element image, StringBuilder out) {
        String src = image.absUrl("src");
        if (src.isBlank()) {
            return;
        }
        out.append("![").append(image.attr("alt")).append("](").append(src).append(')');
    }

    private void emitAnchor(Element anchor, StringBuilder out) {
        String href = anchor.absUrl("href");
        if (anchor.classNames().stream().anyMatch(name -> name.contains("attach"))) {
            String name = cleanInline(anchor.text());
            if (href.isBlank()) {
                out.append(name);
            } else {
                out.append('[').append(name.isBlank() ? href : name).append("](").append(href).append(')');
            }
            return;
        }
        OptionalLong pid = PostLinks.pid(anchor.attr("href"));
        if (pid.isPresent()) {
            OptionalInt number = numbers.number(pid.getAsLong());
            if (number.isPresent()) {
                String label = cleanInline(anchor.text());
                if (label.isBlank()) {
                    out.append('#').append(number.getAsInt());
                } else {
                    out.append('[').append(label).append("](#").append(number.getAsInt()).append(')');
                }
                return;
            }
            if (anchor.selectFirst("img") != null && anchor.text().isBlank()) {
                return;
            }
        }
        if (anchor.selectFirst("img") != null) {
            for (Element image : anchor.select("img")) {
                appendImage(image, out);
            }
            String label = cleanInline(anchor.text());
            if (!label.isBlank()) {
                out.append(href.isBlank() ? label : "[" + label + "](" + href + ")");
            }
            return;
        }
        String label = cleanInline(children(anchor));
        if (!href.isBlank() && !label.isBlank() && !label.equals(href)) {
            out.append('[').append(label).append("](").append(href).append(')');
        } else if (!href.isBlank()) {
            out.append(href);
        } else {
            out.append(label);
        }
    }

    private void wrap(Element element, StringBuilder out, String mark) {
        String inner = cleanInline(children(element));
        if (!inner.isEmpty()) {
            out.append(mark).append(inner).append(mark);
        }
    }

    private void emitHeading(Element element, StringBuilder out, int level) {
        String inner = cleanInline(children(element));
        if (!inner.isEmpty()) {
            out.append("\n\n").append("#".repeat(level)).append(' ').append(inner).append("\n\n");
        }
    }

    private void emitBlockquote(Element element, StringBuilder out) {
        String body = content(element);
        if (body.isEmpty()) {
            return;
        }
        String quoted = body.lines().map(line -> line.isBlank() ? ">" : "> " + line)
                .reduce((a, b) -> a + "\n" + b).orElse("");
        out.append("\n\n").append(quoted).append("\n\n");
    }

    private String listMarkdown(Element list, int depth) {
        boolean ordered = list.normalName().equals("ol");
        int number = 1;
        String start = list.attr("start");
        if (ordered && start.matches("\\d+")) {
            number = Integer.parseInt(start);
        }
        String indent = "  ".repeat(depth);
        List<String> items = new ArrayList<>();
        for (Element item : list.children()) {
            if (!item.normalName().equals("li")) {
                continue;
            }
            List<Element> nested = new ArrayList<>();
            for (Element child : item.children()) {
                if (child.normalName().equals("ul") || child.normalName().equals("ol")) {
                    nested.add(child);
                }
            }
            for (Element child : nested) {
                child.remove();
            }
            String inner = content(item);
            String marker = ordered ? number++ + ". " : "- ";
            String pad = indent + " ".repeat(marker.length());
            String[] lines = inner.split("\n", -1);
            StringBuilder rendered = new StringBuilder(indent).append(marker).append(lines[0]);
            for (int i = 1; i < lines.length; i++) {
                rendered.append('\n').append(pad).append(lines[i]);
            }
            for (Element child : nested) {
                rendered.append('\n').append(listMarkdown(child, depth + 1));
            }
            items.add(rendered.toString());
        }
        return String.join("\n", items);
    }

    private void emitTable(Element table, StringBuilder out) {
        List<List<String>> rows = new ArrayList<>();
        for (Element row : table.select("tr")) {
            List<String> cells = new ArrayList<>();
            for (Element cell : row.children()) {
                if (!cell.normalName().equals("td") && !cell.normalName().equals("th")) {
                    continue;
                }
                cells.add(cleanInline(children(cell)).replace("|", "\\|"));
            }
            if (cells.stream().anyMatch(cell -> !cell.isBlank())) {
                rows.add(cells);
            }
        }
        if (rows.isEmpty()) {
            return;
        }
        int width = rows.stream().mapToInt(List::size).max().orElse(0);
        StringBuilder rendered = new StringBuilder();
        for (int r = 0; r < rows.size(); r++) {
            List<String> row = new ArrayList<>(rows.get(r));
            while (row.size() < width) {
                row.add("");
            }
            rendered.append("| ").append(String.join(" | ", row)).append(" |\n");
            if (r == 0) {
                rendered.append("|").append(String.join("|", java.util.Collections.nCopies(width, " --- "))).append("|\n");
            }
        }
        out.append("\n\n").append(rendered.toString().stripTrailing()).append("\n\n");
    }

    static String plainText(Element element) {
        StringBuilder out = new StringBuilder();
        appendPlainText(element, out);
        return out.toString();
    }

    private static void appendPlainText(Element element, StringBuilder out) {
        for (Node node : element.childNodes()) {
            if (node instanceof TextNode text) {
                out.append(text.getWholeText());
            } else if (node instanceof Element child) {
                if (child.normalName().equals("br")) {
                    out.append('\n');
                } else if (!child.normalName().equals("script") && !child.normalName().equals("style")) {
                    appendPlainText(child, out);
                }
            }
        }
    }

    static String fence(String text) {
        String body = text.replaceAll("^\\n+|\\n+$", "");
        int longest = FENCE_RUN.matcher(body).results().mapToInt(m -> m.group().length()).max().orElse(0);
        String marks = "`".repeat(Math.max(3, longest + 1));
        return marks + "\n" + body + "\n" + marks;
    }

    static String cleanInline(String text) {
        return SPACES.matcher(text.replace('\u00a0', ' ')).replaceAll(" ").trim();
    }

    static String clean(String text) {
        String normalised = text.replace('\u00a0', ' ');
        normalised = TRAILING_SPACES.matcher(normalised).replaceAll("\n");
        normalised = MANY_NEWLINES.matcher(normalised).replaceAll("\n\n");
        return normalised.strip();
    }
}
