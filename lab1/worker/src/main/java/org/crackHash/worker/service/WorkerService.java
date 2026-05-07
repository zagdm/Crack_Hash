package org.crackHash.worker.service;

import org.crackHash.internalApi.WorkerRequest;
import org.crackHash.internalApi.WorkerResponse;
import org.crackHash.internalApi.WorkerStatus;
import org.crackHash.worker.util.MD5HashCracker;
import org.crackHash.worker.util.PermutationsParted;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;


import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

@Service
public class WorkerService {
    private static final Logger logger = LoggerFactory.getLogger(WorkerService.class);

    private final RestTemplate responseRestTemplate;
    private final String managerUrl;
    private final ExecutorService executorWorker = Executors.newSingleThreadExecutor();
    private final ExecutorService executorStarter = Executors.newSingleThreadExecutor();


    private final long calcPerMs;
    
    private volatile WorkerStatus currentStatus = null;
    private WorkerRequest lastRequest = null;
    private Future<?> currentTask;
    private final Object taskLock = new Object();


    public WorkerService(RestTemplate responseRestTemplate, String managerUrl, long calcPerMs) {
        this.responseRestTemplate = responseRestTemplate;
        this.managerUrl = managerUrl;
        this.calcPerMs = calcPerMs;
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
        executorStarter.submit( () -> {
            synchronized (taskLock) {
                if (currentTask != null && !currentTask.isDone()) {
                    currentTask.cancel(true);
                }
                if (currentStatus != null)
                    logger.info("Get cancel for requestId: {} with part: {}", currentStatus.response.requestId, currentStatus.response.partNumber);
                lastRequest = null;
            }
        });
    }

    public void procWorkerRequest(WorkerRequest request){
        logger.info("Getting new crack request for requestId: {} with part: {}", request.requestId, request.partNumber);
        executorStarter.submit(() -> {
            synchronized (taskLock) {
                if (Objects.equals(lastRequest, request)) return;
                if (currentTask != null && !currentTask.isDone()) {
                    currentTask.cancel(true);
                }
                lastRequest = request;
                currentTask = executorWorker.submit(() -> executeTask(request));
            }
        });
    }

    private void executeTask(WorkerRequest request){
        logger.info("Starting hash cracking for requestId: {} with part: {}", request.requestId, request.partNumber);
        logger.info("Request: hash={}, maxLength={}", request.hash, request.maxLength);
        executeWork(request);
        if (Thread.currentThread().isInterrupted())
            logger.warn("Canceled task for requestId: {} with part: {}", request.requestId, request.partNumber);
        else try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_XML);
            HttpEntity<WorkerResponse> entity = new HttpEntity<>(currentStatus.response, headers);

            responseRestTemplate.exchange(managerUrl + "/internal/api/manager/hash/crack/request", HttpMethod.POST, entity, Void.class);
            logger.info("Finished hash cracking for requestId: {} with: {} results", request.requestId, currentStatus.response.answers.words.size());
        } catch (Exception e) {
            logger.error("Error while sending results for requestId: {}", request.requestId, e);
        }
        synchronized (taskLock) {currentStatus = null;}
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
        currentStatus = temp;
        for (String candidate : candidates) {
            if (Thread.currentThread().isInterrupted()) return;
            if (MD5HashCracker.hash(candidate).equals(request.hash)) currentStatus.response.answers.words.add(candidate);
            currentStatus.worked++;
            currentStatus.lefts--;
        }
    }

}
