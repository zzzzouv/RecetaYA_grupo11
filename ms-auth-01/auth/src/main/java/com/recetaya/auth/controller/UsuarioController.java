package com.recetaya.auth.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.recetaya.auth.dto.LoginResponse;
import com.recetaya.auth.model.Usuario;
import com.recetaya.auth.security.JwtService;
import com.recetaya.auth.service.UsuarioService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {

    private final UsuarioService usuarioService;
    private final JwtService jwtService;

    public UsuarioController(
            UsuarioService usuarioService,
            JwtService jwtService) {

        this.usuarioService = usuarioService;
        this.jwtService = jwtService;
    }

    @GetMapping
    public List<Usuario> listarUsuarios() {
        return usuarioService.listarUsuarios();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Usuario> buscarPorId(@PathVariable Long id) {
        Usuario usuario = usuarioService.buscarPorId(id);

        if (usuario == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(usuario);
    }

    @GetMapping("/validacion")
    public ResponseEntity<String> validarRol(
            Authentication authentication) {

        if (authentication == null
                || !authentication.isAuthenticated()) {
            return ResponseEntity
                    .status(HttpStatus.UNAUTHORIZED)
                    .body("Usuario no autenticado");
        }

        boolean rolAutorizado = authentication.getAuthorities()
                .stream()
                .anyMatch(autoridad ->
                    autoridad.getAuthority().equals("ROLE_MEDICO")
                    || autoridad.getAuthority().equals("ROLE_FARMACEUTICO")
                );

        if (!rolAutorizado) {
            return ResponseEntity
                    .status(HttpStatus.FORBIDDEN)
                    .body("Rol no autorizado");
        }

        return ResponseEntity.ok("Rol autorizado");
    }

    @PostMapping
    public ResponseEntity<Usuario> crearUsuario(
            @Valid @RequestBody Usuario usuario) {

        Usuario nuevoUsuario = usuarioService.guardarUsuario(usuario);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(nuevoUsuario);
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @RequestBody Usuario datosLogin) {

        Usuario usuario = usuarioService.login(
                datosLogin.getEmail(),
                datosLogin.getContrasena()
        );

        if (usuario == null) {
            return ResponseEntity
                    .status(HttpStatus.UNAUTHORIZED)
                    .build();
        }

        String token = jwtService.generarToken(usuario);

        LoginResponse respuesta = new LoginResponse(
                token,
                "Bearer",
                usuario.getId(),
                usuario.getNombre(),
                usuario.getEmail(),
                usuario.getRol().name()
        );

        return ResponseEntity.ok(respuesta);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Usuario> actualizarUsuario(
            @PathVariable Long id,
            @RequestBody Usuario usuarioActualizado) {

        Usuario usuario = usuarioService.actualizarUsuario(
                id, usuarioActualizado
        );

        if (usuario == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(usuario);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminarUsuario(
            @PathVariable Long id) {

        usuarioService.eliminarUsuario(id);

        return ResponseEntity.noContent().build();
    }
}
