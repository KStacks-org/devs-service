package org.kstacks.devs.config;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RolesConverterTests {
    private final SecurityProperties properties = new SecurityProperties(
        true,
        false,
        "test-key",
        "kstacks",
        Set.of("DEVS_ADMIN", "ADMIN"),
        Set.of("STUDENT"),
        Set.of("admin-user-id")
    );
    private final SecurityConfiguration.RolesConverter converter = new SecurityConfiguration.RolesConverter(properties);

    @Test
    void convertsCentralRoleAndRealmClaims() {
        var jwt = jwt("student-user", Map.of(
            "roles", List.of("STUDENT"),
            "realm_access", Map.of("roles", List.of("DEVS_ADMIN"))
        ));

        assertThat(converter.convert(jwt).getAuthorities())
            .extracting(GrantedAuthority::getAuthority)
            .containsExactlyInAnyOrder("ROLE_STUDENT", "ROLE_DEVS_ADMIN");
    }

    @Test
    void grantsAdminOnlyToConfiguredCentralSubject() {
        assertThat(converter.convert(jwt("admin-user-id", Map.of())).getAuthorities())
            .extracting(GrantedAuthority::getAuthority)
            .containsExactlyInAnyOrder("ROLE_DEVS_ADMIN", "ROLE_ADMIN");
        assertThat(converter.convert(jwt("regular-user-id", Map.of())).getAuthorities()).isEmpty();
    }

    @Test
    void verifiesTheCentralEs256TokenShape() throws Exception {
        JwtDto jwt = generateJwtDto("access");
        assertThat(jwt.decoder.decode(jwt.token.serialize()).getSubject()).isEqualTo("central-user-id");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "invalid_type_claim", "refresh"})
    void rejectsInvalidTypeClaim(String type) throws Exception {
        JwtDto jwt = generateJwtDto(type);
        assertThatThrownBy(() -> jwt.decoder.decode(jwt.token.serialize()))
                .isInstanceOf(JwtValidationException.class)
                .hasMessageContaining("Expected an access token");
    }

    private Jwt jwt(String subject, Map<String, Object> claims) {
        var now = Instant.now();
        var builder = Jwt.withTokenValue("test-token")
            .header("alg", "ES256")
            .subject(subject)
            .issuedAt(now)
            .expiresAt(now.plusSeconds(300));
        claims.forEach(builder::claim);
        return builder.build();
    }

    private JwtDto generateJwtDto(String type) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));

        KeyPair keys = generator.generateKeyPair();
        ECPublicKey publicKey = (ECPublicKey) keys.getPublic();
        ECPrivateKey privateKey = (ECPrivateKey) keys.getPrivate();

        SecurityProperties configured = new SecurityProperties(
                true,
                false,
                Base64.getEncoder().encodeToString(publicKey.getEncoded()),
                "kstacks-test",
                Set.of("DEVS_ADMIN"),
                Set.of("STUDENT"),
                Set.of()
        );

        SignedJWT token = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.ES256).keyID("access").build(),
                new JWTClaimsSet.Builder()
                        .subject("central-user-id")
                        .issuer("kstacks-test")
                        .issueTime(new Date())
                        .expirationTime(Date.from(Instant.now().plusSeconds(300)))
                        .claim("type", type)
                        .build()
        );

        token.sign(new ECDSASigner(privateKey));

        JwtDecoder decoder = new SecurityConfiguration.JwtSecurity().jwtDecoder(configured);

        return new JwtDto(token, decoder);
    }

    record JwtDto(SignedJWT token, JwtDecoder decoder) {}
}
