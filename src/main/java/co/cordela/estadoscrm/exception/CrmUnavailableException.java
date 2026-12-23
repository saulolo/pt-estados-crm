package co.cordela.estadoscrm.exception;

/** El CRM no confirmó la entrega (tiempo agotado, conexión o error del servidor). Se debe reintentar. */
public class CrmUnavailableException extends RuntimeException {

  public CrmUnavailableException(String message) {
    super(message);
  }

  public CrmUnavailableException(String message, Throwable cause) {
    super(message, cause);
  }

}
