package com.url.shortener;

import com.jayway.jsonpath.JsonPath;
import com.url.shortener.models.UrlMapping;
import com.url.shortener.repository.UrlMappingRepository;
import com.url.shortener.service.ClickRecorder;
import com.url.shortener.service.LinkLookupService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "app.clicks.flush-interval=PT1H")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ApiIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ClickRecorder clickRecorder;
    @Autowired
    UrlMappingRepository urlMappingRepository;
    @Autowired
    LinkLookupService linkLookup;

    /** A fresh random signing key for each test run, so no secret is stored in the repository. */
    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        registry.add("security.jwt.secret", () -> Base64.getEncoder().encodeToString(key));
    }

    @Test
    void registerRejectsDuplicatesAndInvalidInput() throws Exception {
        String name = uniqueName();
        register(name).andExpect(status().isCreated()).andExpect(jsonPath("$.username").value(name));
        register(name).andExpect(status().isConflict());

        mvc.perform(post("/api/auth/public/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"x\",\"email\":\"not-an-email\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.username").exists())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void loginWithWrongPasswordReturns401() throws Exception {
        String name = uniqueName();
        register(name).andExpect(status().isCreated());
        mvc.perform(post("/api/auth/public/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json("username", name, "password", "wrong-password")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointsNeedAValidToken() throws Exception {
        mvc.perform(get("/api/urls/myurls")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/urls/myurls").header("Authorization", "Bearer not-a-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shortenRedirectAndCountClicks() throws Exception {
        String token = signUp();
        String code = createLink(token, "https://example.com/some/long/path");

        mvc.perform(get("/" + code))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://example.com/some/long/path"))
                .andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get("/" + code)).andExpect(status().isFound());
        clickRecorder.flush();

        String today = LocalDate.now().toString();
        mvc.perform(get("/api/urls/analytics/" + code).param("startDate", today).param("endDate", today)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].clickDate").value(today))
                .andExpect(jsonPath("$[0].count").value(2));
        mvc.perform(get("/api/urls/totalClicks").param("startDate", today).param("endDate", today)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$['" + today + "']").value(2));
        mvc.perform(get("/api/urls/" + code).header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.clickCount").value(2));
    }

    @Test
    void rejectsNonHttpUrls() throws Exception {
        String token = signUp();
        for (String url : new String[]{"javascript:alert(1)", "ftp://example.com/file", "not a url", "/relative"}) {
            mvc.perform(post("/api/urls/short").header("Authorization", bearer(token))
                            .contentType(MediaType.APPLICATION_JSON).content(json("originalUrl", url)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void unknownCodeReturns404() throws Exception {
        mvc.perform(get("/Unknown1")).andExpect(status().isNotFound());
    }

    @Test
    void usersCannotSeeOrChangeEachOthersLinks() throws Exception {
        String owner = signUp();
        String other = signUp();
        String code = createLink(owner, "https://example.com/private");
        String today = LocalDate.now().toString();

        mvc.perform(get("/api/urls/analytics/" + code).param("startDate", today).param("endDate", today)
                        .header("Authorization", bearer(other)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/urls/" + code).header("Authorization", bearer(other)))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/urls/" + code).header("Authorization", bearer(other)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/urls/myurls").header("Authorization", bearer(other)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void customCodesAreUniqueAndReservedWordsAreBlocked() throws Exception {
        String token = signUp();
        String code = "my-" + UUID.randomUUID().toString().substring(0, 8);

        createWith(token, json("originalUrl", "https://example.com", "customCode", code))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.shortUrl").value(code));
        createWith(token, json("originalUrl", "https://example.com", "customCode", code))
                .andExpect(status().isConflict());
        createWith(token, json("originalUrl", "https://example.com", "customCode", "api"))
                .andExpect(status().isBadRequest());
        createWith(token, json("originalUrl", "https://example.com", "customCode", "bad code!"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void updateAndDeleteALink() throws Exception {
        String token = signUp();
        String code = createLink(token, "https://example.com/old");
        mvc.perform(get("/" + code)).andExpect(header().string("Location", "https://example.com/old"));

        mvc.perform(patch("/api/urls/" + code).header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content(json("originalUrl", "https://example.com/new")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.originalUrl").value("https://example.com/new"));
        mvc.perform(get("/" + code)).andExpect(header().string("Location", "https://example.com/new"));

        mvc.perform(delete("/api/urls/" + code).header("Authorization", bearer(token)))
                .andExpect(status().isNoContent());
        clickRecorder.flush();
        mvc.perform(get("/" + code)).andExpect(status().isNotFound());
    }

    @Test
    void expiredLinksReturn410() throws Exception {
        String token = signUp();
        String code = createLink(token, "https://example.com/soon-gone");

        UrlMapping mapping = urlMappingRepository.findByShortUrl(code).orElseThrow();
        mapping.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        urlMappingRepository.save(mapping);
        linkLookup.evict(code);

        mvc.perform(get("/" + code)).andExpect(status().isGone());
        createWith(token, json("originalUrl", "https://example.com", "expiresAt", "2000-01-01T00:00:00"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void myUrlsIsPaginated() throws Exception {
        String token = signUp();
        for (int i = 0; i < 3; i++) {
            createLink(token, "https://example.com/" + i);
        }
        mvc.perform(get("/api/urls/myurls").param("size", "2").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void analyticsValidatesDates() throws Exception {
        String token = signUp();
        mvc.perform(get("/api/urls/totalClicks").param("startDate", "2026-02-01").param("endDate", "2026-01-01")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/urls/totalClicks").param("startDate", "yesterday").param("endDate", "2026-01-01")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void openApiDocumentIsPublic() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("URL Shortener API"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.paths['/api/urls/short'].post").exists())
                .andExpect(jsonPath("$.paths['/api/auth/public/login'].post.security").isEmpty());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    // --- helpers ---

    private String signUp() throws Exception {
        String name = uniqueName();
        register(name).andExpect(status().isCreated());
        String body = mvc.perform(post("/api/auth/public/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json("username", name, "password", "password-123")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private ResultActions register(String name) throws Exception {
        return mvc.perform(post("/api/auth/public/register").contentType(MediaType.APPLICATION_JSON)
                .content(json("username", name, "email", name + "@example.com", "password", "password-123")));
    }

    private String createLink(String token, String url) throws Exception {
        String body = createWith(token, json("originalUrl", url))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.shortUrl");
    }

    private ResultActions createWith(String token, String json) throws Exception {
        return mvc.perform(post("/api/urls/short").header("Authorization", bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private static String uniqueName() {
        return "user_" + UUID.randomUUID().toString().substring(0, 8);
    }

    /** Builds a flat JSON object from key-value pairs. Values here never contain quotes. */
    private static String json(String... pairs) {
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i < pairs.length; i += 2) {
            if (i > 0) sb.append(',');
            sb.append('"').append(pairs[i]).append("\":\"").append(pairs[i + 1]).append('"');
        }
        return sb.append('}').toString();
    }
}
