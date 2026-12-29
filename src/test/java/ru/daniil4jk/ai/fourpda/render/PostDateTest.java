package ru.daniil4jk.ai.fourpda.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PostDateTest {

    @Test
    void formatsTwoDigitYear() {
        assertEquals("21:32 2012.Nov.06", PostDate.format("06.11.12, 21:32"));
    }

    @Test
    void formatsFourDigitYear() {
        assertEquals("14:40 2014.May.18", PostDate.format("18.05.2014, 14:40"));
    }

    @Test
    void keepsUnknownFormatAsIs() {
        assertEquals("Сегодня, 12:00", PostDate.format("Сегодня, 12:00"));
    }
}
