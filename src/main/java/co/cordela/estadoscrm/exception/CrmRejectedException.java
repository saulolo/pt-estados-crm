package co.cordela.estadoscrm.exception;

/** El CRM respondió que el dato es inválido. Reintentar con el mismo dato no sirve. */
public class CrmRejectedException extends RuntimeException {

  public CrmRejectedException(String message) {
    super(message);
  }

}
