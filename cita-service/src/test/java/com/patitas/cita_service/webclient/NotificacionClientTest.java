package com.patitas.cita_service.webclient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;

import com.patitas.cita_service.model.Cita;

/**
 * Pruebas del texto del aviso de cita confirmada.
 * No llaman a notificacion-service.
 */
class NotificacionClientTest {

    private Cita cita() {
        Cita cita = new Cita();
        cita.setServicio("Vacunación");
        cita.setMascota("Michi");
        cita.setFecha(LocalDate.of(2026, 12, 15));
        cita.setHora(LocalTime.of(10, 0));
        cita.setVeterinarioNombre("Dr. Ignacio Pavez");
        return cita;
    }

    @Test
    void mensajeConfirmacion_incluyeServicioMascotaFechaHoraYVeterinario() {
        String mensaje = NotificacionClient.mensajeConfirmacion(cita());

        assertTrue(mensaje.startsWith("Tu cita de Vacunación para Michi quedó confirmada"));
        assertTrue(mensaje.contains("15 de diciembre"));
        assertTrue(mensaje.contains("10:00"));
        assertTrue(mensaje.endsWith("con Dr. Ignacio Pavez."));
    }

    @Test
    void avisarCitaConfirmada_sinToken_noEnviaNada() {
        NotificacionClient cliente = new NotificacionClient("http://localhost:1/api/v1");

        assertEquals(0, cliente.avisarCitaConfirmada(cita(), null));
    }
}
