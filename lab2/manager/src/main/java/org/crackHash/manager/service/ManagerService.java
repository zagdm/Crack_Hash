package org.crackHash.manager.service;


import jakarta.annotation.PostConstruct;
import org.crackHash.internalApi.WorkerRequest;
import org.crackHash.internalApi.WorkerResponse;
import org.crackHash.internalApi.WorkerStatus;
import org.crackHash.manager.front_dto.CrackResponse;
import org.crackHash.manager.front_dto.CrackStatus;
import org.crackHash.manager.front_dto.HashRequest;
import org.crackHash.manager.model.CrackTask;
import org.crackHash.manager.model.CrackTaskStatus;
import org.crackHash.manager.model.WorkedRequest;
import org.crackHash.manager.repository.CrackTaskRepository;
import org.crackHash.manager.repository.HashRequestRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.http.*;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.IntStream;

@Service
@EnableScheduling
public class ManagerService {
    private static final Logger logger = LoggerFactory.getLogger(ManagerService.class);
    //configs
    private final List<String> alphabet;
    private final long taskTimeout;
    private final String directExchange;
    private final String managerToWorkerQueue;

    private final RestTemplate statusRestTemplate;
    private final RestTemplate healthRestTemplate;
    private final RabbitTemplate rabbitTemplate;
    private final HashRequestRepository requestRepository;
    private final CrackTaskRepository taskRepository;


    //managerData
    private final Map<String, Boolean> workersHealth = new ConcurrentHashMap<>();
    private final ExecutorService executorService = Executors.newSingleThreadExecutor();
    private final Object starterLock = new Object();
    private final AtomicBoolean isActive = new AtomicBoolean(false);

    public ManagerService(RestTemplate statusRestTemplate, RestTemplate healthRestTemplate, List<String> workersUrls,
                          List<String> alphabet, HashRequestRepository requestRepository,
                          CrackTaskRepository taskRepository, RabbitTemplate rabbitTemplate,
                          String managerToWorkerQueue, String directExchange, long requestTimeout) {
        this.directExchange = directExchange;
        this.taskTimeout = requestTimeout*1000;
        this.managerToWorkerQueue = managerToWorkerQueue;
        this.statusRestTemplate = statusRestTemplate;
        this.healthRestTemplate = healthRestTemplate;
        this.rabbitTemplate = rabbitTemplate;
        this.requestRepository = requestRepository;
        this.taskRepository = taskRepository;
        for (String url : workersUrls) workersHealth.put(url, false);
        this.alphabet = alphabet;

    }

    @PostConstruct
    public void postRecoveryState() {
        Optional<WorkedRequest> requestOpt = requestRepository.findByStatus(CrackStatus.QUEUED);
        List<CrackTask> sendsTasks = taskRepository.findByStatus(CrackTaskStatus.IN_PROGRESS);
        if (requestOpt.isPresent()) {
            WorkedRequest request = requestOpt.get();
            List<Integer> lostParts = new ArrayList<>(IntStream.range(0, request.totalParts).boxed().toList());
            lostParts.removeAll(sendsTasks.stream().map(x -> x.partNumber).toList());
            for(Integer part: lostParts) {
                CrackTask taskEntity = createCrackTask(request, part);
                try {
                    sendTask(createWorkerTasks(request, part));
                    taskEntity.status = CrackTaskStatus.IN_PROGRESS;
                    taskEntity.updatedAt = new Date();
                    logger.info("Task recovery sent successfully for requestId {} with part {}", request.requestId, part);
                } catch (Exception e) {
                    logger.error("Failed to recovery send task for requestId {} with part {}", request.requestId, part, e);
                }
                taskRepository.save(taskEntity);
            }
            request.status = CrackStatus.IN_PROGRESS;
            requestRepository.save(request);
            logger.info("Recovered {} tasks", lostParts.size());
        }
        if (requestOpt.isPresent() || !sendsTasks.isEmpty()) isActive.set(true);
        executorService.submit(this::starterTasks);
    }

    @Scheduled(fixedDelayString = "${crackhash.health-check.interval-seconds}000")
    public void checkWorkersHealth() {
        boolean flag = !workersHealth.containsValue(true);
        for (String workerUrl : workersHealth.keySet()) {
            try {
                healthRestTemplate.getForEntity(workerUrl + "/internal/api/worker/health", String.class);
                if (Boolean.FALSE.equals(workersHealth.put(workerUrl, true))) {
                    logger.info("Worker {} is alive", workerUrl);
                }
            } catch (Exception e) {
                if (workersHealth.get(workerUrl)) {
                    workersHealth.put(workerUrl, false);
                    logger.info("Worker {} is dead", workerUrl);
                }
            }
        }
        synchronized (workersHealth) {
            if (flag && workersHealth.containsValue(true)) workersHealth.notify();
        }
    }

