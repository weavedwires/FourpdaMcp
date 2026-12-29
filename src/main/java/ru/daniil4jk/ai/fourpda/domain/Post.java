package ru.daniil4jk.ai.fourpda.domain;

import java.util.Set;

public record Post(int number, String author, String date, String markdown, Set<Integer> references) {
}
