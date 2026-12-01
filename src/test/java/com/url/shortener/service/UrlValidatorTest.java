package com.url.shortener.service;

import com.url.shortener.exception.ApiException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UrlValidatorTest {

    @ParameterizedTest
    @ValueSource(strings = {"https://example.com", "http://example.com/a?b=c#d", "  HTTPS://Example.com/x  "})
    void acceptsHttpAndHttps(String url) {
        assertEquals(url.trim(), UrlValidator.requireHttpUrl(url));
    }

    @ParameterizedTest
    @ValueSource(strings = {"javascript:alert(1)", "data:text/html,hi", "file:///etc/passwd", "ftp://example.com",
            "example.com", "/relative/path", "https://", "http://exa mple.com", ""})
    void rejectsEverythingElse(String url) {
        assertThrows(ApiException.class, () -> UrlValidator.requireHttpUrl(url));
    }
}
