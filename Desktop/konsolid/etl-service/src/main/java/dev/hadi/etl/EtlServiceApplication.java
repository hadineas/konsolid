package dev.hadi.etl;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point for the metrics ETL service.
 *
 * <p>The service extracts business metrics from three differently-shaped sources
 * (PostgreSQL, CSV, REST), transforms them onto one internal model, and loads the
 * consolidated result back into PostgreSQL while emitting a daily CSV report. The
 * run is triggered on a schedule (Spring {@code @Scheduled}) and can also be kicked
 * off externally via systemd timer / cron hitting the admin endpoint.
 */
@SpringBootApplication
@EnableScheduling
public class EtlServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(EtlServiceApplication.class, args);
    }
}
