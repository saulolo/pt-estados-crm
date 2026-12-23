package co.cordela.estadoscrm.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/** Los valores máximos son los límites del CRM: 200 registros por llamada y 25 llamadas simultáneas. */
@Validated
@ConfigurationProperties(prefix = "outbox")
public record OutboxProperties(
    @Min(1) @Max(200) int batchSize,
    @Min(1) @Max(25) int maxConcurrency,
    @NotNull Duration retryBaseDelay,
    @NotNull Duration retryMaxDelay
) {

  /** Duplica la espera en cada fallo, hasta el máximo: 5 s, 10 s, 20 s... */
  public Duration retryDelay(int failures) {
    int doublings = Math.min(Math.max(failures - 1, 0), 20);
    Duration delay = retryBaseDelay.multipliedBy(1L << doublings);
    return delay.compareTo(retryMaxDelay) > 0 ? retryMaxDelay : delay;
  }

}
