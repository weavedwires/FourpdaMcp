package ru.daniil4jk.ai.fourpda.parse;

import org.jsoup.nodes.Element;

import java.util.Set;

public record RawEntry(int number, long pid, String author, String date, Element body, Set<Long> references) {
}
