package com.fitconnect.web;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/** Describes the API on the Swagger page, which exists only when API_DOCS=true. */
@Configuration
@ConditionalOnProperty("springdoc.api-docs.enabled")
public class ApiDocsConfig {

    private static final String LOGIN = "login";

    /**
     * The server is "/", the address in the visitor's browser. Left alone, the page would send its calls to this
     * service's own address, which refuses everything that does not come through the gateway.
     */
    @Bean
    OpenAPI apiDescription() {
        return new OpenAPI()
                .info(new Info().title("FitConnect").version("2.0.0").description(
                        "Classes, bookings, payments, membership and the assistant. Accounts and logins are in the "
                        + "profile service. To try a call that needs a login, press Authorize and paste the "
                        + "token that POST /api/auth/login returns."))
                .servers(List.of(new Server().url("/")))
                .components(new Components().addSecuritySchemes(LOGIN, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(LOGIN));
    }
}
