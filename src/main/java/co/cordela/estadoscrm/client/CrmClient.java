package co.cordela.estadoscrm.client;

import co.cordela.estadoscrm.client.dto.CrmReceipt;
import co.cordela.estadoscrm.client.dto.CrmStatusUpdate;
import co.cordela.estadoscrm.config.CrmProperties;
import co.cordela.estadoscrm.exception.CrmRejectedException;
import co.cordela.estadoscrm.exception.CrmUnavailableException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeoutException;

/** Sends batches to the CRM. It never retries: the outbox is the only place that decides retries. */
@Component
@RequiredArgsConstructor
public class CrmClient {

  static final String SEAL_HEADER = "x-sello-guayacan";

  // Only these codes mean "the data is wrong". A 401 or 429, for example, is not the event's fault.
  private static final Set<Integer> INVALID_DATA_CODES = Set.of(400, 422);

  private final WebClient crmWebClient;
  private final CrmProperties properties;

  public Mono<CrmReceipt> sendBatch(List<CrmStatusUpdate> updates) {
    return crmWebClient.post()
        .uri("/status-updates")
        .bodyValue(updates)
        .exchangeToMono(this::toReceipt)
        .timeout(properties.timeout())
        .onErrorMap(TimeoutException.class,
            ex -> new CrmUnavailableException("CRM did not answer in " + properties.timeout(), ex))
        .onErrorMap(WebClientRequestException.class,
            ex -> new CrmUnavailableException("CRM connection failed: " + ex.getMessage(), ex));
  }

  private Mono<CrmReceipt> toReceipt(ClientResponse response) {
    HttpStatusCode status = response.statusCode();
    if (status.is2xxSuccessful()) {
      CrmReceipt receipt = new CrmReceipt(response.headers().asHttpHeaders().getFirst(SEAL_HEADER));
      return response.releaseBody().thenReturn(receipt);
    }
    RuntimeException error = INVALID_DATA_CODES.contains(status.value())
        ? new CrmRejectedException("CRM rejected the data with status " + status.value())
        : new CrmUnavailableException("CRM answered with status " + status.value());
    return response.releaseBody().then(Mono.error(error));
  }

}
