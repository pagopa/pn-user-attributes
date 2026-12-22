package it.pagopa.pn.user.attributes.middleware.queue.sqs;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import it.pagopa.pn.api.dto.events.StandardEventHeader;
import it.pagopa.pn.user.attributes.middleware.queue.entities.Action;
import it.pagopa.pn.user.attributes.middleware.queue.entities.ActionEvent;
import it.pagopa.pn.user.attributes.middleware.queue.entities.ActionType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.GetQueueUrlRequest;
import software.amazon.awssdk.services.sqs.model.GetQueueUrlResponse;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageResponse;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SqsActionProducerTest {

    private static final String QUEUE_URL = "http://localhost/queue";
    private static final String TOPIC = "local-user-attributes-actions";

    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @Mock
    private SqsClient sqsClient;

    @Test
    void constructor_validClient_doesNotResolveQueueUrl() {
        new SqsActionProducer(sqsClient, TOPIC, objectMapper);

        verify(sqsClient, never()).getQueueUrl(any(GetQueueUrlRequest.class));
    }

    @Test
    void push_twoConsecutivePushes_resolvesQueueUrlOnceAndUsesIt() {
        when(sqsClient.getQueueUrl(any(GetQueueUrlRequest.class)))
                .thenReturn(GetQueueUrlResponse.builder().queueUrl(QUEUE_URL).build());
        when(sqsClient.sendMessage(any(SendMessageRequest.class)))
                .thenReturn(SendMessageResponse.builder().build());
        SqsActionProducer producer = new SqsActionProducer(sqsClient, TOPIC, objectMapper);

        producer.push(buildEvent("action-1"));
        producer.push(buildEvent("action-2"));

        ArgumentCaptor<GetQueueUrlRequest> queueUrlCaptor = ArgumentCaptor.forClass(GetQueueUrlRequest.class);
        verify(sqsClient, times(1)).getQueueUrl(queueUrlCaptor.capture());
        assertEquals(TOPIC, queueUrlCaptor.getValue().queueName());
        ArgumentCaptor<SendMessageRequest> captor = ArgumentCaptor.forClass(SendMessageRequest.class);
        verify(sqsClient, times(2)).sendMessage(captor.capture());
        captor.getAllValues().forEach(request -> assertEquals(QUEUE_URL, request.queueUrl()));
    }

    private ActionEvent buildEvent(String actionId) {
        Action action = Action.builder()
                .actionId(actionId)
                .internalId("internalId")
                .timestamp(Instant.now())
                .type(ActionType.SEND_MESSAGE_ACTION)
                .build();
        return ActionEvent.builder()
                .header(StandardEventHeader.builder()
                        .publisher("userAttributes")
                        .eventId(actionId)
                        .createdAt(Instant.now())
                        .iun(actionId)
                        .eventType(ActionType.SEND_MESSAGE_ACTION.name())
                        .build())
                .payload(action)
                .build();
    }
}
