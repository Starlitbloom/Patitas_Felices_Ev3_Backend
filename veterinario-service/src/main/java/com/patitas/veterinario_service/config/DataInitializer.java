
package com.patitas.veterinario_service.config;

import java.util.List;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import com.patitas.veterinario_service.model.Veterinario;
import com.patitas.veterinario_service.repository.VeterinarioRepository;

/**
 * Carga los integrantes originales de Patitas Felices.
 * Agrega solamente los integrantes que no existen.
 * Conserva los registros y modificaciones existentes.
 */
@Component
public class DataInitializer implements CommandLineRunner {

    private final VeterinarioRepository repository;

    public DataInitializer(VeterinarioRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(String... args) {

        List<String> semana = List.of(
                "Lunes", "Martes", "Miércoles",
                "Jueves", "Viernes"
        );

        guardarSiNoExiste(crear(
                "Dra. Fernanda Ríos",
                "Médico veterinario",
                "Médica veterinaria",
                "Consulta general y control de peso",
                List.of("Perros", "Gatos"),
                15,
                "Fundadora de la clínica en 2009. Realiza consultas generales, controles de peso y acompaña a las familias en el cuidado diario de sus mascotas.",
                semana,
                "09:00 - 14:00",
                "/img/Dra-Fernanda.webp",
                "f.rios@patitasfelices.cl"
        ));

        guardarSiNoExiste(crear(
                "Dr. Matías Contreras",
                "Médico veterinario",
                "Médico veterinario",
                "Cirugía menor",
                List.of("Perros", "Gatos"),
                9,
                "A cargo de las cirugías menores, como esterilizaciones y suturas, y de los controles postoperatorios.",
                List.of("Martes", "Jueves"),
                "10:00 - 19:00",
                "/img/Dr-Matias.jpg",
                "m.contreras@patitasfelices.cl"
        ));

        guardarSiNoExiste(crear(
                "Dr. Ignacio Pavez",
                "Médico veterinario",
                "Médico veterinario",
                "Vacunación, desparasitación y animales exóticos",
                List.of("Perros", "Gatos", "Conejos", "Aves"),
                8,
                "Responsable del calendario de vacunas y desparasitaciones. Es quien atiende a conejos y aves en la clínica.",
                List.of("Lunes", "Miércoles", "Viernes"),
                "14:00 - 19:00",
                "/img/Dr-Ignacio.jpg",
                "i.pavez@patitasfelices.cl"
        ));

        guardarSiNoExiste(crear(
                "Catalina Bravo",
                "Técnico veterinario",
                "Técnica veterinaria",
                "Apoyo clínico y procedimientos",
                List.of("Perros", "Gatos", "Conejos", "Aves"),
                5,
                "Apoya a los médicos en consultas y procedimientos, prepara a los pacientes y aplica tratamientos indicados.",
                semana,
                "09:00 - 18:00",
                "/img/Catalina-Bravo.jpg",
                "c.bravo@patitasfelices.cl"
        ));

        guardarSiNoExiste(crear(
                "Josefa Medina",
                "Recepcionista",
                "Recepcionista",
                "Atención a clientes y agenda de citas",
                List.of(),
                4,
                "Recibe a las familias, atiende los llamados y gestiona la agenda de citas de la clínica.",
                semana,
                "09:00 - 19:00",
                "/img/Josefa-Medina.png",
                "recepcion@patitasfelices.cl"
        ));
    }

    private void guardarSiNoExiste(Veterinario veterinario) {

        boolean existe = repository.findAll().stream()
                .anyMatch(v -> veterinario.getCorreo()
                        .equalsIgnoreCase(v.getCorreo()));

        if (!existe) {
            repository.save(veterinario);
            System.out.println(
                    "[Patitas Felices] Integrante agregado: "
                    + veterinario.getNombre()
            );
        }
    }

    private Veterinario crear(
            String nombre,
            String cargo,
            String titulo,
            String area,
            List<String> especies,
            int experiencia,
            String descripcion,
            List<String> dias,
            String horario,
            String imagen,
            String correo) {

        Veterinario v = new Veterinario();

        v.setNombre(nombre);
        v.setCargo(cargo);
        v.setTitulo(titulo);
        v.setArea(area);
        v.setEspecies(new java.util.ArrayList<>(especies));
        v.setExperiencia(experiencia);
        v.setDescripcion(descripcion);
        v.setDias(new java.util.ArrayList<>(dias));
        v.setHorario(horario);
        v.setImagen(imagen);
        v.setCorreo(correo);

        return v;
    }
}
