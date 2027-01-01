package com.nextresultai.comment.adapter.security;

import static com.nextresultai.comment.adapter.security.KeycloakRoles.ADMIN;
import static com.nextresultai.comment.adapter.security.KeycloakRoles.USER;

import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Who may call what. Every request with a token is checked on its own, so there are no sessions.
 *
 * <p>Spring Boot creates the decoder from {@code application.yml}. It checks the signature, the
 * lifetime, {@code iss} and {@code aud}.
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {

    public static final String USERNAME_CLAIM = "preferred_username";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) {
        JwtAuthenticationConverter authentication = new JwtAuthenticationConverter();
        authentication.setJwtGrantedAuthoritiesConverter(new KeycloakRoles());
        // They set the status and the header WWW-Authenticate. The body comes from the same place as
        // that of all other errors: CommentExceptionHandler.
        BearerTokenAuthenticationEntryPoint unauthorized = new BearerTokenAuthenticationEntryPoint();
        BearerTokenAccessDeniedHandler forbidden = new BearerTokenAccessDeniedHandler();

        return http
                .authorizeHttpRequests(requests -> requests
                        // The error page of a request that was already checked.
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/comments").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/comments").hasRole(USER)
                        // DeleteComment checks that it is the author or an administrator.
                        .requestMatchers(HttpMethod.DELETE, "/api/comments/*")
                        .hasAnyRole(USER, ADMIN)
                        .requestMatchers(HttpMethod.GET, "/actuator/health",
                                "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .anyRequest().denyAll())
                .oauth2ResourceServer(server -> server
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(authentication))
                        .authenticationEntryPoint((request, response, e) -> {
                            unauthorized.commence(request, response, e);
                            errors.resolveException(request, response, null, e);
                        })
                        .accessDeniedHandler((request, response, e) -> {
                            forbidden.handle(request, response, e);
                            errors.resolveException(request, response, null, e);
                        }))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // A browser never sends the token by itself, as it does with a cookie. So another
                // website cannot send a request in the name of the user.
                .csrf(AbstractHttpConfigurer::disable)
                .build();
    }

    /** Spring Boot adds these to its own checks. Without both claims, a comment has no author. */
    @Bean
    OAuth2TokenValidator<Jwt> subjectValidator() {
        return new JwtClaimValidator<String>(JwtClaimNames.SUB, StringUtils::hasText);
    }

    @Bean
    OAuth2TokenValidator<Jwt> usernameValidator() {
        return new JwtClaimValidator<String>(USERNAME_CLAIM, StringUtils::hasText);
    }
}
