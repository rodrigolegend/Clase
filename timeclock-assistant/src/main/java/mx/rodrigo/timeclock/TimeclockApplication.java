package mx.rodrigo.timeclock;

import mx.rodrigo.timeclock.config.TimeclockProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Asistente personal de recordatorios de fichaje.
 *
 * <p>Este servicio solo avisa. No inicia sesion en ningun sistema corporativo,
 * no almacena contrasenas ni cookies, no registra marcajes y no simula
 * actividad humana. El fichaje lo realiza la persona en el portal.
 */
@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(TimeclockProperties.class)
public class TimeclockApplication {

    public static void main(String[] args) {
        SpringApplication.run(TimeclockApplication.class, args);
    }
}
