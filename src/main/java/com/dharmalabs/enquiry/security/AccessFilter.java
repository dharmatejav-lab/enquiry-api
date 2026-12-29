package com.dharmalabs.enquiry.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Every request needs the API key except creating an enquiry, which is rate limited instead, the health check and,
 * when they are switched on, the API docs. Paths are matched strictly, so anything added later is protected.
 */
@Component
public class AccessFilter extends OncePerRequestFilter {

    static final String HEADER = "X-API-Key";

    private static final Pattern USABLE_KEY = Pattern.compile("[\\x21-\\x7E]{32,}");

    // Not a prefix match: the path is as the caller sent it, so "/swagger-ui/../api/..." must not count.
    private static final Pattern DOCS_PATH = Pattern.compile(
            "/swagger-ui\\.html|/swagger-ui/[A-Za-z0-9][A-Za-z0-9._-]*|/v3/api-docs|/v3/api-docs/swagger-config");

    private final byte[] keyHash;
    private final CreateRateLimiter limiter;
    private final ObjectMapper json;
    private final boolean docs;

    public AccessFilter(@Value("${app.api-key:}") String apiKey,
                        @Value("${app.rate-limit.per-client-per-minute:10}") int perClient,
                        @Value("${app.rate-limit.global-per-minute:60}") int global,
                        @Value("${app.docs.enabled:false}") boolean docs,
                        ObjectMapper json) {
        if (!USABLE_KEY.matcher(apiKey).matches()) {
            // Never put the value in the message: it ends up in logs.
            throw new IllegalStateException(
                    "Set API_KEY to at least 32 visible characters with no spaces. The README shows how.");
        }
        this.keyHash = sha256(apiKey);
        this.limiter = new CreateRateLimiter(perClient, global, System::nanoTime);
        this.json = json;
        this.docs = docs;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String method = request.getMethod();
        String path = request.getRequestURI().substring(request.getContextPath().length());

        if (method.equals("POST") && path.equals("/api/v1/enquiries")) {
            // The address of the connection itself. X-Forwarded-For is ignored because callers can fake it.
            long wait = limiter.tryAcquire(request.getRemoteAddr());
            if (wait > 0) {
                response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(wait));
                reject(request, response, HttpStatus.TOO_MANY_REQUESTS,
                        "Too many enquiries. Try again in " + wait + " seconds.");
                return;
            }
        } else if (!isOpen(method, path) && !hasKey(request)) {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "ApiKey");
            reject(request, response, HttpStatus.UNAUTHORIZED, "A valid X-API-Key header is required.");
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean isOpen(String method, String path) {
        return method.equals("GET")
                && (path.equals("/actuator/health") || docs && DOCS_PATH.matcher(path).matches());
    }

    private boolean hasKey(HttpServletRequest request) {
        String given = request.getHeader(HEADER);
        // Comparing hashes takes the same time however much of the key is right, whatever its length.
        return given != null && MessageDigest.isEqual(keyHash, sha256(given));
    }

    private void reject(HttpServletRequest request, HttpServletResponse response, HttpStatus status, String detail)
            throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setInstance(URI.create(request.getRequestURI()));
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(response.getOutputStream(), problem);
    }

    private static byte[] sha256(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required on every Java platform", e);
        }
    }
}
