package com.wiremit.transfers.common;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.context.annotation.Configuration;

/** Title and description for the generated spec at /v3/api-docs and Swagger UI at /swagger-ui.html. */
@Configuration
@OpenAPIDefinition(info = @Info(
        title = "Wiremit Transfers API",
        version = "v1",
        description = "Send USD to saved recipients. Fee: 3% of the amount, rounded half-up to cents, "
                + "minimum USD 2.00. Errors are RFC 7807 problem details; field errors are in `errors`."))
public class OpenApiConfig {
}
