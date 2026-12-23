package co.cordela.estadoscrm.simulator;

/** Comportamiento del CRM simulado: responde normal, lento o con error 503. */
public enum SimulatorMode {
  NORMAL,
  SLOW,
  DOWN
}
