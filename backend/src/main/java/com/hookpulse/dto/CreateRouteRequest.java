package com.hookpulse.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateRouteRequest(
        @NotBlank(message = "Name is required")
        @Size(max = 120, message = "Name must be at most 120 characters")
        String name,

        @Size(max = 100, message = "Route key must be at most 100 characters")
        @Pattern(
                regexp = "^$|^[a-z0-9]+(?:-[a-z0-9]+)*$",
                message = "Route key must be lowercase alphanumeric words separated by hyphens"
        )
        String routeKey,

        @NotBlank(message = "Target URL is required")
        @Pattern(
                regexp = "^https?://.+",
                message = "Target URL must start with http:// or https://"
        )
        String targetUrl,

        String signingSecret,

        @Min(value = 0, message = "Max retries must be 0 or greater")
        @Max(value = 20, message = "Max retries must be 20 or less")
        Integer maxRetries
) {
}
