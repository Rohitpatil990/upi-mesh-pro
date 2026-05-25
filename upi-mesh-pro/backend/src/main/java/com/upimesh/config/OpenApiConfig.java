package com.upimesh.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.Components;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 3 / Swagger UI configuration.
 * Visit /swagger-ui.html for interactive API exploration.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI upiMeshOpenAPI() {
        final String securitySchemeName = "bearerAuth";
        return new OpenAPI()
                .info(new Info()
                        .title("UPI Mesh Pro — Offline-First Payment API")
                        .description("""
                                Production-grade offline-first UPI payment infrastructure.

                                **Features:**
                                * Bluetooth/WiFi-Direct mesh networking with multi-hop forwarding
                                * Hybrid RSA-2048 + AES-256-GCM end-to-end encryption
                                * Idempotent settlement (atomic compare-and-set on ciphertext hash)
                                * Intelligent retry engine with exponential backoff & jitter
                                * Real-time fraud detection & device trust scoring
                                * Dijkstra/BFS-based smart route optimization
                                """)
                        .version("1.0.0")
                        .contact(new Contact().name("UPI Mesh Engineering"))
                        .license(new License().name("MIT")))
                .addSecurityItem(new SecurityRequirement().addList(securitySchemeName))
                .components(new Components().addSecuritySchemes(securitySchemeName,
                        new SecurityScheme()
                                .name(securitySchemeName)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
