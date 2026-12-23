package co.cordela.estadoscrm.service.interfaces;

import reactor.core.publisher.Mono;

public interface OutboxDispatcher {

  /** Sends the pending events to the CRM and returns how many were delivered. */
  Mono<Integer> dispatchPending();

}
