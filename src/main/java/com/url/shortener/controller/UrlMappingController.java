package com.url.shortener.controller;

import com.url.shortener.dtos.ClickEventDto;
import com.url.shortener.dtos.CreateUrlRequest;
import com.url.shortener.dtos.PageResponse;
import com.url.shortener.dtos.UpdateUrlRequest;
import com.url.shortener.dtos.UrlMappingDto;
import com.url.shortener.service.UrlMappingService;
import com.url.shortener.service.UserDetailsImpl;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.springframework.format.annotation.DateTimeFormat.ISO.DATE;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/urls")
@PreAuthorize("hasRole('USER')")
@Tag(name = "Links", description = "Create, list, change, and delete your short links, and see their clicks")
@ApiResponse(responseCode = "401", description = "Missing, invalid, or expired token", content = @Content)
public class UrlMappingController {
    private final UrlMappingService urlMappingService;

    @PostMapping("/short")
    @Operation(summary = "Shorten a link",
            description = "Generates an 8-character code unless `customCode` is given. "
                    + "`expiresAt` is optional; after it the link returns 410.")
    @ApiResponse(responseCode = "201", description = "Created")
    @ApiResponse(responseCode = "400", description = "The URL isn't http or https, a field is invalid, or the custom code is reserved",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "The custom code is taken",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<UrlMappingDto> createShortUrl(@Valid @RequestBody CreateUrlRequest request,
                                                        @AuthenticationPrincipal UserDetailsImpl user) {
        UrlMappingDto created = urlMappingService.createShortUrl(request, user);
        return ResponseEntity.created(URI.create("/api/urls/" + created.shortUrl())).body(created);
    }

    @GetMapping("/myurls")
    @Operation(summary = "List your links", description = "Newest first. `size` is at most 100.")
    public PageResponse<UrlMappingDto> getUserUrls(@AuthenticationPrincipal UserDetailsImpl user,
                                                   @Parameter(description = "Page number, from 0")
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @Parameter(description = "Links per page, 1 to 100")
                                                   @RequestParam(defaultValue = "20") int size) {
        return urlMappingService.getUrlsByUser(user, page, size);
    }

    @GetMapping("/analytics/{shortUrl}")
    @Operation(summary = "Clicks per day for one link",
            description = "Both dates are included. The range can be at most 366 days.")
    @ApiResponse(responseCode = "400", description = "Invalid dates or range",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Not found, or owned by another user",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public List<ClickEventDto> getUrlAnalytics(@PathVariable String shortUrl,
                                               @Parameter(example = "2026-11-01")
                                               @RequestParam @DateTimeFormat(iso = DATE) LocalDate startDate,
                                               @Parameter(example = "2026-11-30")
                                               @RequestParam @DateTimeFormat(iso = DATE) LocalDate endDate,
                                               @AuthenticationPrincipal UserDetailsImpl user) {
        return urlMappingService.getClickEventsByDate(shortUrl, user, startDate, endDate);
    }

    @GetMapping("/totalClicks")
    @Operation(summary = "Clicks per day across all your links",
            description = "A map from date to clicks. Both dates are included; at most 366 days.")
    @ApiResponse(responseCode = "400", description = "Invalid dates or range",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public Map<LocalDate, Long> getTotalClicksByDate(@Parameter(example = "2026-11-01")
                                                     @RequestParam @DateTimeFormat(iso = DATE) LocalDate startDate,
                                                     @Parameter(example = "2026-11-30")
                                                     @RequestParam @DateTimeFormat(iso = DATE) LocalDate endDate,
                                                     @AuthenticationPrincipal UserDetailsImpl user) {
        return urlMappingService.getTotalClicksByUserAndDate(user, startDate, endDate);
    }

    @GetMapping("/{shortUrl}")
    @Operation(summary = "Get one of your links")
    @ApiResponse(responseCode = "404", description = "Not found, or owned by another user",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public UrlMappingDto getUrl(@PathVariable String shortUrl, @AuthenticationPrincipal UserDetailsImpl user) {
        return urlMappingService.getUrl(shortUrl, user);
    }

    @PatchMapping("/{shortUrl}")
    @Operation(summary = "Change a link", description = "Changes the fields given; others stay as they are.")
    @ApiResponse(responseCode = "400", description = "The URL isn't http or https, or expiresAt is in the past",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Not found, or owned by another user",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public UrlMappingDto updateUrl(@PathVariable String shortUrl,
                                   @Valid @RequestBody UpdateUrlRequest request,
                                   @AuthenticationPrincipal UserDetailsImpl user) {
        return urlMappingService.updateUrl(shortUrl, request, user);
    }

    @DeleteMapping("/{shortUrl}")
    @Operation(summary = "Delete a link", description = "Deletes the link and its click history.")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(responseCode = "404", description = "Not found, or owned by another user",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<Void> deleteUrl(@PathVariable String shortUrl, @AuthenticationPrincipal UserDetailsImpl user) {
        urlMappingService.deleteUrl(shortUrl, user);
        return ResponseEntity.noContent().build();
    }
}
