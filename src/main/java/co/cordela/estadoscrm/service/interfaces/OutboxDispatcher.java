package co.cordela.estadoscrm.service.interfaces;

import reactor.core.publisher.Mono;

/** Entrega al CRM los eventos pendientes. */
public interface OutboxDispatcher {

  /** Envía al CRM los eventos pendientes y devuelve cuántos se entregaron. */
  Mono<Integer> dispatchPending();

}
