package org.kstacks.devs.config;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@Profile("production")
public class ProductionSecurityGuard {
    public ProductionSecurityGuard(SecurityProperties properties) {
        List<String> errors = new ArrayList<>(4);
        if (!properties.jwtEnabled()) {
            errors.add("DEVS_JWT_ENABLED must be set to true");
        }
        if (properties.allowInsecureAdmin()) {
            errors.add("DEVS_ALLOW_INSECURE_ADMIN must be set to false");
        }
        if (properties.publicKey().isBlank()) {
            errors.add("DEVS_JWT_PUBLIC_KEY is required");
        }
        if (properties.issuer().isBlank()) {
            errors.add("DEVS_JWT_ISSUER is required");
        }
        if (!errors.isEmpty()) {
            throw new IllegalStateException(
                    "Invalid production security configuration: " + String.join("; ", errors)
            );
        }
    }
}
