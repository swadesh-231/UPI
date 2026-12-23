package com.upi.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Swagger UI is the front page of this project. */
@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "Offline Payment Mesh",
                version = "v1",
                description = "Payments that travel phone to phone without internet and settle exactly once. "
                        + "Demo flow: POST simulator/payments, POST simulator/rounds, POST simulator/uploads. "
                        + "This is a simulation; no real money and no connection to NPCI or any bank."),
        security = @SecurityRequirement(name = "operator"))
@SecurityScheme(name = "operator", type = SecuritySchemeType.HTTP, scheme = "basic")
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addRedirectViewController("/", "/swagger-ui.html");
    }
}
