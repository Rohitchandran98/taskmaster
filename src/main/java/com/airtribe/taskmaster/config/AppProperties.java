package com.airtribe.taskmaster.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// Settings under taskmaster.* in application.yml
@Validated
@ConfigurationProperties(prefix = "taskmaster")
public record AppProperties(@Valid @NotNull Jwt jwt,
                            @Valid @NotNull Storage storage,
                            @Valid @NotNull Notifications notifications) {

    // secret is a base64 HMAC key (at least 256 bits)
    public record Jwt(@NotBlank String secret, @NotNull Duration ttl, @NotBlank String issuer) {
    }

    public record Storage(@NotBlank String dir) {
    }

    public record Notifications(@NotNull Duration emitterTimeout, @NotNull Duration heartbeatInterval) {
    }
}
