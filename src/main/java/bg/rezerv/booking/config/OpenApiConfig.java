package bg.rezerv.booking.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** OpenAPI 3 за резервациите. Try it out през gateway ползва сървър localhost:8080/api. */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI bookingOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("rezerv-booking")
                        .version("v1")
                        .description("Свободни часове, запазване и график."))
                .servers(List.of(
                        new Server().url("http://localhost:8080/api").description("През gateway"),
                        new Server().url("http://localhost:8083").description("Директно към booking")))
                .components(new Components().addSecuritySchemes("bearer", bearer()));
    }

    private static SecurityScheme bearer() {
        return new SecurityScheme()
                .type(SecurityScheme.Type.HTTP)
                .scheme("bearer")
                .bearerFormat("JWT")
                .description("Access token от POST /api/auth/login");
    }
}
