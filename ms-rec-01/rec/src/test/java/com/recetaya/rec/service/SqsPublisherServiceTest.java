package com.recetaya.rec.service;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.recetaya.rec.dto.ReservaItemDTO;
import com.recetaya.rec.dto.ReservaRequestDTO;

import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageResponse;

import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SqsPublisherServiceTest {

    @Test
    void debePublicarSolicitudDeReserva() {

        SqsClient sqsClient = mock(SqsClient.class);

        ObjectMapper objectMapper = new ObjectMapper();

        String queueUrl =
                "http://localhost:4566/000000000000/reservas";

        SqsPublisherService publisher =
                new SqsPublisherService(
                        sqsClient,
                        objectMapper,
                        queueUrl
                );

        ReservaRequestDTO reserva = new ReservaRequestDTO();

        reserva.setIdReceta(37L);
        reserva.setIdSucursal(1L);

        reserva.setItems(
                List.of(new ReservaItemDTO(1L, 3))
        );
        when(sqsClient.sendMessage(any(SendMessageRequest.class)))
                .thenReturn(
                    SendMessageResponse.builder()
                            .messageId("mensaje-prueba-001")
                            .build()
                );

        String messageId = publisher.publicarReserva(reserva);

        ArgumentCaptor<SendMessageRequest> captor =
                ArgumentCaptor.forClass(SendMessageRequest.class);

        verify(sqsClient, times(1))
                .sendMessage(captor.capture());

        SendMessageRequest mensaje = captor.getValue();

        assertEquals("mensaje-prueba-001", messageId);

        assertEquals(queueUrl, mensaje.queueUrl());

        var contenido = objectMapper.readTree(
                mensaje.messageBody()
        );

        assertEquals(37L, contenido.get("idReceta").asLong());
        assertEquals(1L, contenido.get("idSucursal").asLong());

        assertEquals(
                1L,
                contenido.get("items").get(0)
                        .get("idMedicamento").asLong()
        );

        assertEquals(
                3,
                contenido.get("items").get(0)
                        .get("cantidad").asInt()
        );
    }
}
