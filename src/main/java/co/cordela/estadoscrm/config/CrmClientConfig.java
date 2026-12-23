package co.cordela.estadoscrm.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

/** Crea el cliente HTTP con el que se llama al CRM. */
@Configuration
@EnableConfigurationProperties(CrmProperties.class)
public class CrmClientConfig {

  /** Construye un cliente no bloqueante que apunta a la URL base del CRM. */
  @Bean
  public WebClient crmWebClient(WebClient.Builder builder, CrmProperties properties) {
    return builder.baseUrl(properties.baseUrl()).build();
  }

}
