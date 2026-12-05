package com.recetaya.disp.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import com.recetaya.disp.model.Dispensacion;
import com.recetaya.disp.model.EstadoDispensacion;
import com.recetaya.disp.repository.DispensacionRepository;
import org.springframework.web.client.RestClient;
import com.recetaya.disp.exception.DispensacionException;

@Service
public class DispensacionService {

    private final DispensacionRepository dispensacionRepository;
    private final RestClient inventarioClient;
    private final RestClient recetasClient;

    public DispensacionService(
            DispensacionRepository dispensacionRepository,
            @Value("${services.inventario.base-url:http://localhost:8083}") String inventarioBaseUrl,
            @Value("${services.recetas.base-url:http://localhost:8082}") String recetasBaseUrl) {

        this.dispensacionRepository = dispensacionRepository;

        this.inventarioClient = RestClient.builder()
                .baseUrl(inventarioBaseUrl)
                .build();

        this.recetasClient = RestClient.builder()
                .baseUrl(recetasBaseUrl)
                .build();
    }

    public List<Dispensacion> listarDispensaciones() {
        return dispensacionRepository.findAll();
    }

    public Dispensacion buscarPorId(Long id) {
        return dispensacionRepository.findById(id)
                .orElseThrow(() -> new DispensacionException(id));
    }

    public Dispensacion crearDispensacion(Dispensacion dispensacion) {

        dispensacion.setFecha(LocalDateTime.now());
        dispensacion.setEstado(
                EstadoDispensacion.PENDIENTE_DISPENSACION
        );

        return dispensacionRepository.save(dispensacion);
    }

    public Dispensacion actualizarDispensacion(
            Long id,
            Dispensacion dispensacionActualizada) {

        Dispensacion dispensacion = dispensacionRepository
                .findById(id)
                .orElseThrow(() -> new DispensacionException(id));

        dispensacion.setRecetaId(dispensacionActualizada.getRecetaId());
        dispensacion.setFarmaceuticoId(dispensacionActualizada.getFarmaceuticoId());
        dispensacion.setFarmaceuticoNombre(dispensacionActualizada.getFarmaceuticoNombre());
        dispensacion.setFecha(dispensacionActualizada.getFecha());
        dispensacion.setEstado(dispensacionActualizada.getEstado());

        return dispensacionRepository.save(dispensacion);
    }

    public void eliminarDispensacion(Long id) {

        if (!dispensacionRepository.existsById(id)) {
            throw new DispensacionException(id);
        }

        dispensacionRepository.deleteById(id);
    }

    public List<Dispensacion> listarPorEstado(
            EstadoDispensacion estado) {

        return dispensacionRepository.findByEstado(estado);
    }

    public String listarReservas() {

        return inventarioClient.get()
                .uri("/api/inventario/reservas")
                .headers(headers ->
                    headers.setBearerAuth(obtenerTokenJwt())
                )
                .retrieve()
                .body(String.class);
    }

    public Dispensacion dispensacionReceta(
            Long idReceta,
            Long idFarmaceutico) {

        inventarioClient.put()
                .uri("/api/inventario/reservas/receta/{idReceta}/dispensar", idReceta)
                .headers(headers ->
                    headers.setBearerAuth(obtenerTokenJwt())
                )
                .retrieve()
                .body(String.class);

        recetasClient.put()
                .uri("/api/recetas/{idReceta}/estado/DISPENSADA", idReceta)
                .headers(headers ->
                    headers.setBearerAuth(obtenerTokenJwt())
                )
                .retrieve()
                .body(String.class);

        Dispensacion dispensacion = new Dispensacion();

        dispensacion.setRecetaId(idReceta);
        dispensacion.setFarmaceuticoId(idFarmaceutico);
        dispensacion.setFecha(LocalDateTime.now());
        dispensacion.setEstado(EstadoDispensacion.DISPENSADA);

        return dispensacionRepository.save(dispensacion);
    }

    private String obtenerTokenJwt() {

        Authentication authentication =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        if (authentication instanceof JwtAuthenticationToken jwtAuthentication) {

            return jwtAuthentication.getToken()
                    .getTokenValue();
        }

        throw new IllegalStateException(
                "No se encontró un token JWT válido"
        );
    }
}
