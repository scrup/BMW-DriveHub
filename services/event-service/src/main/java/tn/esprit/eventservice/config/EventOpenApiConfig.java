package tn.esprit.eventservice.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;

import java.util.List;

@Configuration
public class EventOpenApiConfig {
    private static final String BEARER = "keycloakBearer";

    @Bean
    OpenAPI eventOpenApi() {
        return new OpenAPI()
                .info(new Info().title("BMW DriveHub Event API"))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")));
    }

    @Bean
    OpenApiCustomizer documentEventAccess() {
        return api -> api.getPaths().forEach((path, item) -> item.readOperationsMap().forEach((method, operation) -> {
            if (!path.startsWith("/api/v1/")) return;
            var access = EventAccessPolicy.forOperation(HttpMethod.valueOf(method.name()), path);
            if (access == EventAccessPolicy.Access.PUBLIC) return;

            var bearer = new SecurityRequirement().addList(BEARER);
            operation.setSecurity(switch (access) {
                case OPTIONAL, CALENDAR -> List.of(new SecurityRequirement(), bearer);
                default -> List.of(bearer);
            });
            var rule = switch (access) {
                case ADMIN -> "Requires ADMIN.";
                case CUSTOMER -> "Requires CUSTOMER or ADMIN.";
                case OPTIONAL -> "Public. An optional CUSTOMER or ADMIN token personalizes the response.";
                case CALENDAR -> "Public for scope ALL. Personal scopes require CUSTOMER or ADMIN.";
                case CALENDAR_EXPORT -> "Scope ALL requires ADMIN. Personal scopes require CUSTOMER or ADMIN.";
                case PUBLIC -> "";
            };
            var description = operation.getDescription();
            operation.setDescription(description == null ? rule : description + "\n\n" + rule);
            operation.getResponses().putIfAbsent("401", new ApiResponse().description("Missing or invalid access token"));
            operation.getResponses().putIfAbsent("403", new ApiResponse().description("Insufficient realm role"));
        }));
    }
}
