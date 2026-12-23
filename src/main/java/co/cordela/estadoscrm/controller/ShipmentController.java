package co.cordela.estadoscrm.controller;

import co.cordela.estadoscrm.domain.dto.request.StatusChangeRequest;
import co.cordela.estadoscrm.domain.dto.response.StatusChangeResponse;
import co.cordela.estadoscrm.service.interfaces.ShipmentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/shipments")
public class ShipmentController {

  private final ShipmentService shipmentService;

  @PostMapping("/{trackingNumber}/status")
  @ResponseStatus(HttpStatus.ACCEPTED)
  public Mono<StatusChangeResponse> changeStatus(
      @PathVariable @Size(max = 50, message = "trackingNumber must have at most 50 characters") String trackingNumber,
      @Valid @RequestBody StatusChangeRequest request) {
    return shipmentService.changeStatus(trackingNumber, request);
  }

}
