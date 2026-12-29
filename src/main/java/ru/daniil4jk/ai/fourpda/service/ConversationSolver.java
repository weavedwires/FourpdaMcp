package ru.daniil4jk.ai.fourpda.service;

import ru.daniil4jk.ai.fourpda.domain.Post;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Collects the post itself and every post that references it, recursively. */
public final class ConversationSolver {

    private ConversationSolver() {
    }

    public static List<Post> collect(List<Post> posts, int target) {
        Map<Integer, List<Integer>> children = new HashMap<>();
        for (Post post : posts) {
            for (int reference : post.references()) {
                if (reference != post.number()) {
                    children.computeIfAbsent(reference, key -> new ArrayList<>()).add(post.number());
                }
            }
        }
        Set<Integer> selected = new TreeSet<>();
        Deque<Integer> queue = new ArrayDeque<>();
        selected.add(target);
        queue.add(target);
        while (!queue.isEmpty()) {
            int current = queue.poll();
            for (int child : children.getOrDefault(current, List.of())) {
                if (selected.add(child)) {
                    queue.add(child);
                }
            }
        }
        return posts.stream()
                .filter(post -> selected.contains(post.number()))
                .toList();
    }
}
