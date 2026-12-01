package com.url.shortener.service;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/**
 * Random 8-character codes from 62 characters: about 2.2 * 10^14 possibilities,
 * so collisions are rare and are retried by UrlMappingService.
 */
@Component
public class ShortCodeGenerator {
    static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    static final int LENGTH = 8;

    private final SecureRandom random = new SecureRandom();

    public String generate() {
        StringBuilder code = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }
}
