package com.patitas.contacto_service.model;

import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Encuesta de satisfacción (página /calificar, a la que lleva el QR del carnet).
 * Cinco preguntas con nota de 1 a 5 estrellas, más veterinario, servicio y un comentario opcional.
 * Es pública: si la persona tenía la sesión iniciada se guarda su correo en correoUsuario.
 */
@Data
@Entity
@Table(name = "encuestas_satisfaccion")
@NoArgsConstructor
@AllArgsConstructor
public class EncuestaSatisfaccion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long mascotaId;              // Viene en el QR del carnet (opcional)

    @Column(length = 80)
    private String veterinario;          // Nombre del veterinario que atendió (opcional)

    @Column(length = 80)
    private String servicio;             // Servicio recibido (opcional)

    // Notas de 1 a 5
    private Integer atencionVeterinario; // ¿Cómo fue la atención del veterinario/a?
    private Integer consulta;            // ¿Qué tan satisfecha(o) quedaste con la consulta o servicio?
    private Integer recepcion;           // ¿Cómo fue la atención en recepción y al agendar?
    private Integer instalaciones;       // ¿Cómo calificas las instalaciones y la limpieza?
    private Integer recomendacion;       // ¿Qué tan probable es que nos recomiendes?

    @Column(length = 500)
    private String comentario;

    @Column(length = 60)
    private String nombre;               // Opcional: quien responde

    @Column(length = 100)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String correoUsuario;        // Si respondió con la sesión iniciada

    @CreationTimestamp
    @Column(updatable = false)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private LocalDateTime fecha;

    /** Promedio de las 5 preguntas, con un decimal (ej: 4.6). */
    @Transient
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    public double getPromedio() {
        Integer[] notas = { atencionVeterinario, consulta, recepcion, instalaciones, recomendacion };
        int suma = 0;
        int cantidad = 0;
        for (Integer n : notas) {
            if (n != null) {
                suma += n;
                cantidad++;
            }
        }
        return cantidad == 0 ? 0 : Math.round(suma * 10.0 / cantidad) / 10.0;
    }
}
