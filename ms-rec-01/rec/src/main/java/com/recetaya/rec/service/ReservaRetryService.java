package com.recetaya.rec.service;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recetaya.rec.model.EstadoReceta;
import com.recetaya.rec.model.Receta;
import com.recetaya.rec.repository.RecetaRepository;

@Service
@ConditionalOnProperty(
    name = "services.reserva.mode",
    havingValue = "sqs"
)
public class ReservaRetryService {

    private static final Logger logger =
            LoggerFactory.getLogger(ReservaRetryService.class);

    private final RecetaRepository recetaRepository;
    private final RecetaService recetaService;

    public ReservaRetryService(
            RecetaRepository recetaRepository,
            RecetaService recetaService) {

        this.recetaRepository = recetaRepository;
        this.recetaService = recetaService;
    }

    @Scheduled(fixedDelay = 30000, initialDelay = 30000)
    @Transactional
    public void reintentarReservasPendientes() {

        List<Receta> pendientes =
                recetaRepository
                    .findByEstadoAndReservaPublicadaFalse(
                        EstadoReceta.PENDIENTE_RESERVA
                    );

        for (Receta receta : pendientes) {

            try {

                recetaService.publicarReservaPendiente(receta);

                logger.info(
                    "Publicacion recuperada para receta {}",
                    receta.getId()
                );

            } catch (Exception ex) {

                logger.warn(
                    "No se pudo republicar la receta {}: {}",
                    receta.getId(),
                    ex.getClass().getSimpleName()
                );
            }
        }
    }
}
