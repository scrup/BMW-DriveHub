package tn.esprit.eventservice.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthenticatedAuthorizationManager;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.resource.BearerTokenErrors;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

import java.util.Collection;
import java.util.List;
import java.util.Map;

@Configuration
public class EventSecurityConfig {

    @Bean
    SecurityFilterChain eventApi(HttpSecurity http) throws Exception {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            Object realmAccess = jwt.getClaims().get("realm_access");
            if (!(realmAccess instanceof Map<?, ?> access) ||
                    !(access.get("roles") instanceof Collection<?> roles)) {
                return List.of();
            }
            return roles.stream()
                    .filter(role -> "ADMIN".equals(role) || "CUSTOMER".equals(role))
                    .distinct()
                    .<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                    .toList();
        });

        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> {
                    var paths = PathPatternRequestMatcher.withDefaults();
                    requests.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
                            "/actuator/health", "/actuator/info", "/error").permitAll();
                    for (var route : EventAccessPolicy.ROUTES) {
                        var matcher = paths.matcher(route.method(), route.path());
                        switch (route.access()) {
                            case PUBLIC -> requests.requestMatchers(matcher).permitAll();
                            case OPTIONAL -> requests.requestMatchers(matcher).access(AuthorizationManagers.anyOf(
                                    AuthenticatedAuthorizationManager.anonymous(),
                                    AuthorityAuthorizationManager.hasAnyRole("CUSTOMER", "ADMIN")));
                            case CUSTOMER -> requests.requestMatchers(matcher).hasAnyRole("CUSTOMER", "ADMIN");
                            case CALENDAR -> {
                                requests.requestMatchers(request -> matcher.matches(request) && isAllScope(request.getParameter("scope")))
                                        .permitAll();
                                requests.requestMatchers(matcher).hasAnyRole("CUSTOMER", "ADMIN");
                            }
                            case CALENDAR_EXPORT -> {
                                requests.requestMatchers(request -> matcher.matches(request) && isAllScope(request.getParameter("scope")))
                                        .hasRole("ADMIN");
                                requests.requestMatchers(matcher).hasAnyRole("CUSTOMER", "ADMIN");
                            }
                            case ADMIN -> requests.requestMatchers(matcher).hasRole("ADMIN");
                        }
                    }
                    requests.requestMatchers("/api/v1/**").hasRole("ADMIN").anyRequest().denyAll();
                })
                .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(token -> {
                    String subject = token.getSubject();
                    if (subject == null || subject.isBlank() || subject.length() > 64 ||
                            !"Bearer".equals(token.getClaimAsString("typ"))) {
                        throw new OAuth2AuthenticationException(BearerTokenErrors.invalidToken("Invalid Keycloak access token"));
                    }
                    return converter.convert(token);
                })))
                .build();
    }

    private boolean isAllScope(String scope) {
        return scope == null || scope.isBlank() || scope.trim().equalsIgnoreCase("ALL");
    }
}
