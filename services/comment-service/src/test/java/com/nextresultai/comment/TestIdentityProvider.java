package com.nextresultai.comment;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.nextresultai.comment.domain.User;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Takes the place of Keycloak: it signs tokens and serves the public key. So the tests also check
 * how the service validates a token.
 */
final class TestIdentityProvider {

    private static final String ISSUER = "http://localhost:18081/realms/nextresultai";

    private final RSAKey key = newKey();
    private final HttpServer server;

    TestIdentityProvider() throws IOException {
        byte[] keys = new JWKSet(key.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/certs", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, keys.length);
            try (var body = exchange.getResponseBody()) {
                body.write(keys);
            }
        });
        server.start();
    }

    String jwkSetUri() {
        return "http://localhost:" + server.getAddress().getPort() + "/certs";
    }

    void stop() {
        server.stop(0);
    }

    /** A valid token, with the same claims as a real one. */
    String tokenOf(User user) {
        return tokenOf(user, claims -> { });
    }

    /** A token with changed claims. */
    String tokenOf(User user, Consumer<JWTClaimsSet.Builder> change) {
        return sign(key, user, change);
    }

    /** A token with the id of the right key, but signed with another one. */
    String forgedTokenOf(User user) {
        return sign(newKey(), user, claims -> { });
    }

    private static String sign(RSAKey key, User user, Consumer<JWTClaimsSet.Builder> change) {
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience("nextresultai-api")
                .subject(user.id())
                .claim("preferred_username", user.name())
                .claim("realm_access", Map.of(
                        "roles", user.admin() ? List.of("user", "admin") : List.of("user")))
                .expirationTime(Date.from(Instant.now().plusSeconds(300)));
        change.accept(claims);
        SignedJWT token = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("test").build(), claims.build());
        try {
            token.sign(new RSASSASigner(key));
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
        return token.serialize();
    }

    private static RSAKey newKey() {
        try {
            return new RSAKeyGenerator(2048).keyID("test").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
