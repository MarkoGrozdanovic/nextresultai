package com.nextresultai.comment.adapter.security;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Reads the roles of a user from {@code realm_access.roles}, where Keycloak puts them. The role
 * {@code admin} becomes {@code ROLE_admin}, as Spring Security expects it.
 */
public class KeycloakRoles implements Converter<Jwt, Collection<GrantedAuthority>> {

    public static final String USER = "user";
    public static final String ADMIN = "admin";

    private static final String PREFIX = "ROLE_";

    /** The name that Spring Security gives to a role. */
    public static GrantedAuthority authority(String role) {
        return new SimpleGrantedAuthority(PREFIX + role);
    }

    /** A token without roles, or with a claim of another type, gives no roles and no error. */
    @Override
    public Collection<GrantedAuthority> convert(Jwt token) {
        if (token.getClaims().get("realm_access") instanceof Map<?, ?> access
                && access.get("roles") instanceof Collection<?> roles) {
            return roles.stream()
                    .filter(String.class::isInstance)
                    .map(role -> authority((String) role))
                    .toList();
        }
        return List.of();
    }
}
