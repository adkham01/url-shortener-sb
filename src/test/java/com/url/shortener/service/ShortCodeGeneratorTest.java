package com.url.shortener.service;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShortCodeGeneratorTest {
    private final ShortCodeGenerator generator = new ShortCodeGenerator();

    @Test
    void codesHaveTheRightLengthAndAlphabet() {
        for (int i = 0; i < 1_000; i++) {
            String code = generator.generate();
            assertEquals(ShortCodeGenerator.LENGTH, code.length());
            assertTrue(code.chars().allMatch(c -> ShortCodeGenerator.ALPHABET.indexOf(c) >= 0), code);
        }
    }

    @Test
    void codesAreRandom() {
        Set<String> codes = new HashSet<>();
        for (int i = 0; i < 10_000; i++) {
            codes.add(generator.generate());
        }
        assertEquals(10_000, codes.size());
    }
}
