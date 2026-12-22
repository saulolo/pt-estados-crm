package co.cordela.estadoscrm.repository;

import co.cordela.estadoscrm.domain.model.OutboxEvent;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;

public interface OutboxEventRepository extends ReactiveCrudRepository<OutboxEvent, Long> {


}
