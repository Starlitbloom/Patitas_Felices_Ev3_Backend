package com.patitas.mascota_service.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.patitas.mascota_service.config.JwtUtil;
import com.patitas.mascota_service.config.UsuarioActual;
import com.patitas.mascota_service.dto.MascotaRequest;
import com.patitas.mascota_service.dto.SolicitudRequest;
import com.patitas.mascota_service.exception.ConflictoException;
import com.patitas.mascota_service.exception.RecursoNoEncontradoException;
import com.patitas.mascota_service.model.Mascota;
import com.patitas.mascota_service.model.SolicitudCambio;
import com.patitas.mascota_service.service.MascotaService;

/**
 * Pruebas del controller de mascotas: CRUD, solicitudes de cambio y
 * el manejo de errores (404, 400 por validación, 409 y error de MySQL).
 * MascotaService se simula con Mockito.
 */
@WebMvcTest(controllers = MascotaController.class, excludeAutoConfiguration = {
    org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration.class
})
@AutoConfigureMockMvc(addFilters = false)
class MascotaControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private MascotaService servicio;
    @MockitoBean private JwtUtil jwtUtil;

    private static final String CLIENTE = "camila.rojas@gmail.com";

    private static final String JSON_MASCOTA = """
        { "nombre": "Oso", "especie": "Perro", "raza": "Labrador", "edad": "3 años", "sexo": "Macho",
          "peso": "28 kg", "nombreDueno": "Camila Rojas", "correoDueno": "camila.rojas@gmail.com",
          "estado": "al-dia" }""";

    /** Simula la sesión que arma JwtRequestFilter a partir del token. */
    private UsernamePasswordAuthenticationToken sesion(String correo, String rol) {
        return new UsernamePasswordAuthenticationToken(correo, null, List.of(new SimpleGrantedAuthority("ROLE_" + rol)));
    }

    private Mascota mascota(Long id, String nombre, String especie) {
        Mascota m = new Mascota();
        m.setId(id);
        m.setNombre(nombre);
        m.setEspecie(especie);
        m.setRaza("Labrador");
        m.setNombreDueno("Camila Rojas");
        m.setCorreoDueno(CLIENTE);
        m.setEstado("al-dia");
        return m;
    }

    @Test
    void listar_clienteVeSoloLasSuyas() throws Exception {
        when(servicio.listar(new UsuarioActual(CLIENTE, false), "Perro", null))
            .thenReturn(List.of(mascota(1L, "Oso", "Perro")));

        mockMvc.perform(get("/api/v1/mascotas").param("especie", "Perro").principal(sesion(CLIENTE, "CLIENTE")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].nombre").value("Oso"))
            .andExpect(jsonPath("$[0].correoDueno").value(CLIENTE));
    }

    @Test
    void obtener_mascotaAjena_devuelve404() throws Exception {
        when(servicio.obtener(eq(7L), any(UsuarioActual.class)))
            .thenThrow(new RecursoNoEncontradoException("Mascota no encontrada"));

        mockMvc.perform(get("/api/v1/mascotas/7").principal(sesion(CLIENTE, "CLIENTE")))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.mensaje").value("Mascota no encontrada"));
    }

    @Test
    void crear_datosValidos_devuelve201() throws Exception {
        when(servicio.crear(any(MascotaRequest.class), eq(new UsuarioActual(CLIENTE, false))))
            .thenReturn(mascota(3L, "Oso", "Perro"));

        mockMvc.perform(post("/api/v1/mascotas").contentType(MediaType.APPLICATION_JSON).content(JSON_MASCOTA)
                .principal(sesion(CLIENTE, "CLIENTE")))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(3))
            .andExpect(jsonPath("$.especie").value("Perro"));
    }

    @Test
    void crear_especieInvalida_devuelve400ConElCampo() throws Exception {
        mockMvc.perform(post("/api/v1/mascotas").contentType(MediaType.APPLICATION_JSON)
                .content(JSON_MASCOTA.replace("\"Perro\"", "\"Dinosaurio\""))
                .principal(sesion(CLIENTE, "CLIENTE")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.campo").value("especie"));

        verify(servicio, never()).crear(any(), any());
    }

    @Test
    void actualizar_errorAlGuardarEnMySQL_devuelve400ConMensajeClaro() throws Exception {
        when(servicio.actualizar(eq(1L), any(MascotaRequest.class)))
            .thenThrow(new DataIntegrityViolationException("Data too long for column 'imagen'"));

        mockMvc.perform(put("/api/v1/mascotas/1").contentType(MediaType.APPLICATION_JSON).content(JSON_MASCOTA))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.mensaje").value(
                "No se pudieron guardar los cambios: algún dato es demasiado largo o no es válido (por ejemplo la foto)."));
    }

    @Test
    void actualizar_devuelve200() throws Exception {
        Mascota editada = mascota(1L, "Oso", "Perro");
        editada.setRaza("Golden");
        when(servicio.actualizar(eq(1L), any(MascotaRequest.class))).thenReturn(editada);

        mockMvc.perform(put("/api/v1/mascotas/1").contentType(MediaType.APPLICATION_JSON).content(JSON_MASCOTA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.raza").value("Golden"));
    }

    @Test
    void eliminar_devuelve204() throws Exception {
        mockMvc.perform(delete("/api/v1/mascotas/1"))
            .andExpect(status().isNoContent());

        verify(servicio).eliminar(1L);
    }

    @Test
    void solicitarCambio_yaHayUnaPendiente_devuelve409() throws Exception {
        when(servicio.solicitarCambio(eq(1L), any(SolicitudRequest.class), any(UsuarioActual.class)))
            .thenThrow(new ConflictoException("Ya existe una solicitud pendiente para esta mascota"));

        mockMvc.perform(post("/api/v1/mascotas/1/solicitudes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"raza\":\"Golden\"}").principal(sesion(CLIENTE, "CLIENTE")))
            .andExpect(status().isConflict());
    }

    @Test
    void aprobarSolicitud_devuelveLaSolicitudAprobada() throws Exception {
        SolicitudCambio solicitud = new SolicitudCambio();
        solicitud.setId(4L);
        solicitud.setMascotaId(1L);
        solicitud.setCorreoSolicitante(CLIENTE);
        solicitud.setRaza("Golden");
        solicitud.setEstado(SolicitudCambio.APROBADA);
        solicitud.setFechaSolicitud(LocalDateTime.of(2026, 12, 1, 10, 0));
        when(servicio.resolver(4L, true)).thenReturn(solicitud);

        mockMvc.perform(put("/api/v1/solicitudes/4/aprobar"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.estado").value("aprobada"))
            .andExpect(jsonPath("$.raza").value("Golden"));
    }

    @Test
    void listarSolicitudes_sinFiltro_devuelve200() throws Exception {
        when(servicio.listarSolicitudes(isNull())).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/solicitudes"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(0));
    }
}
