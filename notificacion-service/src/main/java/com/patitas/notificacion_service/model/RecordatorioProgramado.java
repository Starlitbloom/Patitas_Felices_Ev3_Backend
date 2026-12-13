package com.patitas.notificacion_service.model;

import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Recordatorio que el personal deja programado desde el panel
 * (ej: "Mañana cerramos a las 14:00 por fumigación").
 * Cuando llega la fecha y hora, la tarea automática lo publica en la
 * campanita de los destinatarios y, si se pidió, también por correo.
 */
@Data
@Entity
@Table(name = "recordatorios_programados")
@NoArgsConstructor
public class RecordatorioProgramado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80)
    private String titulo;

    @Column(nullable = false, length = 300)
    private String mensaje;

    @Column(length = 150)
    private String enlace; // Ruta del sitio a la que lleva el aviso (opcional)

    @Column(nullable = false)
    private LocalDateTime fechaHora; // Cuándo se publica

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DestinoRecordatorio destino;

    @Column(length = 100)
    private String correoDestinatario; // Solo cuando destino = USUARIO

    @Column(nullable = false)
    private Boolean enviarCorreo = false; // Además de la campanita

    @Column(nullable = false)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Boolean enviado = false;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private LocalDateTime fechaEnvio;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Integer totalDestinatarios;

    @Column(length = 100)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String creadoPor;

    @CreationTimestamp
    @Column(updatable = false)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private LocalDateTime fechaCreacion;
}
