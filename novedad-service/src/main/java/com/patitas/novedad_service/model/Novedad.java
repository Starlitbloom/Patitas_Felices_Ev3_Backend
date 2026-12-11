
package com.patitas.novedad_service.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

@Entity
@Table(name = "novedades")
public class Novedad {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "El título es obligatorio")
    @Size(max = 150, message = "El título no puede superar los 150 caracteres")
    @Column(nullable = false, length = 150)
    private String titulo;

    @NotBlank(message = "La descripción es obligatoria")
    @Size(max = 2000, message = "La descripción no puede superar los 2000 caracteres")
    @Column(nullable = false, length = 2000)
    private String descripcion;

    // Contenido completo del articulo.

    @Column(length = 150)
    private String subtitulo;

    @Column(columnDefinition = "TEXT")
    private String parrafo1;

    @Column(columnDefinition = "TEXT")
    private String parrafo2;

    @Column(length = 1000)
    private String consejo;

    @Column(length = 150)
    private String subtituloDos;

    @Column(columnDefinition = "TEXT")
    private String parrafo3;

    @Column(length = 500)
    private String recomendacion1;

    @Column(length = 500)
    private String recomendacion2;

    @Column(length = 500)
    private String recomendacion3;


    @Size(max = 500, message = "La URL de imagen no puede superar los 500 caracteres")
    @Column(length = 500)
    private String imagenUrl;

    // Categoría para filtrar en el sitio: Salud, Prevención, Bienestar o Consejos
    @Size(max = 30, message = "La categoría no puede superar los 30 caracteres")
    @Column(length = 30)
    private String categoria;

    @Column(nullable = false)
    private LocalDateTime fechaPublicacion;

    @Column(nullable = false)
    private Boolean activa = true;

    public Novedad() {
    }

    @PrePersist
    public void asignarValoresIniciales() {
        if (fechaPublicacion == null) {
            fechaPublicacion = LocalDateTime.now();
        }
        if (activa == null) {
            activa = true;
        }
        if (categoria == null || categoria.isBlank()) {
            categoria = "Consejos";
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTitulo() {
        return titulo;
    }

    public void setTitulo(String titulo) {
        this.titulo = titulo;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public void setDescripcion(String descripcion) {
        this.descripcion = descripcion;
    }

    public String getImagenUrl() {
        return imagenUrl;
    }

    public void setImagenUrl(String imagenUrl) {
        this.imagenUrl = imagenUrl;
    }

    public String getCategoria() {
        return categoria;
    }

    public void setCategoria(String categoria) {
        this.categoria = categoria;
    }

    public LocalDateTime getFechaPublicacion() {
        return fechaPublicacion;
    }

    public void setFechaPublicacion(LocalDateTime fechaPublicacion) {
        this.fechaPublicacion = fechaPublicacion;
    }

    public Boolean getActiva() {
        return activa;
    }

    public void setActiva(Boolean activa) {
        this.activa = activa;
    }

    public String getSubtitulo() {
        return subtitulo;
    }

    public void setSubtitulo(String subtitulo) {
        this.subtitulo = subtitulo;
    }

    public String getParrafo1() {
        return parrafo1;
    }

    public void setParrafo1(String parrafo1) {
        this.parrafo1 = parrafo1;
    }

    public String getParrafo2() {
        return parrafo2;
    }

    public void setParrafo2(String parrafo2) {
        this.parrafo2 = parrafo2;
    }

    public String getConsejo() {
        return consejo;
    }

    public void setConsejo(String consejo) {
        this.consejo = consejo;
    }

    public String getSubtituloDos() {
        return subtituloDos;
    }

    public void setSubtituloDos(String subtituloDos) {
        this.subtituloDos = subtituloDos;
    }

    public String getParrafo3() {
        return parrafo3;
    }

    public void setParrafo3(String parrafo3) {
        this.parrafo3 = parrafo3;
    }

    public String getRecomendacion1() {
        return recomendacion1;
    }

    public void setRecomendacion1(String recomendacion1) {
        this.recomendacion1 = recomendacion1;
    }

    public String getRecomendacion2() {
        return recomendacion2;
    }

    public void setRecomendacion2(String recomendacion2) {
        this.recomendacion2 = recomendacion2;
    }

    public String getRecomendacion3() {
        return recomendacion3;
    }

    public void setRecomendacion3(String recomendacion3) {
        this.recomendacion3 = recomendacion3;
    }

}
