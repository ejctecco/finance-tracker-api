package com.ejctecco.finance.config;

import com.ejctecco.finance.auth.AuthController;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.List;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    public static final String BEARER_SCHEME = "bearerAuth";

    /** The global Bearer requirement must not apply to the public /api/auth endpoints. */
    @Bean
    public OperationCustomizer publicAuthEndpoints() {
        return (operation, handlerMethod) -> {
            if (AuthController.class.isAssignableFrom(handlerMethod.getBeanType())) {
                operation.setSecurity(List.of()); // serialized as "security": []
            }
            return operation;
        };
    }

    @Bean
    public OpenAPI financeOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Finance Tracker API")
                        .description("Personal finance tracker: accounts, categories, transactions, budgets and reports.")
                        .version("v1"))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }
}
