package com.whrm.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.whrm.config.RateLimitFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.test.context.ActiveProfiles;

/** Integration tests for auth endpoints using H2 in-memory datasource. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class AuthIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private AuthService authService;

    @Autowired
    private com.whrm.users.UserRepository userRepository;

    @Autowired
    private RateLimitFilter rateLimitFilter;

    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        rateLimitFilter.clearBuckets();
        rest.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private String baseUrl(String path) {
        return "http://localhost:" + port + path;
    }

    private HttpHeaders jsonHeaders() {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        return h;
    }

    private ResponseEntity<String> post(String path, String body) {
        return rest.exchange(baseUrl(path), HttpMethod.POST,
                new HttpEntity<>(body, jsonHeaders()), String.class);
    }

    private ResponseEntity<String> post(String path, String body, HttpHeaders headers) {
        return rest.exchange(baseUrl(path), HttpMethod.POST,
                new HttpEntity<>(body, headers), String.class);
    }

    private ResponseEntity<String> get(String path, String bearerToken) {
        HttpHeaders h = jsonHeaders();
        if (bearerToken != null) {
            h.setBearerAuth(bearerToken);
        }
        return rest.exchange(baseUrl(path), HttpMethod.GET,
                new HttpEntity<>(h), String.class);
    }

    /** Force email_verified=true in DB so login can proceed. */
    private void forceVerify(String email) {
        userRepository.findByEmail(email).ifPresent(user -> {
            user.setEmailVerified(true);
            user.setEmailVerificationToken(null);
            user.setEmailVerificationExpiresAt(null);
            userRepository.save(user);
        });
    }

    private String extractCookieValue(String setCookieHeader, String cookieName) {
        if (setCookieHeader == null) {
            return null;
        }
        for (String part : setCookieHeader.split(";")) {
            String trimmed = part.trim();
            if (trimmed.startsWith(cookieName + "=")) {
                return trimmed.substring(cookieName.length() + 1);
            }
        }
        return null;
    }

    // ── Test 1: register with valid data → 201 ────────────────────────────────

    @Test
    void registerWithValidData_returns201() throws Exception {
        String body = """
                {"email":"valid1@test.com","password":"Str0ng@Pass!1","role":"PATIENT"}
                """.trim();
        ResponseEntity<String> resp = post("/api/v1/auth/register", body);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode json = mapper.readTree(resp.getBody());
        assertThat(json.get("email").asText()).isEqualTo("valid1@test.com");
        assertThat(json.get("role").asText()).isEqualTo("PATIENT");
    }

    // ── Test 2: duplicate email → 409 ─────────────────────────────────────────

    @Test
    void registerWithDuplicateEmail_returns409() {
        String body = """
                {"email":"dup@test.com","password":"Str0ng@Pass!1","role":"PATIENT"}
                """.trim();
        post("/api/v1/auth/register", body);
        ResponseEntity<String> resp = post("/api/v1/auth/register", body);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    // ── Test 3: weak password → 422 ───────────────────────────────────────────

    @Test
    void registerWithWeakPassword_returns422() {
        String body = """
                {"email":"weak@test.com","password":"weak","role":"PATIENT"}
                """.trim();
        ResponseEntity<String> resp = post("/api/v1/auth/register", body);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    // ── Test 4: login success → 200 + token + cookie ──────────────────────────

    @Test
    void loginWithCorrectCredentials_returns200WithToken() throws Exception {
        String email = "login.ok@test.com";
        post("/api/v1/auth/register",
                """
                {"email":"%s","password":"Str0ng@Pass!1","role":"PATIENT"}
                """.formatted(email).trim());
        forceVerify(email);

        ResponseEntity<String> resp = post("/api/v1/auth/login",
                """
                {"email":"%s","password":"Str0ng@Pass!1"}
                """.formatted(email).trim());

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode json = mapper.readTree(resp.getBody());
        assertThat(json.get("accessToken").asText()).isNotBlank();
        assertThat(resp.getHeaders().getFirst("Set-Cookie")).contains("refresh_token");
    }

    // ── Test 5: wrong password → 401 ──────────────────────────────────────────

    @Test
    void loginWithWrongPassword_returns401() throws Exception {
        String email = "login.bad@test.com";
        post("/api/v1/auth/register",
                """
                {"email":"%s","password":"Str0ng@Pass!1","role":"PATIENT"}
                """.formatted(email).trim());
        forceVerify(email);

        ResponseEntity<String> resp = post("/api/v1/auth/login",
                """
                {"email":"%s","password":"WrongPass@99"}
                """.formatted(email).trim());

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    // ── Test 6: 5 failures → locked → 403 ────────────────────────────────────

    @Test
    void loginAfterFiveFailures_returns403Locked() throws Exception {
        String email = "lockout@test.com";
        post("/api/v1/auth/register",
                """
                {"email":"%s","password":"Str0ng@Pass!1","role":"PATIENT"}
                """.formatted(email).trim());
        forceVerify(email);

        String badBody = """
                {"email":"%s","password":"WrongPass@99"}
                """.formatted(email).trim();
        for (int i = 0; i < 5; i++) {
            post("/api/v1/auth/login", badBody);
        }

        HttpHeaders nextIp = jsonHeaders();
        nextIp.set("X-Forwarded-For", "10.0.0.99");
        ResponseEntity<String> resp = post("/api/v1/auth/login", badBody, nextIp);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    // ── Test 7: refresh valid cookie → 200 new token ─────────────────────────

    @Test
    void refreshWithValidCookie_returns200NewToken() throws Exception {
        String email = "refresh.ok@test.com";
        post("/api/v1/auth/register",
                """
                {"email":"%s","password":"Str0ng@Pass!1","role":"PATIENT"}
                """.formatted(email).trim());
        forceVerify(email);

        ResponseEntity<String> loginResp = post("/api/v1/auth/login",
                """
                {"email":"%s","password":"Str0ng@Pass!1"}
                """.formatted(email).trim());
        String setCookie = loginResp.getHeaders().getFirst("Set-Cookie");
        String cookieValue = extractCookieValue(setCookie, "refresh_token");

        HttpHeaders headers = jsonHeaders();
        headers.add("Cookie", "refresh_token=" + cookieValue);
        ResponseEntity<String> refreshResp = post("/api/v1/auth/refresh", "", headers);

        assertThat(refreshResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode json = mapper.readTree(refreshResp.getBody());
        assertThat(json.get("accessToken").asText()).isNotBlank();
    }

    // ── Test 8: reuse detection → 401 ─────────────────────────────────────────

    @Test
    void refreshReuseDetection_returns401AndRevokesFamily() throws Exception {
        String email = "reuse@test.com";
        post("/api/v1/auth/register",
                """
                {"email":"%s","password":"Str0ng@Pass!1","role":"PATIENT"}
                """.formatted(email).trim());
        forceVerify(email);

        ResponseEntity<String> loginResp = post("/api/v1/auth/login",
                """
                {"email":"%s","password":"Str0ng@Pass!1"}
                """.formatted(email).trim());
        String originalCookie = extractCookieValue(
                loginResp.getHeaders().getFirst("Set-Cookie"), "refresh_token");

        // First refresh — consume original
        HttpHeaders h1 = jsonHeaders();
        h1.add("Cookie", "refresh_token=" + originalCookie);
        ResponseEntity<String> first = post("/api/v1/auth/refresh", "", h1);
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.OK);

        // Reuse original — should be 401
        HttpHeaders h2 = jsonHeaders();
        h2.add("Cookie", "refresh_token=" + originalCookie);
        ResponseEntity<String> reuse = post("/api/v1/auth/refresh", "", h2);
        assertThat(reuse.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    // ── Test 9: protected endpoint, no token → 401 ───────────────────────────

    @Test
    void accessProtectedEndpointWithValidToken_returns401WhenNoToken() {
        ResponseEntity<String> resp = get("/api/v1/patients/me/profile", null);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    // ── Test 10: rate limit on login → 429 after 6th attempt ─────────────────

    @Test
    void rateLimitLogin_returns429AfterLimit() throws Exception {
        String email = "ratelimit@test.com";
        post("/api/v1/auth/register",
                """
                {"email":"%s","password":"Str0ng@Pass!1","role":"PATIENT"}
                """.formatted(email).trim());
        forceVerify(email);

        String badBody = """
                {"email":"%s","password":"WrongPass@99"}
                """.formatted(email).trim();

        ResponseEntity<String> lastResp = null;
        for (int i = 0; i < 6; i++) {
            lastResp = post("/api/v1/auth/login", badBody);
        }
        assertThat(lastResp.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }
}
