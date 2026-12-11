package com.patitas.veterinario_service.config;

import java.util.List;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import com.patitas.veterinario_service.model.Veterinario;
import com.patitas.veterinario_service.repository.VeterinarioRepository;

/**
 * Carga el equipo de la clinica la primera vez que se inicia el servicio:
 * 3 medicos veterinarios, 1 tecnico veterinario y 1 recepcionista
 * (los mismos datos que mostraba el sitio antes de conectarse al backend).
 *
 * Se guardan en este orden para que tengan los id 1 a 5, que son los que
 * usan las citas. Si la tabla ya tiene datos no hace nada.
 */
@Component
public class DataInitializer implements CommandLineRunner {

    private final VeterinarioRepository repository;

    public DataInitializer(VeterinarioRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(String... args) {
        if (repository.count() > 0) {
            return;
        }

        List<String> semana = List.of("Lunes", "Martes", "Miércoles", "Jueves", "Viernes");

        repository.save(crear("Dra. Fernanda Ríos", "Médico veterinario", "Médica veterinaria",
                "Consulta general y control de peso", List.of("Perros", "Gatos"), 15,
                "Fundadora de la clínica en 2009. Realiza consultas generales, controles de peso y acompaña a las familias en el cuidado diario de sus mascotas.",
                semana, "09:00 - 14:00", "/img/Dra-Fernanda.webp", "f.rios@patitasfelices.cl"));

        repository.save(crear("Dr. Matías Contreras", "Médico veterinario", "Médico veterinario",
                "Cirugía menor", List.of("Perros", "Gatos"), 9,
                "A cargo de las cirugías menores, como esterilizaciones y suturas, y de los controles postoperatorios.",
                List.of("Martes", "Jueves"), "10:00 - 19:00", "/img/Dr-Matias.jpg", "m.contreras@patitasfelices.cl"));

        repository.save(crear("Dr. Ignacio Pavez", "Médico veterinario", "Médico veterinario",
                "Vacunación, desparasitación y animales exóticos", List.of("Perros", "Gatos", "Conejos", "Aves"), 8,
                "Responsable del calendario de vacunas y desparasitaciones. Es quien atiende a conejos y aves en la clínica.",
                List.of("Lunes", "Miércoles", "Viernes"), "14:00 - 19:00", "/img/Dr-Ignacio.jpg", "i.pavez@patitasfelices.cl"));

        repository.save(crear("Catalina Bravo", "Técnico veterinario", "Técnica veterinaria",
                "Apoyo clínico y procedimientos", List.of("Perros", "Gatos", "Conejos", "Aves"), 5,
                "Apoya a los médicos en consultas y procedimientos, prepara a los pacientes y aplica tratamientos indicados.",
                semana, "09:00 - 18:00", "/img/Catalina-Bravo.jpg", "c.bravo@patitasfelices.cl"));

        repository.save(crear("Josefa Medina", "Recepcionista", "Recepcionista",
                "Atención a clientes y agenda de citas", List.of(), 4,
                "Recibe a las familias, atiende los llamados y gestiona la agenda de citas de la clínica.",
                semana, "09:00 - 19:00", "/img/Josefa-Medina.png", "recepcion@patitasfelices.cl"));
    }

    private Veterinario crear(String nombre, String cargo, String titulo, String area,
                              List<String> especies, int experiencia, String descripcion,
                              List<String> dias, String horario, String imagen, String correo) {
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
