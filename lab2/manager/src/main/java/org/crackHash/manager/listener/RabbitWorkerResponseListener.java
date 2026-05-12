package org.crackHash.manager.listener;

import com.rabbitmq.client.Channel;
import org.crackHash.internalApi.WorkerResponse;
import org.crackHash.manager.service.ManagerService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class RabbitWorkerResponseListener {
    private final ManagerService managerService;
    private static final Logger logger = LoggerFactory.getLogger(RabbitWorkerResponseListener.class);

    public RabbitWorkerResponseListener(ManagerService managerService) {
        this.managerService = managerService;
    }

    @RabbitListener(queues = "${crackhash.rabbitmq.worker_to_manager_queue.name}", ackMode = "MANUAL")
    public void handleWorkerResult(@Payload WorkerResponse response, Message message, Channel channel) {
        try {
            managerService.procWorkerResponse(response);
            if (channel.isOpen()) {
                channel.basicAck(message.getMessageProperties().getDeliveryTag(), false);
                logger.info("Response collect successfully for requestId: {} with part {}", response.requestId, response.partNumber);
            } else {
                logger.error("Channel is closed, cannot acknowledge message with delivery tag {}", message.getMessageProperties().getDeliveryTag());
            }
        } catch (Exception e) {
            try {
                if (channel.isOpen()) {
                    channel.basicNack(message.getMessageProperties().getDeliveryTag(), false, true);
                }
                logger.error("Error processing response {} with part {}: {}", response.requestId, response.partNumber, e.getMessage(), e);
            } catch (IOException ioException) {
                logger.error("Error sending NACK for response {} with part {}: {}", response.requestId, response.partNumber, ioException.getMessage(), ioException);
            }
        }
    }
}
