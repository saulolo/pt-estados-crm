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
 * CRM simulado, solo para demos y pruebas. Como el real, no detecta duplicados ni revisa el orden.
 * Rechaza las guías que empiezan por "INVALID", para mostrar cómo se aísla un dato malo.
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

  /** Recibe un lote y responde después de la demora del modo actual. */
  @PostMapping("/status-updates")
  public Mono<ResponseEntity<Void>> receive(@RequestBody List<CrmStatusUpdate> updates) {
    Duration delay = mode == SimulatorMode.SLOW ? slowLatency : latency;
    return Mono.delay(delay).then(Mono.fromSupplier(() -> answer(updates)));
  }

  /** Cambia el comportamiento del CRM: normal, lento o caído. */
  @PutMapping("/mode/{newMode}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void changeMode(@PathVariable SimulatorMode newMode) {
    mode = newMode;
  }

  /** Muestra todo lo que el CRM aceptó, en orden de llegada. */
  @GetMapping("/received")
  public List<CrmStatusUpdate> received() {
    return List.copyOf(received);
  }

  /** Borra todo lo recibido, para empezar una demo desde cero. */
  @DeleteMapping("/received")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void clear() {
    received.clear();
  }

  /** Acepta el lote con un sello, o falla si el CRM está caído, el lote es muy grande o un dato es inválido. */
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
