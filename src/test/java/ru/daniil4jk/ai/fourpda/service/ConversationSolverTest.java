package ru.daniil4jk.ai.fourpda.service;

import org.junit.jupiter.api.Test;
import ru.daniil4jk.ai.fourpda.domain.Post;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConversationSolverTest {

    private static Post post(int number, Integer... references) {
        return new Post(number, "author", "01.01.20, 12:00", "text", Set.of(references));
    }

    private static List<Post> thread() {
        return List.of(
                post(1),
                post(2, 1),
                post(3, 2),
                post(4, 3),
                post(5, 1),
                post(6, 2));
    }

    private static List<Integer> numbers(List<Post> posts) {
        return posts.stream().map(Post::number).collect(Collectors.toList());
    }

    @Test
    void collectsRepliesOfReplies() {
        assertEquals(List.of(2, 3, 4, 6), numbers(ConversationSolver.collect(thread(), 2)));
    }

    @Test
    void rootPostGetsWholeThread() {
        assertEquals(List.of(1, 2, 3, 4, 5, 6), numbers(ConversationSolver.collect(thread(), 1)));
    }

    @Test
    void leafPostGetsItselfOnly() {
        assertEquals(List.of(4), numbers(ConversationSolver.collect(thread(), 4)));
    }

    @Test
    void unknownPostGetsItselfOnly() {
        assertEquals(List.of(), numbers(ConversationSolver.collect(thread(), 99)));
    }
}
