package com.nextresultai.comment.adapter.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.security.oauth2.jwt.Jwt;

class KeycloakRolesTest {

    private final KeycloakRoles roles = new KeycloakRoles();

    @Test
    void readsTheRealmRoles() {
        Jwt token = token(Map.of("realm_access", Map.of("roles", List.of("user", "admin"))));

        assertThat(roles.convert(token))
                .extracting("authority").containsExactly("ROLE_user", "ROLE_admin");
    }

    static Stream<Map<String, Object>> withoutRealmRoles() {
        return Stream.of(
                Map.of("scope", "admin"),
                Map.of("realm_access", Map.of()),
                Map.of("realm_access", "admin"),
                Map.of("realm_access", Map.of("roles", "admin")));
    }

    @ParameterizedTest
    @MethodSource("withoutRealmRoles")
    void givesNoRolesWithoutRealmRoles(Map<String, Object> claims) {
        assertThat(roles.convert(token(claims))).isEmpty();
    }

    private static Jwt token(Map<String, Object> claims) {
        return Jwt.withTokenValue("token").header("alg", "none").subject("id")
                .claims(all -> all.putAll(claims)).build();
    }
}
