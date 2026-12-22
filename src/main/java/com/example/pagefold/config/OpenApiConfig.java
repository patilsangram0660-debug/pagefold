package com.example.pagefold.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    private static final String SCHEME = "bearerAuth";

    // Adds an "Authorize" button to Swagger UI so protected endpoints can be tried with a JWT
    @Bean
    public OpenAPI pagefoldApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Pagefold Bookstore API")
                        .version("1.0.0")
                        .description("Sign in with POST /api/auth/login, click Authorize and paste the token."))
                .components(new Components().addSecuritySchemes(SCHEME,
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(SCHEME));
    }
}
