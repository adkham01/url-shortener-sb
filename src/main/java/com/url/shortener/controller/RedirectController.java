package com.url.shortener.controller;

import com.url.shortener.exception.ApiException;
import com.url.shortener.service.ClickRecorder;
import com.url.shortener.service.LinkLookupService;
import com.url.shortener.service.ShortLink;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.LocalDateTime;

/**
 * The hot path: a cache lookup and an in-memory click record. Returns 302 with
 * no-store, so browsers come back on every visit and every click is counted.
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "Redirect", description = "Follow a short link")
@SecurityRequirements
public class RedirectController {
    private final LinkLookupService linkLookup;
    private final ClickRecorder clickRecorder;

    @GetMapping("/{shortUrl:[A-Za-z0-9_-]{4,32}}")
    @Operation(summary = "Follow a short link",
            description = "Redirects to the original URL and records a click. "
                    + "Swagger UI follows the redirect, so try it with curl or a browser instead.")
    @ApiResponse(responseCode = "302", description = "Redirect to the original URL",
            headers = @Header(name = "Location", description = "The original URL"))
    @ApiResponse(responseCode = "404", description = "Unknown short code",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "410", description = "The link has expired",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<Void> redirect(
            @Parameter(description = "The short code", example = "92h12XRU") @PathVariable String shortUrl) {
        ShortLink link = linkLookup.find(shortUrl)
                .orElseThrow(() -> ApiException.notFound("Short URL not found: " + shortUrl));
        if (link.isExpired(LocalDateTime.now())) {
            throw ApiException.gone("This short URL has expired");
        }
        clickRecorder.record(link.id());
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(link.originalUrl()))
                .cacheControl(CacheControl.noStore())
                .build();
    }
}
