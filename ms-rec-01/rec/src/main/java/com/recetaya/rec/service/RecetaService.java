package com.recetaya.rec.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.recetaya.rec.dto.ReservaItemDTO;
import com.recetaya.rec.dto.ReservaRequestDTO;
import com.recetaya.rec.exception.RecetaException;
import com.recetaya.rec.model.EstadoReceta;
import com.recetaya.rec.model.Receta;
import com.recetaya.rec.repository.RecetaRepository;

@Service
public class RecetaService {

    private final RecetaRepository recetaRepository;
    private final RestClient inventarioClient;
    private final ObjectProvider<SqsPublisherService> sqsPublisher;
    private final String reservaMode;

    public RecetaService(
            RecetaRepository recetaRepository,
            ObjectProvider<SqsPublisherService> sqsPublisher,
            @Value("${services.reserva.mode:sync}") String reservaMode,
            @Value("${services.inventario.base-url:http://localhost:8083}") String inventarioBaseUrl) {

        if (!"sync".equals(reservaMode) && !"sqs".equals(reservaMode)) {
            throw new IllegalArgumentException(
                    "RESERVA_MODE debe ser sync o sqs"
            );
        }

        this.recetaRepository = recetaRepository;
        this.sqsPublisher = sqsPublisher;
        this.reservaMode = reservaMode;

        this.inventarioClient = RestClient.builder()
                .baseUrl(inventarioBaseUrl)
                .build();
    }

    public List<Receta> listarRecetas() {
        return recetaRepository.findAll();
    }

    public Receta buscarPorId(Long id) {
        return recetaRepository.findById(id)
                .orElseThrow(() -> new RecetaException(id));
    }

    public Receta crearReceta(Receta receta) {

        receta.setFecha(LocalDateTime.now());
        receta.setEstado(EstadoReceta.PENDIENTE_RESERVA);

        receta.setReservaPublicada(
                "sqs".equals(reservaMode) ? Boolean.FALSE : null
        );

        receta.getDetalles()
                .forEach(detalle -> detalle.setReceta(receta));

        Receta recetaGuardada = recetaRepository.save(receta);

        if ("sqs".equals(reservaMode)) {

            try {
                return publicarReservaPendiente(recetaGuardada);

            } catch (Exception ex) {
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "No se pudo confirmar la publicacion de la reserva",
                        ex
                );
            }
        }

        ReservaRequestDTO request =
                construirSolicitudReserva(recetaGuardada);

        try {
            inventarioClient.post()
                    .uri("/api/inventario/reservas")
                    .headers(headers ->
                            headers.setBearerAuth(obtenerTokenJwt())
                    )
                    .body(request)
                    .retrieve()
                    .body(String.class);

            recetaGuardada.setEstado(EstadoReceta.STOCK_RESERVADO);

        } catch (Exception ex) {
            recetaGuardada.setEstado(EstadoReceta.SIN_STOCK);
        }

        return recetaRepository.save(recetaGuardada);
    }

    private ReservaRequestDTO construirSolicitudReserva(Receta receta) {

        ReservaRequestDTO request = new ReservaRequestDTO();

        request.setIdReceta(receta.getId());
        request.setIdSucursal(receta.getSucursalId());

        List<ReservaItemDTO> items = receta.getDetalles()
                .stream()
                .map(detalle -> new ReservaItemDTO(
                        detalle.getMedicamentoId(),
                        detalle.getCantidad()
                ))
                .toList();

        request.setItems(items);

        return request;
    }

    public Receta publicarReservaPendiente(Receta receta) {

        if (!"sqs".equals(reservaMode)) {
            throw new IllegalStateException(
                    "El modo SQS no esta habilitado"
            );
        }

        if (receta.getEstado() != EstadoReceta.PENDIENTE_RESERVA
                || !Boolean.FALSE.equals(receta.getReservaPublicada())) {

            return receta;
        }

        ReservaRequestDTO request =
                construirSolicitudReserva(receta);

        sqsPublisher.getObject().publicarReserva(request);

        receta.setReservaPublicada(true);

        return recetaRepository.save(receta);
    }

    public Receta actualizarReceta(Long id, Receta recetaActualizada) {

        Receta receta = recetaRepository.findById(id)
                .orElseThrow(() -> new RecetaException(id));

        receta.setPaciente(recetaActualizada.getPaciente());
        receta.setSucursalId(recetaActualizada.getSucursalId());
        receta.setSucursal(recetaActualizada.getSucursal());

        return recetaRepository.save(receta);
    }

    public void eliminarReceta(Long id) {

        if (!recetaRepository.existsById(id)) {
            throw new RecetaException(id);
        }

        recetaRepository.deleteById(id);
    }

    public List<Receta> listarPorEstado(EstadoReceta estado) {
        return recetaRepository.findByEstado(estado);
    }

    public Receta actualizarEstado(Long id, EstadoReceta estado) {

        Receta receta = recetaRepository.findById(id)
                .orElseThrow(() -> new RecetaException(id));

        EstadoReceta estadoActual = receta.getEstado();

        if (estadoActual == estado) {
            return receta;
        }

        boolean transicionValida =
                (estadoActual == EstadoReceta.PENDIENTE_RESERVA
                    && (estado == EstadoReceta.STOCK_RESERVADO
                        || estado == EstadoReceta.SIN_STOCK))

                || (estadoActual == EstadoReceta.STOCK_RESERVADO
                    && estado == EstadoReceta.DISPENSADA);

        if (!transicionValida) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Transicion de estado no permitida"
            );
        }

        receta.setEstado(estado);

        return recetaRepository.save(receta);
    }

    private String obtenerTokenJwt() {

        Authentication authentication =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        if (authentication instanceof JwtAuthenticationToken jwt) {
            return jwt.getToken().getTokenValue();
        }

        throw new IllegalStateException(
                "No existe un token JWT autenticado"
        );
    }
}
