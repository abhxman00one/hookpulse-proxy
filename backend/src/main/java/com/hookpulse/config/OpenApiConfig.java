package com.hookpulse.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    private static final String API_KEY_SCHEME = "ApiKeyAuth";

    @Bean
    public OpenAPI hookPulseOpenAPI(@Value("${server.port:9081}") int serverPort) {
        return new OpenAPI()
                .info(new Info()
                        .title("HookPulse API")
                        .version("0.1.0")
                        .description("Lightweight Webhook Inspector & Auto-Retry Proxy"))
                .servers(List.of(
                        new Server()
                                .url("http://localhost:" + serverPort)
                                .description("Local HookPulse server")
                ))
                .components(new Components()
                        .addSecuritySchemes(API_KEY_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("X-API-Key")
                                .description("Optional API key (required when HOOKPULSE_API_KEY is set)")))
                .addSecurityItem(new SecurityRequirement().addList(API_KEY_SCHEME));
    }
}
