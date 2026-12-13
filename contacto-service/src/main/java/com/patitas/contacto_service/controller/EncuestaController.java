package com.patitas.contacto_service.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.patitas.contacto_service.model.EncuestaSatisfaccion;
import com.patitas.contacto_service.service.EncuestaService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * Encuestas de satisfacción.
 * - Público: responder (página /calificar, a la que lleva el QR del carnet)
 * - ADMIN / RECEPCIONISTA: ver las respuestas
 * - ADMIN: estadísticas para Reportes
 */
@RestController
@RequestMapping("/api/v1/encuestas")
@RequiredArgsConstructor
@Tag(name = "Encuestas de satisfacción", description = "Calificación de 1 a 5 estrellas de la atención")
public class EncuestaController {

    private final EncuestaService encuestaService;

    @Operation(summary = "Responder la encuesta",
        description = "Público. Cinco notas de 1 a 5 (atencionVeterinario, consulta, recepcion, instalaciones, "
            + "recomendacion); veterinario, servicio, comentario y nombre son opcionales.",
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
            examples = @ExampleObject(value = """
                { "mascotaId": 2, "veterinario": "Dra. Paula Vidal", "servicio": "Consulta general",
                  "atencionVeterinario": 5, "consulta": 5, "recepcion": 4, "instalaciones": 5, "recomendacion": 5,
                  "comentario": "Muy cariñosos con Luna." }"""))))
    @ApiResponse(responseCode = "201", description = "Encuesta guardada")
    @ApiResponse(responseCode = "400", description = "Falta una nota o no está entre 1 y 5 (indica cuál en 'campo')", content = @Content)
    @SecurityRequirements // Público
    @PostMapping
    public ResponseEntity<EncuestaSatisfaccion> responder(@RequestBody EncuestaSatisfaccion datos, Authentication auth) {
        String correoUsuario = auth != null ? auth.getName() : null;
        return ResponseEntity.status(HttpStatus.CREATED).body(encuestaService.responder(datos, correoUsuario));
    }

    @Operation(summary = "Listar encuestas", description = "ADMIN y RECEPCIONISTA. Más recientes primero.")
    @PreAuthorize("hasAnyRole('ADMIN','RECEPCIONISTA')")
    @GetMapping
    public ResponseEntity<List<EncuestaSatisfaccion>> listar() {
        return ResponseEntity.ok(encuestaService.listar());
    }

    @Operation(summary = "Estadísticas de satisfacción",
        description = "ADMIN (y report-service). Promedio general, por pregunta, por veterinario, por servicio, "
            + "cantidad por estrellas y últimos comentarios.")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/estadisticas")
    public ResponseEntity<Map<String, Object>> estadisticas() {
        return ResponseEntity.ok(encuestaService.estadisticas());
    }
}
