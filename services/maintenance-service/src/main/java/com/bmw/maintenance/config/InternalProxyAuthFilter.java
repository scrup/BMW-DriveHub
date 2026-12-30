package com.bmw.maintenance.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Set;

import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Validates internal gateway identity headers on /api/maintenance routes when
 * MAINTENANCE_AUTH_MODE=proxy. Intentionally not annotated as a Spring bean so
 * Spring Boot cannot register it a second time as a servlet filter.
 */
public class InternalProxyAuthFilter extends OncePerRequestFilter {

    public static final String HEADER_SECRET = "X-Internal-Auth-Secret";
    public static final String HEADER_CLIENT_ID = "X-Authenticated-Client-Id";
    public static final String HEADER_ROLE = "X-Authenticated-Role";
    private static final String HEADER_AUTHORIZATION = "Authorization";

    private static final int MAX_CLIENT_ID_LENGTH = 100;
    private static final Set<String> ALLOWED_ROLES = Set.of("ADMIN", "CUSTOMER", "TECHNICIEN");

    private final byte[] expectedSecretDigest;

    public InternalProxyAuthFilter(byte[] expectedSecretDigest) {
        if (expectedSecretDigest == null || expectedSecretDigest.length == 0) {
            throw new IllegalStateException("Proxy secret digest is required in proxy auth mode");
        }
        this.expectedSecretDigest = expectedSecretDigest.clone();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        if (path == null || path.isEmpty()) {
            String uri = request.getRequestURI();
            String contextPath = request.getContextPath();
            path = (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath))
                    ? uri.substring(contextPath.length())
                    : uri;
        }
        return !"/api/maintenance".equals(path) && !path.startsWith("/api/maintenance/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        List<String> secretHeaders = getHeaderValues(request, HEADER_SECRET);
        List<String> clientIdHeaders = getHeaderValues(request, HEADER_CLIENT_ID);
        List<String> roleHeaders = getHeaderValues(request, HEADER_ROLE);

        boolean anyInternalHeader = !secretHeaders.isEmpty()
                || !clientIdHeaders.isEmpty()
                || !roleHeaders.isEmpty();

        if (!anyInternalHeader) {
            filterChain.doFilter(request, response);
            return;
        }

        List<String> authHeaders = getHeaderValues(request, HEADER_AUTHORIZATION);
        if (!authHeaders.isEmpty()) {
            rejectUnauthorized(response);
            return;
        }

        if (secretHeaders.size() != 1 || clientIdHeaders.size() != 1 || roleHeaders.size() != 1) {
            rejectUnauthorized(response);
            return;
        }

        String providedSecret = secretHeaders.get(0);
        if (providedSecret == null || providedSecret.isEmpty()) {
            rejectUnauthorized(response);
            return;
        }

        byte[] providedDigest = MaintenanceAuthProperties.sha256(providedSecret);
        if (!MessageDigest.isEqual(providedDigest, expectedSecretDigest)) {
            rejectUnauthorized(response);
            return;
        }

        String clientId = clientIdHeaders.get(0);
        String role = roleHeaders.get(0);

        if (!isValidClientId(clientId) || !isValidRole(role)) {
            rejectUnauthorized(response);
            return;
        }

        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(
                        clientId,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + role)));

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);

        filterChain.doFilter(request, response);
    }

    private static List<String> getHeaderValues(HttpServletRequest request, String name) {
        Enumeration<String> values = request.getHeaders(name);
        if (values == null) {
            return List.of();
        }
        return Collections.list(values);
    }

    private static boolean isValidClientId(String clientId) {
        if (clientId == null || clientId.isEmpty() || clientId.length() > MAX_CLIENT_ID_LENGTH) {
            return false;
        }
        for (int i = 0; i < clientId.length(); i++) {
            char ch = clientId.charAt(i);
            if (ch <= 0x20 || ch >= 0x7F || ch == ',' || ch == ';') {
                return false;
            }
        }
        return true;
    }

    private static boolean isValidRole(String role) {
        return role != null && ALLOWED_ROLES.contains(role);
    }

    private static void rejectUnauthorized(HttpServletResponse response) throws IOException {
        SecurityContextHolder.clearContext();
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write(
                "{\"type\":\"about:blank\",\"title\":\"Unauthorized\",\"status\":401,"
                        + "\"detail\":\"Invalid or missing internal authentication\"}");
    }
}
