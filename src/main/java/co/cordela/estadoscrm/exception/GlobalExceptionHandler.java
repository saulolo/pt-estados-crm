package co.cordela.estadoscrm.exception;

import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

import java.util.stream.Collectors;

/** Convierte las excepciones de la API en respuestas HTTP claras. */
@RestControllerAdvice
public class GlobalExceptionHandler {

  /** Responde 409 cuando el estado retrocede. */
  @ExceptionHandler(InvalidStatusTransitionException.class)
  public ProblemDetail handleInvalidTransition(InvalidStatusTransitionException ex) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
  }

  /** Responde 409 cuando otra solicitud creó o modificó antes el mismo envío. */
  @ExceptionHandler({OptimisticLockingFailureException.class, DuplicateKeyException.class})
  public ProblemDetail handleConcurrentChange(Exception ex) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
        "The shipment was modified by another request, please retry");
  }

  /** Responde 400 con la lista de campos inválidos. */
  @ExceptionHandler(HandlerMethodValidationException.class)
  public ProblemDetail handleValidation(HandlerMethodValidationException ex) {
    String detail = ex.getAllErrors().stream()
        .map(MessageSourceResolvable::getDefaultMessage)
        .collect(Collectors.joining(", "));
    return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
  }

}
