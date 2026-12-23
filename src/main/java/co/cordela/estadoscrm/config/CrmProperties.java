package co.cordela.estadoscrm.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/** Configuración de la conexión con el CRM: su dirección y cuánto esperar una respuesta. */
@Validated
@ConfigurationProperties(prefix = "crm")
public record CrmProperties(
    @NotBlank String baseUrl,
    @NotNull Duration timeout
) {
}
