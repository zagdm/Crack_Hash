package org.crackHash.worker.listener;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import java.io.IOException;
import org.crackHash.worker.service.WorkerService;
import org.crackHash.internalApi.WorkerRequest;

import com.rabbitmq.client.Channel;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.messaging.handler.annotation.Payload;

@Component
public class RabbitTaskListener {
    private static final Logger logger = LoggerFactory.getLogger(RabbitTaskListener.class);

    private final WorkerService workerService;
    public RabbitTaskListener(WorkerService workerService) {
        this.workerService = workerService;
    }

    @RabbitListener(queues = "${crackhash.rabbitmq.manager_to_worker_queue.name}", ackMode = "MANUAL")
    public void receiveRequest(@Payload WorkerRequest request, Message message, Channel channel) {
        logger.info("Worker listener received task {} with part {}", request.requestId, request.partNumber);
        try {
            workerService.procWorkerRequest(request);
            if (channel.isOpen()) {
                channel.basicAck(message.getMessageProperties().getDeliveryTag(), false);
                logger.info("Task completed successfully for requestId: {} with part {}", request.requestId, request.partNumber);
            } else {
                logger.error("Channel is closed, cannot acknowledge message with delivery tag {}", message.getMessageProperties().getDeliveryTag());
            }
        } catch (Exception e) {
            try {
                if (channel.isOpen()) {
                    channel.basicNack(message.getMessageProperties().getDeliveryTag(), false, true);
                }
                logger.error("Error processing task {} with part {}: {}", request.requestId, request.partNumber, e.getMessage(), e);
            } catch (IOException ioException) {
                logger.error("Error sending NACK for task {} with part {}: {}", request.requestId, request.partNumber, ioException.getMessage(), ioException);
            }
        }
    }
}