    @Scheduled(fixedDelayString = "${crackhash.task.retry.interval-ms}")
    public void retryPendingTasks() {
        List<CrackTask> pendingTasks = taskRepository.findByStatus(CrackTaskStatus.PENDING);
        if (pendingTasks.isEmpty()) return;
        Optional<WorkedRequest> requestOpt = Optional.empty();
        for (CrackTask task : pendingTasks) {
            requestOpt = requestRepository.findById(task.requestId);
            break;
        }
        if (requestOpt.isEmpty()) return;
        WorkedRequest request = requestOpt.get();
        for (CrackTask task : pendingTasks) {
            try {
                sendTask(createWorkerTasks(request, task.partNumber));
                task.status = CrackTaskStatus.IN_PROGRESS;
                task.updatedAt = new Date();
                taskRepository.save(task);
                logger.info("Retried task for requestId {} with part {}", task.requestId, task.partNumber);
            } catch (Exception e) {
                logger.error("Retry failed for requestId {} with part {}", task.requestId, task.partNumber);
            }
        }
    }

    @Scheduled(fixedDelayString = "${crackhash.task.timeout-check.interval-ms}")
    public void retryTimeoutTasks() {
        Date threshold = Date.from(Instant.now().minus(taskTimeout, ChronoUnit.SECONDS));
        List<CrackTask> timeoutTasks = taskRepository.findByUpdatedAtLessThan(threshold);
        if (timeoutTasks.isEmpty()) return;
        for (CrackTask task : timeoutTasks.stream().filter(x -> x.status == CrackTaskStatus.IN_PROGRESS).toList()) {
            logger.warn("Timeout failed for requestId {} with part {}", task.requestId, task.partNumber);
            task.status = CrackTaskStatus.PENDING;
            task.updatedAt = new Date();
            taskRepository.save(task);
        }
    }

    public String procRequest(HashRequest request) {
        logger.info("Getting new request: {}", request);
        Optional<WorkedRequest> existingRequestOpt = requestRepository.findByHashAndMaxLength(request.hash, request.maxLength);
        if (existingRequestOpt.isPresent()) {
            WorkedRequest existing = existingRequestOpt.get();
            logger.info("Found existing request in database with requestId: {}", existing.requestId);
            return existing.requestId;
        }
        String requestId = UUID.randomUUID().toString();
        logger.info("Creating new requestId: {} with request: {}", requestId, request);
        WorkedRequest repRequest = new WorkedRequest(requestId, request.hash, request.maxLength, CrackStatus.CREATED, workersHealth.size());
        requestRepository.save(repRequest);
        synchronized (starterLock) {starterLock.notifyAll();}
        return requestId;
    }

    private void starterTasks() {
        while (true) {
            WorkedRequest request = null;
            synchronized (starterLock) {
                while (isActive.get()) try {starterLock.wait();} catch (InterruptedException ignored) {}
                logger.info("Starter wait active");
                while (true) {
                    Optional<WorkedRequest> newRequestOpt = requestRepository.findByStatus(CrackStatus.CREATED);
                    if (newRequestOpt.isEmpty()) try { starterLock.wait();} catch (InterruptedException ignored) {}
                    else {
                        request = newRequestOpt.get();
                        logger.info("Starter get new request");
                        break;
                    }
                }
                isActive.set(true);
            }
            List<String> activeWorkers;
            synchronized (workersHealth) {
                do {
                    activeWorkers = workersHealth.entrySet().stream().filter(Map.Entry::getValue).map(Map.Entry::getKey).toList();
                    if (!activeWorkers.isEmpty()) break;
                    logger.warn("No alive workers available");
                    try {workersHealth.wait();} catch (InterruptedException ignored) {}
                } while (true);
            }
            request.totalParts = activeWorkers.size();
            request.status = CrackStatus.QUEUED;
            synchronized (starterLock) {
                requestRepository.save(request);
                for (int i = 0; i < request.totalParts; i++) {
                    CrackTask taskEntity = createCrackTask(request, i);
                    try {
                        sendTask(createWorkerTasks(request, i));
                        taskEntity.status = CrackTaskStatus.IN_PROGRESS;
                        taskEntity.updatedAt = new Date();
                        logger.info("Task sent successfully for requestId {} with part {}", request.requestId, i);
                    } catch (Exception e) {
                        logger.error("Failed to send task for requestId {} with part {}", request.requestId, i, e);
                    }
                    taskRepository.save(taskEntity);
                }
                request.status = CrackStatus.IN_PROGRESS;
                requestRepository.save(request);
            }
        }
    }

    private WorkerRequest createWorkerTasks(WorkedRequest task, int part) {
        WorkerRequest request = new WorkerRequest();
        request.requestId = task.requestId;
        request.maxLength = task.maxLength;
        request.hash = task.hash;
        request.partCount = task.totalParts;
        request.partNumber = part;
        request.alphabet = alphabet;
        return request;
    }

