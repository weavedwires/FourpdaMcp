package ru.daniil4jk.ai.fourpda.render;

import ru.daniil4jk.ai.fourpda.domain.Post;

import java.util.List;

/** Final document: {@code # title} plus {@code N. **author** hh:mm yyyy.MMM.dd} and the post text. */
public class TopicMarkdownRenderer {

    public String renderPost(Post post) {
        return post.number() + ". **" + post.author() + "** " + PostDate.format(post.date()) + "\n" + post.markdown();
    }

    public String renderDocument(String title, List<Post> posts) {
        StringBuilder out = new StringBuilder("# ").append(title).append("\n\n");
        for (Post post : posts) {
            out.append(renderPost(post)).append("\n\n");
        }
        return out.toString().strip() + "\n";
    }
}
