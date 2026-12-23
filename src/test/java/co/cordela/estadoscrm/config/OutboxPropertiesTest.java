package co.cordela.estadoscrm.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OutboxPropertiesTest {

  private final OutboxProperties properties =
      new OutboxProperties(200, 5, Duration.ofSeconds(5), Duration.ofMinutes(5));

  @ParameterizedTest
  @CsvSource({"1, 5", "2, 10", "3, 20", "7, 300", "1000, 300"})
  @DisplayName("The retry delay doubles on each failure up to the maximum")
  void doublesDelayUpToMaximum(int failures, long expectedSeconds) {
    assertEquals(Duration.ofSeconds(expectedSeconds), properties.retryDelay(failures));
  }

}