    private CrackTask createCrackTask(WorkedRequest task, int part) {
        return new CrackTask(task.requestId, part, CrackTaskStatus.PENDING, new Date(), new Date());
    }

    private void sendTask(WorkerRequest task) {
        try {
            rabbitTemplate.convertAndSend(directExchange, managerToWorkerQueue, task,
                    message -> { message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                        return message;
                    }
            );
            logger.info("Successfully sent task to worker for requestId {} with part {}", task.requestId, task.partNumber);
        } catch (Exception e) {
            logger.warn("Failed sending task to worker for requestId: {} with part: {}", task.requestId, task.partNumber);
        }
    }

    public void procWorkerResponse(WorkerResponse response){
        logger.info("Getting new worker response for requestId: {} with part: {}", response.requestId, response.partNumber);
        Optional<WorkedRequest> requestOpt = requestRepository.findById(response.requestId);
        if (requestOpt.isEmpty()) {
            logger.warn("Received worker response for unknown requestId: {}", response.requestId);
            return;
        }
        Optional<CrackTask> crackTaskOpt = taskRepository.findByRequestIdAndPartNumber(response.requestId, response.partNumber);
        if (crackTaskOpt.isEmpty()) {
            logger.warn("Received worker response for unknown or completed taksk requestId {} with part {}", response.requestId, response.partNumber);
            return;
        }
        WorkedRequest request = requestOpt.get();
        request.addWorkerResponse(response);
        synchronized (starterLock) { requestRepository.save(request); }
        taskRepository.deleteByRequestIdAndPartNumber(response.requestId, response.partNumber);
        logger.info("Task for requestId {} with part {} completed and removed", response.requestId, response.partNumber);
        if (request.isCompleted()) {
            synchronized (starterLock) {
                isActive.set(false);
                starterLock.notifyAll();
            }
            logger.info("Completing request for requestId: {} with part: {}, results: {}", request.requestId, request.totalParts, request.results.size());
        }
    }

    public CrackResponse getCrackStatus(String requestId){
        Optional<WorkedRequest> requestOpt = requestRepository.findById(requestId);
        if (requestOpt.isEmpty()) {
            logger.warn("Request with requestId {} not found in DB", requestId);
            return null;
        }
        WorkedRequest request = requestOpt.get();
        CrackStatus status = request.status;
        List<String> wordsFound = request.results;
        CrackResponse res = new CrackResponse();
        res.data = wordsFound;
        res.status = status;
        res.leftsTime = 0;
        if (request.isCompleted() || request.status == CrackStatus.CREATED) {
            res.percent = (request.status == CrackStatus.CREATED) ? 0.0 : 100.0;
            return res;
        }
        logger.info("Status for current requestId: {} generation", requestId);
        long tempWorkedCandidates = 0;
        long livedWorkers = 0;
        long fullTaskLefts = 0;
        List<Integer> parts = new ArrayList<>(request.partReady);
        long total = 0;
        for (int len = 1; len <= request.maxLength; len++) {total += (long)Math.pow(alphabet.size(), len);}
        tempWorkedCandidates += (total / request.totalParts) * request.partReady.size();
        for (String workerUrl : workersHealth.entrySet().stream().filter(Map.Entry::getValue).map(Map.Entry::getKey).toList()) {
            WorkerStatus tempStatus = getWorkerStatus(workerUrl);
            if ((tempStatus == null) || !tempStatus.response.requestId.equals(requestId) || parts.contains(tempStatus.response.partNumber)) continue;
            livedWorkers++;
            if (tempStatus.response.answers.words != null) res.data.addAll(tempStatus.response.answers.words);
            if (res.leftsTime < tempStatus.lefts) {
                fullTaskLefts = (long)((tempStatus.lefts/ (double)tempStatus.worked) * (total / (double)request.totalParts));
                res.leftsTime = tempStatus.lefts;
            }
            parts.add(tempStatus.response.partNumber);
            tempWorkedCandidates += tempStatus.worked;
        }
        res.leftsTime += fullTaskLefts * (long)Math.ceil((double)(request.totalParts - parts.size()) / livedWorkers);
        res.percent = 100f * (double)tempWorkedCandidates / total;
        return res;
    }

    private WorkerStatus getWorkerStatus(String workerUrl) {
        try {
            ResponseEntity<WorkerStatus> status = statusRestTemplate.getForEntity(workerUrl + "/internal/api/worker/hash/crack/status", WorkerStatus.class);
            if (status.getStatusCode() == HttpStatus.NOT_FOUND) return null;
            return status.getBody();
        } catch (Exception e) {
            logger.warn("Worker {} get status failed {}", workerUrl, e.getMessage());
            return null;
        }
    }

}
