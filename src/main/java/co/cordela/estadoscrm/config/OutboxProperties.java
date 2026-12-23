package co.cordela.estadoscrm.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/** The maximum values are the limits of the CRM: 200 records per call and 25 simultaneous calls. */
@Validated
@ConfigurationProperties(prefix = "outbox")
public record OutboxProperties(
    @Min(1) @Max(200) int batchSize,
    @Min(1) @Max(25) int maxConcurrency,
    @NotNull Duration retryBaseDelay,
    @NotNull Duration retryMaxDelay
) {

  /** Doubles the delay on each failure, up to the maximum: 5s, 10s, 20s... */
  public Duration retryDelay(int failures) {
    int doublings = Math.min(Math.max(failures - 1, 0), 20);
    Duration delay = retryBaseDelay.multipliedBy(1L << doublings);
    return delay.compareTo(retryMaxDelay) > 0 ? retryMaxDelay : delay;
  }

}
