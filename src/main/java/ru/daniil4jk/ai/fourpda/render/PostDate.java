package ru.daniil4jk.ai.fourpda.render;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoField;
import java.util.Locale;

/** Turns the forum date {@code 06.11.12, 21:32} into {@code 21:32 2012.Nov.06}. */
public final class PostDate {

    private static final DateTimeFormatter INPUT = new DateTimeFormatterBuilder()
            .appendPattern("dd.MM.")
            .appendValueReduced(ChronoField.YEAR, 2, 4, 2000)
            .appendPattern(", HH:mm")
            .toFormatter(Locale.ENGLISH);

    private static final DateTimeFormatter OUTPUT = DateTimeFormatter.ofPattern("HH:mm yyyy.MMM.dd", Locale.ENGLISH);

    private PostDate() {
    }

    public static String format(String raw) {
        String text = raw == null ? "" : raw.trim();
        try {
            return LocalDateTime.parse(text, INPUT).format(OUTPUT);
        } catch (DateTimeParseException e) {
            return text;
        }
    }
}
