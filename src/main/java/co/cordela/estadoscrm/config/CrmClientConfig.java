package co.cordela.estadoscrm.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
@EnableConfigurationProperties(CrmProperties.class)
public class CrmClientConfig {

  @Bean
  public WebClient crmWebClient(WebClient.Builder builder, CrmProperties properties) {
    return builder.baseUrl(properties.baseUrl()).build();
  }

}
