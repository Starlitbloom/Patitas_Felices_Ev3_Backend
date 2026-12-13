package com.patitas.contacto_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.patitas.contacto_service.model.EncuestaSatisfaccion;
import com.patitas.contacto_service.repository.EncuestaSatisfaccionRepository;

/**
 * Pruebas de las encuestas de satisfacción (repositorio simulado con Mockito).
 */
@ExtendWith(MockitoExtension.class)
class EncuestaServiceTest {

    @Mock private EncuestaSatisfaccionRepository encuestaRepository;

    @InjectMocks private EncuestaService encuestaService;

    private EncuestaSatisfaccion encuesta(int a, int b, int c, int d, int e, String veterinario, String comentario) {
        EncuestaSatisfaccion x = new EncuestaSatisfaccion();
        x.setAtencionVeterinario(a);
        x.setConsulta(b);
        x.setRecepcion(c);
        x.setInstalaciones(d);
        x.setRecomendacion(e);
        x.setVeterinario(veterinario);
        x.setServicio("Consulta general");
        x.setComentario(comentario);
        return x;
    }

    @Test
    void responder_guardaLaEncuestaConElCorreoDeLaSesion() {
        EncuestaSatisfaccion datos = encuesta(5, 5, 4, 5, 5, "  Dra. Paula Vidal ", "  ");
        when(encuestaRepository.save(any(EncuestaSatisfaccion.class))).thenAnswer(i -> i.getArgument(0));

        EncuestaSatisfaccion guardada = encuestaService.responder(datos, "ma.calfileo@duoc.cl");

        assertEquals("Dra. Paula Vidal", guardada.getVeterinario());
        assertNull(guardada.getComentario()); // Comentario en blanco se guarda vacío
        assertEquals("ma.calfileo@duoc.cl", guardada.getCorreoUsuario());
        assertEquals(4.8, guardada.getPromedio());
    }

    @Test
    void responder_sinUnaNota_indicaLaPregunta() {
        EncuestaSatisfaccion datos = encuesta(5, 5, 4, 5, 5, null, null);
        datos.setRecepcion(null);

        NegocioException error = assertThrows(NegocioException.class, () -> encuestaService.responder(datos, null));

        assertEquals("recepcion", error.getCampo());
        verify(encuestaRepository, never()).save(any());
    }

    @Test
    void responder_notaFueraDeRango_lanzaError() {
        EncuestaSatisfaccion datos = encuesta(6, 5, 4, 5, 5, null, null);

        NegocioException error = assertThrows(NegocioException.class, () -> encuestaService.responder(datos, null));

        assertEquals("atencionVeterinario", error.getCampo());
    }

    @Test
    void responder_comentarioMuyLargo_lanzaError() {
        EncuestaSatisfaccion datos = encuesta(5, 5, 5, 5, 5, null, "a".repeat(501));

        NegocioException error = assertThrows(NegocioException.class, () -> encuestaService.responder(datos, null));

        assertEquals("comentario", error.getCampo());
    }

    @Test
    @SuppressWarnings("unchecked")
    void estadisticas_calculaPromediosPorPreguntaYVeterinario() {
        when(encuestaRepository.findAllByOrderByFechaDesc()).thenReturn(List.of(
            encuesta(5, 5, 5, 5, 5, "Dra. Paula Vidal", "Excelente"),
            encuesta(3, 3, 3, 3, 3, "Dr. Matías Soto", null),
            encuesta(4, 4, 4, 4, 4, "Dra. Paula Vidal", "Muy bien")));

        Map<String, Object> r = encuestaService.estadisticas();

        assertEquals(3, r.get("total"));
        assertEquals(4.0, r.get("promedioGeneral"));
        List<Map<String, Object>> porPregunta = (List<Map<String, Object>>) r.get("porPregunta");
        assertEquals(5, porPregunta.size());
        assertEquals(4.0, porPregunta.get(0).get("promedio"));

        List<Map<String, Object>> porVeterinario = (List<Map<String, Object>>) r.get("porVeterinario");
        assertEquals("Dra. Paula Vidal", porVeterinario.get(0).get("nombre")); // Mejor promedio primero
        assertEquals(4.5, porVeterinario.get(0).get("promedio"));
        assertEquals(2L, porVeterinario.get(0).get("cantidad"));

        List<Map<String, Object>> distribucion = (List<Map<String, Object>>) r.get("distribucion");
        assertEquals(5, distribucion.size());
        assertEquals(1L, distribucion.get(4).get("cantidad")); // Una encuesta de 5 estrellas

        assertEquals(2, ((List<?>) r.get("ultimosComentarios")).size());
    }

    @Test
    void estadisticas_sinEncuestas_devuelveCeros() {
        when(encuestaRepository.findAllByOrderByFechaDesc()).thenReturn(List.of());

        Map<String, Object> r = encuestaService.estadisticas();

        assertEquals(0, r.get("total"));
        assertEquals(0.0, r.get("promedioGeneral"));
    }
}
