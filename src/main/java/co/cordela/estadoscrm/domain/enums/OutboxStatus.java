package co.cordela.estadoscrm.domain.enums;

/** Estado de entrega de un evento: pendiente, enviado, o rechazado por el CRM y apartado para revisión. */
public enum OutboxStatus {
  PENDING,
  SENT,
  FAILED
}
