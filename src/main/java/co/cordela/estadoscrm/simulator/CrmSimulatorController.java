package co.cordela.estadoscrm.simulator;

import co.cordela.estadoscrm.client.dto.CrmStatusUpdate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Fake CRM, only for demos and tests. Like the real one, it does not detect duplicates or check order.
 * Tracking numbers starting with "INVALID" are rejected, to show how bad data is isolated.
 */
@RestController
@RequestMapping("/simulator/crm")
@ConditionalOnProperty(name = "crm.simulator.enabled", havingValue = "true")
public class CrmSimulatorController {

  private static final int MAX_BATCH_SIZE = 200;

  private final Queue<CrmStatusUpdate> received = new ConcurrentLinkedQueue<>();
  private final Duration latency;
  private final Duration slowLatency;
  private volatile SimulatorMode mode = SimulatorMode.NORMAL;

  public CrmSimulatorController(@Value("${crm.simulator.latency}") Duration latency,
                                @Value("${crm.simulator.slow-latency}") Duration slowLatency) {
    this.latency = latency;
    this.slowLatency = slowLatency;
  }

  @PostMapping("/status-updates")
  public Mono<ResponseEntity<Void>> receive(@RequestBody List<CrmStatusUpdate> updates) {
    Duration delay = mode == SimulatorMode.SLOW ? slowLatency : latency;
    return Mono.delay(delay).then(Mono.fromSupplier(() -> answer(updates)));
  }

  @PutMapping("/mode/{newMode}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void changeMode(@PathVariable SimulatorMode newMode) {
    mode = newMode;
  }

  @GetMapping("/received")
  public List<CrmStatusUpdate> received() {
    return List.copyOf(received);
  }

  @DeleteMapping("/received")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void clear() {
    received.clear();
  }

  private ResponseEntity<Void> answer(List<CrmStatusUpdate> updates) {
    if (mode == SimulatorMode.DOWN) {
      return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
    }
    if (updates.size() > MAX_BATCH_SIZE) {
      return ResponseEntity.badRequest().build();
    }
    if (updates.stream().anyMatch(update -> update.trackingNumber().startsWith("INVALID"))) {
      return ResponseEntity.unprocessableContent().build();
    }
    received.addAll(updates);
    return ResponseEntity.ok().header("x-sello-guayacan", "SELLO-" + UUID.randomUUID()).build();
  }

}
