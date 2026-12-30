package tn.esprit.eventservice.controller;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

final class EventTestTokens {
    private EventTestTokens() {}

    static RequestPostProcessor admin() {
        return token("admin-1", "ADMIN");
    }

    static RequestPostProcessor customer(String subject) {
        return token(subject, "CUSTOMER");
    }

    private static RequestPostProcessor token(String subject, String role) {
        return jwt().jwt(token -> token.subject(subject))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
