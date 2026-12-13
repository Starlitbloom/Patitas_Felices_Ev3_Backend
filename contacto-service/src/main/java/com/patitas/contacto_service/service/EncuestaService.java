package com.patitas.contacto_service.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.patitas.contacto_service.model.EncuestaSatisfaccion;
import com.patitas.contacto_service.repository.EncuestaSatisfaccionRepository;

import lombok.RequiredArgsConstructor;

/**
 * Encuestas de satisfacción: guardar respuestas y calcular los promedios para Reportes.
 */
@Service
@Transactional
@RequiredArgsConstructor
public class EncuestaService {

    /** Preguntas en el orden en que se muestran (clave del JSON -> texto). */
    public static final Map<String, String> PREGUNTAS = preguntas();

    static final int MAX_COMENTARIOS = 5;

    private final EncuestaSatisfaccionRepository encuestaRepository;

    private static Map<String, String> preguntas() {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("atencionVeterinario", "Atención del veterinario/a");
        p.put("consulta", "Consulta o servicio recibido");
        p.put("recepcion", "Atención en recepción");
        p.put("instalaciones", "Instalaciones y limpieza");
        p.put("recomendacion", "¿Nos recomendarías?");
        return p;
    }

    /* ---------------- CREAR ---------------- */

    public EncuestaSatisfaccion responder(EncuestaSatisfaccion datos, String correoUsuario) {
        validar(datos);
        datos.setId(null);
        datos.setVeterinario(textoOpcional(datos.getVeterinario()));
        datos.setServicio(textoOpcional(datos.getServicio()));
        datos.setComentario(textoOpcional(datos.getComentario()));
        datos.setNombre(textoOpcional(datos.getNombre()));
        datos.setCorreoUsuario(correoUsuario);
        return encuestaRepository.save(datos);
    }

    /* ---------------- LEER ---------------- */

    @Transactional(readOnly = true)
    public List<EncuestaSatisfaccion> listar() {
        return encuestaRepository.findAllByOrderByFechaDesc();
    }

