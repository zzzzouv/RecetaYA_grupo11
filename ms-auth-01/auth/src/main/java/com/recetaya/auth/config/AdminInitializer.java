package com.recetaya.auth.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import com.recetaya.auth.model.Rol;
import com.recetaya.auth.model.Usuario;
import com.recetaya.auth.repository.UsuarioRepository;
import com.recetaya.auth.service.UsuarioService;

@Component
public class AdminInitializer implements CommandLineRunner {

    private final UsuarioRepository usuarioRepository;
    private final UsuarioService usuarioService;

    @Value("${admin.email:}")
    private String adminEmail;

    @Value("${admin.password:}")
    private String adminPassword;

    public AdminInitializer(
            UsuarioRepository usuarioRepository,
            UsuarioService usuarioService) {

        this.usuarioRepository = usuarioRepository;
        this.usuarioService = usuarioService;
    }

    @Override
    public void run(String... args) {

        if (adminEmail.isBlank() || adminPassword.isBlank()) {
            return;
        }

        if (usuarioRepository.findByEmail(adminEmail).isEmpty()) {

            Usuario admin = new Usuario();

            admin.setNombre("Administrador");
            admin.setEmail(adminEmail);
            admin.setContrasena(adminPassword);
            admin.setRol(Rol.ADMIN);

            usuarioService.guardarUsuario(admin);

            System.out.println(
                "Administrador inicial creado correctamente"
            );
        }
    }
}
