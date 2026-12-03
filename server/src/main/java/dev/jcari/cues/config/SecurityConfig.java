package dev.jcari.cues.config;

import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Browsers and app backends reach the public {@code /v1} endpoints, which check tokens and keys
 * themselves. The support view and its API require a signed-in support rep. The demo page is open
 * only when {@code CUES_DEMO} is on.
 */
@Configuration
class SecurityConfig {

    private static final String CONTENT_SECURITY_POLICY = "default-src 'self'; img-src 'self' data:; "
            + "frame-ancestors 'none'; base-uri 'none'; form-action 'self'";

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, CuesProperties properties, Clock clock) throws Exception {
        http
                // The support API changes things only with PUT and DELETE. Another site can send neither
                // without a CORS preflight, and no origin is allowed on /api. Keep POST out of /api.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new SignInLimit(clock), BasicAuthenticationFilter.class)
                .cors(Customizer.withDefaults())
                .authorizeHttpRequests(auth -> auth
                        // Another site must not make a signed-in rep's browser write to an access log.
                        .requestMatchers(request -> "cross-site".equals(request.getHeader("Sec-Fetch-Site"))
                                && request.getRequestURI().startsWith("/api/")).denyAll()
                        .requestMatchers("/v1/**", "/cues.js", "/healthz", "/error").permitAll()
                        .requestMatchers("/demo", "/demo/**").access((authentication, context) ->
                                new AuthorizationDecision(properties.demo()))
                        .requestMatchers("/", "/support/**", "/api/support/**").authenticated()
                        .anyRequest().denyAll())
                .httpBasic(Customizer.withDefaults())
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_SECURITY_POLICY))
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.NO_REFERRER)));
        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    UserDetailsService supportReps(CuesProperties properties, PasswordEncoder encoder) {
        Map<String, String> logins = new LinkedHashMap<>();
        logins.put(properties.admin().username(), properties.admin().password());
        logins.putAll(properties.repLogins());
        List<UserDetails> users = logins.entrySet().stream()
                .map(login -> User.withUsername(login.getKey())
                        .password(CuesProperties.isHashed(login.getValue()) ? login.getValue() : encoder.encode(login.getValue()))
                        .roles("REP")
                        .build())
                .toList();
        return new InMemoryUserDetailsManager(users);
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(CuesProperties properties) {
        CorsConfiguration steps = new CorsConfiguration();
        steps.setAllowedOrigins(properties.allowedOrigins());
        steps.setAllowedMethods(List.of("POST"));
        steps.setAllowedHeaders(List.of("Content-Type"));
        steps.setMaxAge(Duration.ofHours(1));
        // The script tag loads with crossorigin="anonymous" so its integrity hash can be checked,
        // which needs a CORS header on the script itself.
        CorsConfiguration script = new CorsConfiguration();
        script.setAllowedOrigins(properties.allowedOrigins());
        script.setAllowedMethods(List.of("GET"));
        script.setMaxAge(Duration.ofHours(1));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/v1/steps", steps);
        source.registerCorsConfiguration("/cues.js", script);
        return source;
    }
}
