package com.patitas.notificacion_service.controller;

import java.time.LocalDate;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.patitas.notificacion_service.service.RecordatorioService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * Permite ejecutar a mano el recordatorio diario (por ejemplo para mostrarlo en la
 * presentación sin esperar a las 09:00).
 */
@RestController
@RequestMapping("/api/v1/notificaciones/recordatorios")
@RequiredArgsConstructor
@Tag(name = "Recordatorios", description = "Recordatorios automáticos de citas")
@SecurityRequirement(name = "bearerAuth")
public class RecordatorioController {

    private final RecordatorioService recordatorioService;

    @Operation(summary = "Enviar recordatorios ahora",
        description = "Avisa (campanita + correo) a quienes tienen cita en la fecha indicada; por defecto, mañana. "
            + "No repite avisos ya enviados.")
    @ApiResponse(responseCode = "200", description = "Resumen: citas del día, avisos creados, correos enviados, ya avisadas")
    @ApiResponse(responseCode = "503", description = "cita-service no respondió")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA')")
    @PostMapping("/ejecutar")
    public ResponseEntity<Map<String, Object>> ejecutar(
            @Parameter(description = "Fecha de las citas (AAAA-MM-DD). Si no se envía, mañana.")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        LocalDate dia = fecha != null ? fecha : LocalDate.now().plusDays(1);
        return ResponseEntity.ok(recordatorioService.enviarRecordatorios(dia));
    }
}
