package com.recetaya.rec.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.recetaya.rec.dto.ReservaRequestDTO;

import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageResponse;

import tools.jackson.databind.ObjectMapper;

@Service
@ConditionalOnProperty(
    name = "services.reserva.mode",
    havingValue = "sqs"
)
public class SqsPublisherService {

    private final SqsClient sqsClient;
    private final ObjectMapper objectMapper;
    private final String queueUrl;

    public SqsPublisherService(
            SqsClient sqsClient,
            ObjectMapper objectMapper,
            @Value("${aws.sqs.queue-url:}") String queueUrl) {

        if (queueUrl.isBlank()) {
            throw new IllegalArgumentException(
                "Debes configurar SQS_QUEUE_URL"
            );
        }

        this.sqsClient = sqsClient;
        this.objectMapper = objectMapper;
        this.queueUrl = queueUrl;
    }

    public String publicarReserva(ReservaRequestDTO reserva) {

        String mensaje = objectMapper.writeValueAsString(reserva);

        SendMessageRequest request = SendMessageRequest.builder()
                .queueUrl(queueUrl)
                .messageBody(mensaje)
                .build();

        SendMessageResponse response = sqsClient.sendMessage(request);

        return response.messageId();
    }
}
