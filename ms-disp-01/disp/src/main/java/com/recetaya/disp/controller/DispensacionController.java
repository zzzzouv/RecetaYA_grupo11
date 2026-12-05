package com.recetaya.disp.controller;

import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import com.recetaya.disp.service.DispensacionService;
import com.recetaya.disp.model.Dispensacion;

@RestController
@RequestMapping("/api/dispensaciones")
public class DispensacionController {

    private final DispensacionService dispensacionService;

    public DispensacionController(DispensacionService dispensacionService) {
        this.dispensacionService = dispensacionService;
    }

    @GetMapping("/reservas")
    public ResponseEntity<String> listarReservas() {
        return ResponseEntity.ok(
                dispensacionService.listarReservas()
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<Dispensacion> buscarPorId(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                dispensacionService.buscarPorId(id)
        );
    }

    @PostMapping("/dispensar/{idReceta}/{idFarmaceutico}")
    public ResponseEntity<?> dispensacionReceta(
            @PathVariable Long idReceta,
            @PathVariable Long idFarmaceutico,
            @AuthenticationPrincipal Jwt jwt) {
        Object idClaim = jwt.getClaim("id");

        if (!(idClaim instanceof Number)) {
            return ResponseEntity
                    .status(HttpStatus.FORBIDDEN)
                    .body("El token no contiene un ID de usuario válido");
        }

        Long idFarmaceuticoJwt = ((Number) idClaim).longValue();

        if (!idFarmaceuticoJwt.equals(idFarmaceutico)) {
            return ResponseEntity
                    .status(HttpStatus.FORBIDDEN)
                    .body("No puedes dispensar en nombre de otro farmacéutico");
        }

        return ResponseEntity.ok(
                dispensacionService.dispensacionReceta(
                        idReceta,
                        idFarmaceuticoJwt
                )
        );
    }
}
