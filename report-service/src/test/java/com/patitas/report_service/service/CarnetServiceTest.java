package com.patitas.report_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import com.patitas.report_service.webclient.HistorialClient;
import com.patitas.report_service.webclient.MascotaClient;

/**
 * Pruebas del carnet en PDF con QR a la encuesta (mascota-service e historial-service simulados).
 */
@ExtendWith(MockitoExtension.class)
class CarnetServiceTest {

    private static final String TOKEN = "Bearer token-cliente";

    @Mock private MascotaClient mascotaClient;
    @Mock private HistorialClient historialClient;

    @InjectMocks private CarnetService carnetService;

    private Map<String, Object> luna() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", 1);
        m.put("nombre", "Luna Ñuñoa");
        m.put("especie", "Perro");
        m.put("raza", "Mestiza");
        m.put("edad", "3 años");
        m.put("sexo", "Hembra");
        m.put("peso", "12 kg");
        m.put("nombreDueno", "Camila Rojas");
        m.put("correoDueno", "camila.rojas@gmail.com");
        return m;
    }

    private Map<String, Object> vacuna(String nombre, String fecha, String estado) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("vacuna", nombre);
        v.put("fecha", fecha);
        v.put("proximoRefuerzo", "2027-03-10");
        v.put("estado", estado);
        return v;
    }

    @Test
    void generarCarnet_devuelveUnPdfConNombreDeArchivoLimpio() {
        when(mascotaClient.obtenerMascota(1L, TOKEN)).thenReturn(Optional.of(luna()));
        when(historialClient.listarVacunas(1L, TOKEN))
            .thenReturn(Optional.of(List.of(vacuna("Antirrábica", "2026-03-10", "al-dia"))));

        CarnetService.Carnet carnet = carnetService.generarCarnet(1L, TOKEN);

        assertEquals("carnet-luna-nunoa.pdf", carnet.nombreArchivo());
        assertTrue(carnet.pdf().length > 1000);
        assertEquals("%PDF", new String(carnet.pdf(), 0, 4, StandardCharsets.US_ASCII));
    }

    @Test
    void generarCarnet_historialApagado_igualGeneraElPdf() {
        when(mascotaClient.obtenerMascota(1L, TOKEN)).thenReturn(Optional.of(luna()));
        when(historialClient.listarVacunas(1L, TOKEN)).thenReturn(Optional.empty());

        CarnetService.Carnet carnet = carnetService.generarCarnet(1L, TOKEN);

        assertEquals("%PDF", new String(carnet.pdf(), 0, 4, StandardCharsets.US_ASCII));
    }

    @Test
    void generarCarnet_mascotaAjenaONoExiste_return404SinLeerVacunas() {
        when(mascotaClient.obtenerMascota(99L, TOKEN)).thenReturn(Optional.empty());

        NegocioException e = assertThrows(NegocioException.class, () -> carnetService.generarCarnet(99L, TOKEN));

        assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
        verify(historialClient, never()).listarVacunas(anyLong(), anyString());
    }

    @Test
    void generarCarnet_conAtenciones_leeVacunasYAtencionesDelHistorial() {
        Map<String, Object> atencion = new LinkedHashMap<>();
        atencion.put("fecha", "2026-05-02");
        atencion.put("motivo", "Control anual");
        atencion.put("diagnostico", "Sana");
        atencion.put("veterinario", "Dra. Pérez");
        when(mascotaClient.obtenerMascota(1L, TOKEN)).thenReturn(Optional.of(luna()));
        when(historialClient.listarVacunas(1L, TOKEN)).thenReturn(Optional.of(List.of(vacuna("Rabia", "2026-03-10", "al-dia"))));
        when(historialClient.listarAtenciones(1L, TOKEN)).thenReturn(Optional.of(List.of(atencion)));

        CarnetService.Carnet carnet = carnetService.generarCarnet(1L, TOKEN);

        assertEquals("%PDF", new String(carnet.pdf(), 0, 4, StandardCharsets.US_ASCII));
        verify(historialClient).listarAtenciones(1L, TOKEN);
    }

    @Test
    void urlEncuesta_llevaALaEncuestaConLaMascota() {
        ReflectionTestUtils.setField(carnetService, "sitioUrl", "http://192.168.1.50:5173/");
        assertEquals("http://192.168.1.50:5173/calificar?mascota=1", carnetService.urlEncuesta(luna()));
    }

    @Test
    void sitio_auto_usaElPuertoDelFrontend() {
        ReflectionTestUtils.setField(carnetService, "sitioUrl", "auto");
        assertTrue(carnetService.sitio().startsWith("http://"));
        assertTrue(carnetService.sitio().endsWith(":5173"));
    }

    @Test
    void tema_segunLaEspecie() {
        assertEquals(CarnetService.Tema.GATO, CarnetService.Tema.de("Gato"));
        assertEquals(CarnetService.Tema.PERRO, CarnetService.Tema.de("Perro"));
        assertEquals(CarnetService.Tema.OTRO, CarnetService.Tema.de("Conejo"));
        assertEquals(CarnetService.Tema.OTRO, CarnetService.Tema.de(null));
    }

    @Test
    void qrEncuesta_devuelveImagenPngEnBase64() {
        ReflectionTestUtils.setField(carnetService, "sitioUrl", "http://192.168.1.50:5173");
        when(mascotaClient.obtenerMascota(1L, TOKEN)).thenReturn(Optional.of(luna()));

        CarnetService.QrEncuesta qr = carnetService.qrEncuesta(1L, TOKEN);

        assertEquals("http://192.168.1.50:5173/calificar?mascota=1", qr.url());
        assertTrue(qr.imagen().startsWith("data:image/png;base64,"));
    }

    @Test
    void qrEncuesta_mascotaAjena_return404() {
        when(mascotaClient.obtenerMascota(99L, TOKEN)).thenReturn(Optional.empty());

        NegocioException e = assertThrows(NegocioException.class, () -> carnetService.qrEncuesta(99L, TOKEN));

        assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
    }

    @Test
    void numeroFicha_seisDigitosConPrefijo() {
        assertEquals("PF-000001", CarnetService.numeroFicha(1));
        assertEquals("PF-000123", CarnetService.numeroFicha("123"));
        assertEquals("PF-abc", CarnetService.numeroFicha("abc"));
    }

    @Test
    void cargarFoto_sinImagenOInvalida_devuelveNull() {
        assertNull(carnetService.cargarFoto(""));
        assertNull(carnetService.cargarFoto(null));
        assertNull(carnetService.cargarFoto("data:image/png;base64,esto-no-es-una-imagen"));
    }

    @Test
    void cargarFoto_fotoDeEjemplo_usaLaCopiaDeResources() {
        assertNotNull(carnetService.cargarFoto("/img/gataeuropea.jpg"));
    }

    @Test
    void generarQrPng_devuelveUnaImagenPng() {
        byte[] png = carnetService.generarQrPng("Patitas Felices", 200);

        // Los archivos PNG siempre empiezan con los bytes 0x89 'P' 'N' 'G'
        assertEquals((byte) 0x89, png[0]);
        assertEquals("PNG", new String(png, 1, 3, StandardCharsets.US_ASCII));
    }

    @Test
    void fecha_yAlFormatoChileno() {
        assertEquals("10-03-2026", CarnetService.fecha("2026-03-10"));
        assertEquals("—", CarnetService.fecha(null));
        assertEquals("pronto", CarnetService.fecha("pronto"));
    }
}
