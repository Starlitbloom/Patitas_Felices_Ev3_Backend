package com.patitas.notificacion_service;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling // Activa las tareas programadas (recordatorios diarios de citas)
public class NotificacionServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(NotificacionServiceApplication.class, args);
        // http://localhost:8089/swagger-ui/index.html
        // Consola de Swagger para probar los endpoints
    }
}