    /**
     * Resumen para Reportes:
     * total, promedio general, promedio por pregunta, cantidad por estrellas,
     * promedio por veterinario y por servicio, y los últimos comentarios.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> estadisticas() {
        List<EncuestaSatisfaccion> encuestas = encuestaRepository.findAllByOrderByFechaDesc();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("total", encuestas.size());
        r.put("promedioGeneral", redondear(encuestas.stream().mapToDouble(EncuestaSatisfaccion::getPromedio).average().orElse(0)));

        List<Map<String, Object>> porPregunta = new ArrayList<>();
        promedioPregunta(porPregunta, encuestas, "atencionVeterinario", EncuestaSatisfaccion::getAtencionVeterinario);
        promedioPregunta(porPregunta, encuestas, "consulta", EncuestaSatisfaccion::getConsulta);
        promedioPregunta(porPregunta, encuestas, "recepcion", EncuestaSatisfaccion::getRecepcion);
        promedioPregunta(porPregunta, encuestas, "instalaciones", EncuestaSatisfaccion::getInstalaciones);
        promedioPregunta(porPregunta, encuestas, "recomendacion", EncuestaSatisfaccion::getRecomendacion);
        r.put("porPregunta", porPregunta);

        // Cuántas encuestas quedaron en 1, 2, 3, 4 o 5 estrellas (promedio redondeado)
        Map<Integer, Long> estrellas = new TreeMap<>();
        for (int i = 1; i <= 5; i++) {
            estrellas.put(i, 0L);
        }
        encuestas.forEach(e -> estrellas.merge((int) Math.max(1, Math.round(e.getPromedio())), 1L, Long::sum));
        List<Map<String, Object>> distribucion = new ArrayList<>();
        estrellas.forEach((k, v) -> distribucion.add(fila("estrellas", k, v, null)));
        r.put("distribucion", distribucion);

        r.put("porVeterinario", agrupar(encuestas, EncuestaSatisfaccion::getVeterinario));
        r.put("porServicio", agrupar(encuestas, EncuestaSatisfaccion::getServicio));

        List<Map<String, Object>> comentarios = encuestas.stream()
            .filter(e -> e.getComentario() != null && !e.getComentario().isBlank())
            .limit(MAX_COMENTARIOS)
            .map(e -> {
                Map<String, Object> c = new LinkedHashMap<>();
                c.put("fecha", e.getFecha());
                c.put("promedio", e.getPromedio());
                c.put("veterinario", e.getVeterinario());
                c.put("comentario", e.getComentario());
                return c;
            })
            .toList();
        r.put("ultimosComentarios", comentarios);
        return r;
    }

    private static void promedioPregunta(List<Map<String, Object>> salida, List<EncuestaSatisfaccion> encuestas,
                                         String clave, ToIntFunction<EncuestaSatisfaccion> nota) {
        double promedio = encuestas.stream().mapToInt(nota).average().orElse(0);
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("clave", clave);
        f.put("pregunta", PREGUNTAS.get(clave));
        f.put("promedio", redondear(promedio));
        salida.add(f);
    }

    /** Promedio y cantidad por veterinario o por servicio (los que no lo indicaron se omiten). */
    private static List<Map<String, Object>> agrupar(List<EncuestaSatisfaccion> encuestas,
                                                     Function<EncuestaSatisfaccion, String> clave) {
        Map<String, List<EncuestaSatisfaccion>> grupos = encuestas.stream()
            .filter(e -> clave.apply(e) != null && !clave.apply(e).isBlank())
            .collect(Collectors.groupingBy(clave, LinkedHashMap::new, Collectors.toList()));
        return grupos.entrySet().stream()
            .map(g -> fila("nombre", g.getKey(), (long) g.getValue().size(),
                redondear(g.getValue().stream().mapToDouble(EncuestaSatisfaccion::getPromedio).average().orElse(0))))
            .sorted(Comparator.comparing((Map<String, Object> f) -> (Double) f.get("promedio")).reversed())
            .toList();
    }

    private static Map<String, Object> fila(String nombreClave, Object valor, Long cantidad, Double promedio) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put(nombreClave, valor);
        f.put("cantidad", cantidad);
        if (promedio != null) {
            f.put("promedio", promedio);
        }
        return f;
    }

    private static double redondear(double valor) {
        return Math.round(valor * 10.0) / 10.0;
    }

    /* ---------------- Validaciones ---------------- */

    void validar(EncuestaSatisfaccion d) {
        nota("atencionVeterinario", d.getAtencionVeterinario());
        nota("consulta", d.getConsulta());
        nota("recepcion", d.getRecepcion());
        nota("instalaciones", d.getInstalaciones());
        nota("recomendacion", d.getRecomendacion());
        largo("veterinario", d.getVeterinario(), 80, "El nombre del veterinario");
        largo("servicio", d.getServicio(), 80, "El servicio");
        largo("nombre", d.getNombre(), 60, "El nombre");
        largo("comentario", d.getComentario(), 500, "El comentario");
        if (d.getMascotaId() != null && d.getMascotaId() <= 0) {
            throw new NegocioException("mascotaId", "La mascota indicada no es válida.");
        }
    }

    private static void nota(String campo, Integer valor) {
        if (valor == null) {
            throw new NegocioException(campo, "Elige de 1 a 5 estrellas en: " + PREGUNTAS.get(campo) + ".");
        }
        if (valor < 1 || valor > 5) {
            throw new NegocioException(campo, "La nota debe estar entre 1 y 5 estrellas.");
        }
    }

    private static void largo(String campo, String valor, int maximo, String nombre) {
        if (valor != null && valor.trim().length() > maximo) {
            throw new NegocioException(campo, nombre + " no puede superar los " + maximo + " caracteres.");
        }
    }

    private static String textoOpcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
