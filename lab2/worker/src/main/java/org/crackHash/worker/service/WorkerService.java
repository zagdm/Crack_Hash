package org.crackHash.worker.service;

import org.crackHash.internalApi.WorkerRequest;
import org.crackHash.internalApi.WorkerResponse;
import org.crackHash.internalApi.WorkerStatus;
import org.crackHash.worker.util.MD5HashCracker;
import org.crackHash.worker.util.PermutationsParted;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;


import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class WorkerService {
    private static final Logger logger = LoggerFactory.getLogger(WorkerService.class);

    private final RabbitTemplate rabbitTemplate;
    private final long calcPerMs;
    private final long cacheCapacity;
    private final String directExchange;
    private final String workerToManagerQueue;

    private final ConcurrentHashMap<WorkerRequest, WorkerResponse> cacheResponse = new ConcurrentHashMap<>();
    private volatile WorkerStatus currentStatus = null;
    private final Object taskLock = new Object();
    private final AtomicBoolean taskInterrupt = new AtomicBoolean();


    public WorkerService(long calcPerMs, RabbitTemplate rabbitTemplate, long cacheCapacity,
                         String workerToManagerQueue, String directExchange) {
        this.directExchange = directExchange;
        this.workerToManagerQueue = workerToManagerQueue;
        this.calcPerMs = calcPerMs;
        this.cacheCapacity = cacheCapacity;
        this.rabbitTemplate = rabbitTemplate;
    }
    
    public WorkerStatus getStatus(){
        WorkerStatus tempStatus = currentStatus;
        if (tempStatus == null) return null;
        WorkerStatus tempCopy = new WorkerStatus();
        tempCopy.worked = tempStatus.worked;
        tempCopy.lefts = tempStatus.lefts / calcPerMs;
        tempCopy.response = tempStatus.response;
        return tempCopy;
    }

    public void cancelWork(){
        logger.info("Get cancel signal");
        synchronized (taskLock) {
            if (currentStatus != null) {
                taskInterrupt.set(true);
                logger.info("Get cancel for requestId: {} with part: {}", currentStatus.response.requestId, currentStatus.response.partNumber);
                while (taskInterrupt.get()) {try {taskLock.wait();} catch (InterruptedException ignored) {}}
            }
        }
    }

    public void procWorkerRequest(WorkerRequest request){
        logger.info("Getting new crack request for requestId: {} with part: {}", request.requestId, request.partNumber);
        WorkerResponse cached = cacheResponse.get(request);
        if (cached != null) {
            logger.info("Cache hit in memory for for requestId: {} with part: {}", request.requestId, request.partNumber);
            sendResponse(cached, request);
            return;
        }
        executeTask(request);
    }

    private void executeTask(WorkerRequest request){
        logger.info("Starting hash cracking for requestId: {} with part: {}", request.requestId, request.partNumber);
        logger.info("Request: hash={}, maxLength={}", request.hash, request.maxLength);
        executeWork(request);
        WorkerResponse response = currentStatus.response;
        synchronized (taskLock) {
            currentStatus = null;
            if (taskInterrupt.get()) {
                logger.warn("Canceled task for requestId: {} with part: {}", request.requestId, request.partNumber);
                taskInterrupt.set(false);
                taskLock.notifyAll();
                return;
            }
        }
        logger.info("Finished hash cracking for requestId: {} with: {} results", response.requestId, response.answers.words.size());
        sendResponse(response, request);
    }

    private void executeWork(WorkerRequest request){
        if (request.alphabet.isEmpty() || (request.maxLength == 0)) return;
        WorkerStatus temp = new WorkerStatus();
        temp.response = new WorkerResponse();
        temp.response.answers = new WorkerResponse.Answers();
        temp.response.answers.words = new ArrayList<>();
        temp.response.partNumber = request.partNumber;
        temp.response.requestId = request.requestId;
        temp.worked = 0;
        PermutationsParted candidates = PermutationsParted.getCandidates(request.alphabet, request.maxLength, request.partCount, request.partNumber);
        temp.lefts = candidates.count;
        synchronized (taskLock) {currentStatus = temp;}
        for (String candidate : candidates) {
            if (taskInterrupt.get()) return;
            if (MD5HashCracker.hash(candidate).equals(request.hash)) currentStatus.response.answers.words.add(candidate);
            currentStatus.worked++;
            currentStatus.lefts--;
        }
    }

    private void sendResponse(WorkerResponse response, WorkerRequest request){
        if (cacheResponse.size() > cacheCapacity) cacheResponse.clear();
        cacheResponse.put(request, response);
        try {
            rabbitTemplate.convertAndSend(directExchange, workerToManagerQueue, response,
                    message -> { message.getMessageProperties().setDeliveryMode(
                            org.springframework.amqp.core.MessageDeliveryMode.PERSISTENT);
                        return message;
                    }
            );
            logger.info("Successfully sent results to manager for requestId {}", response.requestId);
        } catch (Exception e) {
            logger.warn("Failed sending, saving to in cache requestId: {} with part: {}", request.requestId, request.partNumber);
        }
    }
}