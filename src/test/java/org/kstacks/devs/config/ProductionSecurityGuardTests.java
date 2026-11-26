package org.kstacks.devs.config;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductionSecurityGuardTests {

    @Test
    void allowsValidProductionSecurityConfiguration() {
        SecurityProperties properties = new SecurityProperties(
            true,
            false,
            "valid-public-key",
            "https://auth.kstacks.org",
            Set.of("DEVS_ADMIN", "ADMIN"),
            Set.of("STUDENT"),
            Set.of()
        );

        assertThatCode(() -> new ProductionSecurityGuard(properties))
            .doesNotThrowAnyException();
    }

    @Test
    void rejectsDisabledJwt() {
        SecurityProperties properties = new SecurityProperties(
            false,
            false,
            "valid-public-key",
            "https://auth.kstacks.org",
            Set.of("DEVS_ADMIN"),
            Set.of("STUDENT"),
            Set.of()
        );

        assertThatThrownBy(() -> new ProductionSecurityGuard(properties))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("DEVS_JWT_ENABLED must be set to true");
    }

    @Test
    void rejectsEnabledInsecureAdmin() {
        SecurityProperties properties = new SecurityProperties(
            true,
            true,
            "valid-public-key",
            "https://auth.kstacks.org",
            Set.of("DEVS_ADMIN"),
            Set.of("STUDENT"),
            Set.of()
        );

        assertThatThrownBy(() -> new ProductionSecurityGuard(properties))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("DEVS_ALLOW_INSECURE_ADMIN must be set to false");
    }

    @Test
    void rejectsMissingPublicKey() {
        SecurityProperties properties = new SecurityProperties(
            true,
            false,
            "   ",
            "https://auth.kstacks.org",
            Set.of("DEVS_ADMIN"),
            Set.of("STUDENT"),
            Set.of()
        );

        assertThatThrownBy(() -> new ProductionSecurityGuard(properties))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("DEVS_JWT_PUBLIC_KEY is required")
            .hasMessageNotContaining("DEVS_JWT_ISSUER");
    }

    @Test
    void rejectsMissingIssuer() {
        SecurityProperties properties = new SecurityProperties(
            true,
            false,
            "valid-public-key",
            "",
            Set.of("DEVS_ADMIN"),
            Set.of("STUDENT"),
            Set.of()
        );

        assertThatThrownBy(() -> new ProductionSecurityGuard(properties))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("DEVS_JWT_ISSUER is required")
            .hasMessageNotContaining("DEVS_JWT_PUBLIC_KEY");
    }

    @Test
    void reportsAllViolationsTogether() {
        SecurityProperties properties = new SecurityProperties(
            false,
            true,
            "",
            null,
            Set.of("DEVS_ADMIN"),
            Set.of("STUDENT"),
            Set.of()
        );

        assertThatThrownBy(() -> new ProductionSecurityGuard(properties))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("DEVS_JWT_ENABLED must be set to true")
            .hasMessageContaining("DEVS_ALLOW_INSECURE_ADMIN must be set to false")
            .hasMessageContaining("DEVS_JWT_PUBLIC_KEY is required")
            .hasMessageContaining("DEVS_JWT_ISSUER is required");
    }
}
