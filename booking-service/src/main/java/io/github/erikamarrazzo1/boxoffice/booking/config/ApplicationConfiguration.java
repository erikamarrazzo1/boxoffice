package io.github.erikamarrazzo1.boxoffice.booking.config;

import java.time.Clock;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import io.github.erikamarrazzo1.boxoffice.booking.application.BookingProperties;

@Configuration(proxyBeanMethods = false)
@OpenAPIDefinition(info = @Info(title = "booking-service", version = "v1"), security = @SecurityRequirement(name = "bearer"))
@EnableScheduling
@EnableConfigurationProperties(BookingProperties.class)
class ApplicationConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

}
