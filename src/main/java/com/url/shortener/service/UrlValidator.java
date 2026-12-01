package com.url.shortener.service;

import com.url.shortener.exception.ApiException;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Accepts only absolute http and https URLs, so links can't point to javascript:, data:, or file: targets. */
public final class UrlValidator {
    private UrlValidator() {
    }

    public static String requireHttpUrl(String raw) {
        String url = raw == null ? "" : raw.trim();
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            throw ApiException.badRequest("originalUrl is not a valid URL");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!(scheme.equals("http") || scheme.equals("https")) || uri.getHost() == null) {
            throw ApiException.badRequest("originalUrl must be an absolute http or https URL");
        }
        return url;
    }
}
