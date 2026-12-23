package co.cordela.estadoscrm;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Punto de inicio del servicio que entrega al CRM los cambios de estado de los envíos. */
@SpringBootApplication
public class EstadosCrmApplication {

	public static void main(String[] args) {
		SpringApplication.run(EstadosCrmApplication.class, args);
	}

}
