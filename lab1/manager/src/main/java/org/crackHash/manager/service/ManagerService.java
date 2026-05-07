package org.crackHash.manager.service;


import org.crackHash.internalApi.WorkerRequest;
import org.crackHash.internalApi.WorkerResponse;
import org.crackHash.internalApi.WorkerStatus;
import org.crackHash.manager.front_dto.CrackResponse;
import org.crackHash.manager.front_dto.CrackStatus;
import org.crackHash.manager.front_dto.HashRequest;
import org.crackHash.manager.repository.ManagerStateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
@EnableScheduling
public class ManagerService {
    private static final Logger logger = LoggerFactory.getLogger(ManagerService.class);
    private final ManagerStateRepository stateRepository = new ManagerStateRepository();
    //configs
    private final int resultQueueCapacity;
    private final int requestQueueCapacity;
    private final long taskTimeout;
    private final List<String> alphabet;
    private final RestTemplate taskRestTemplate;
    private final RestTemplate healthRestTemplate;

    //managerData
    private final Map<String, Boolean> workersHealth = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<HashRequest, String> requestIdMap = new ConcurrentHashMap<>();
    private final ConcurrentLinkedQueue<HashRequest> requestsQueue = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<CrackTaskResult> taskResults = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<Map.Entry<String, CrackResponse>> crackedHash = new ConcurrentLinkedQueue<>();
    private final ExecutorService executorService = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors());
    private final WorkedTaskStatus currentWork = new WorkedTaskStatus();

    public ManagerService(RestTemplate taskRestTemplate, RestTemplate healthRestTemplate, List<String> workersUrls,
                          long requestTimeout, List<String> alphabet, int resultQueueCapacity, int requestQueueCapacity) {
        this.taskRestTemplate = taskRestTemplate;
        this.healthRestTemplate = healthRestTemplate;
        this.taskTimeout = requestTimeout;
        this.resultQueueCapacity = resultQueueCapacity;
        this.requestQueueCapacity = requestQueueCapacity;
        for (String url : workersUrls) workersHealth.put(url, false);
        this.alphabet = alphabet;
        this.currentWork.isActive = false;
        executorService.submit(this::starterTasks);
        executorService.submit(this::processTaskResults);
        stateRepository.restoreState(requestIdMap, requestsQueue, crackedHash, currentWork);
    }

    @Scheduled(fixedDelayString = "${crackhash.health-check.interval-seconds}000")
    public void checkWorkersHealth() {
        for (String workerUrl : workersHealth.keySet()) {
            try {
                healthRestTemplate.getForEntity(workerUrl + "/internal/api/worker/health", String.class);
                if (Boolean.FALSE.equals(workersHealth.put(workerUrl, true))) {
                    logger.info("Worker {} is alive", workerUrl);
                }
            } catch (Exception e) {
                if (workersHealth.get(workerUrl)) {
                    workersHealth.put(workerUrl, false);
                    synchronized (currentWork) { if (currentWork.isActive) {
                        addTaskResults(new CrackTaskResult(currentWork.requestId, null, -1, workerUrl, true));
                    }}
                    logger.info("Worker {} is dead", workerUrl);
                }
            }
        }
        synchronized (workersHealth) {
            if (workersHealth.containsValue(true)) workersHealth.notify();
        }
    }

    @Scheduled(fixedDelayString = "${crackhash.task.timeout-check.interval-ms}")
    public void checkTimeouts() {
        synchronized (currentWork) {
            if (!currentWork.isActive) return;
            if (System.currentTimeMillis() - currentWork.startTime < taskTimeout) return;
            logger.warn("Task for requestId: {} timed out", currentWork.requestId);
            for (int i = 0; i < currentWork.taskList.size(); i++) {
                CrackTask task = currentWork.taskList.get(i);
                if (task.isReady) continue;
                int finalI = i;
                executorService.submit(() -> {
                    try {
                        taskRestTemplate.getForEntity(task.workerUrl + "/internal/api/worker/hash/crack/cancel", String.class);
                        logger.info("Task cancel for requestId: {} with part: {} sent to worker {}", currentWork.requestId, finalI, task.workerUrl);
                    } catch (Exception e) {
                        logger.error("Error sending cancel task to worker {} for requestId {}: {}", task.workerUrl, finalI, e.getMessage(), e);
                    }
                });
            }
            completeTasks();
            currentWork.notify();
        }
    }

    public String procRequest(HashRequest request) {
        logger.info("Getting new request: {}", request);
        String requestId = requestIdMap.get(request);
        if (requestId != null) return requestId;
        if (requestsQueue.size() > requestQueueCapacity) {
            logger.warn("Request queue is full");
            return null;
        }
        requestsQueue.add(request);
        stateRepository.saveRequestsQueue(requestsQueue);
        requestId = UUID.randomUUID().toString();
        requestIdMap.put(request, requestId);
        stateRepository.saveRequestIdMap(requestIdMap);
        logger.info("Creating new requestId: {} with request: {}", requestId, request);
        synchronized (requestsQueue) {requestsQueue.notify();}
        return requestId;
    }

    private void addTaskResults(CrackTaskResult result) {
        synchronized (taskResults) {
            taskResults.add(result);
            taskResults.notify();
        }
    }

    private void processTaskResults(){
        while (true){
            synchronized (taskResults){
                while (taskResults.isEmpty()) try {taskResults.wait();} catch (InterruptedException ignored) {}
                CrackTaskResult result = taskResults.poll();
                synchronized (currentWork){
                    if (!currentWork.isActive || !result.requestId.equals(currentWork.requestId)) continue;
                    if (result.part == -1) {
                        for (int i = 0; i < currentWork.taskList.size(); i++) {
                            if (currentWork.taskList.get(i).workerUrl.equals(result.worker)) result.part = i;
                        }
                    }

                    if (result.part == -1) continue;
                    if (!currentWork.taskList.get(result.part).isFailed) continue;
                    if (!currentWork.taskList.get(result.part).isReady) currentWork.partReady++;

                    CrackTask task = new CrackTask();
                    task.workerUrl = currentWork.taskList.get(result.part).workerUrl;
                    task.isReady = true;
                    task.isFailed = result.failed;
                    task.result = result.results;
                    currentWork.taskList.set(result.part, task);
                    if (currentWork.partReady != currentWork.taskList.size()) {
                        stateRepository.saveCurrentWork(currentWork);
                        continue;
                    }
                    completeTasks();
                    currentWork.notify();
                }
            }
        }
    }

    private void completeTasks(){
        currentWork.isActive = false;
        CrackResponse response = WorkedTaskStatus.collectResponse(currentWork.taskList);
        if (crackedHash.size() == resultQueueCapacity) {
            Map.Entry<String, CrackResponse> toRemove = crackedHash.poll();
            if (toRemove != null) requestIdMap.values().removeIf(x -> x.equals(toRemove.getKey()));
            stateRepository.saveRequestIdMap(requestIdMap);
        }
        long failed = currentWork.taskList.stream().filter(x -> x.isFailed).count();
        long size = currentWork.taskList.size();
        crackedHash.add(new AbstractMap.SimpleEntry<>(currentWork.requestId, response));
        stateRepository.saveCrackedHash(crackedHash);
        stateRepository.saveCurrentWork(currentWork);
        logger.info("Completing request for requestId: {} with part: {}, failed: {}", currentWork.requestId, size, failed);
    }

    private void starterTasks() {
        while (true) {
            synchronized (requestsQueue) {
                while (requestsQueue.isEmpty()) try {requestsQueue.wait();} catch (InterruptedException ignored) {}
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
            synchronized (currentWork) {
                while (currentWork.isActive) try {currentWork.wait();} catch (InterruptedException ignored) {}
                HashRequest taskRequest = requestsQueue.poll();
                assert taskRequest != null;
                currentWork.requestId = requestIdMap.get(taskRequest);
                logger.info("Starting task for requestId: {} with workers: {}", currentWork.requestId, activeWorkers.size());
                currentWork.partReady = 0;
                currentWork.startTime = System.currentTimeMillis();
                currentWork.taskList = new ArrayList<>();
                for (int i = 0; i < activeWorkers.size(); i++) {
                    CrackTask task = new CrackTask();
                    task.workerUrl = activeWorkers.get(i);
                    task.isReady = false;
                    task.isFailed = true;
                    task.result = null;
                    currentWork.taskList.add(i, task);

                    WorkerRequest request = new WorkerRequest();
                    request.requestId = currentWork.requestId;
                    request.maxLength = taskRequest.maxLength;
                    request.hash = taskRequest.hash;
                    request.partCount = activeWorkers.size();
                    request.partNumber = i;
                    request.alphabet = alphabet;
                    executorService.submit(() -> sendWorkerRequest(request, task.workerUrl));
                }
                currentWork.isActive = true;
                stateRepository.saveCurrentWork(currentWork);
                stateRepository.saveRequestsQueue(requestsQueue);
            }
        }
    }

    private void sendWorkerRequest(WorkerRequest request, String workerUrl) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_XML);
            headers.setAccept(Collections.singletonList(MediaType.APPLICATION_XML));
            taskRestTemplate.postForEntity(workerUrl + "/internal/api/worker/hash/crack/task", new HttpEntity<>(request, headers), Void.class);
            logger.info("Task for requestId: {} with part: {} sent to worker {}", request.requestId, request.partNumber, workerUrl);
        } catch (Exception e) {
            logger.error("Error sending task to worker {} for requestId {}: {}", workerUrl, request.requestId, e.getMessage(), e);
            addTaskResults(new CrackTaskResult(request.requestId, null, request.partNumber, workerUrl, true));
        }
    }

    public void procWorkerResponse(WorkerResponse response){
        logger.info("Getting new worker response for requestId: {} with part: {}", response.requestId, response.partNumber);
        addTaskResults(new CrackTaskResult(response.requestId, response.answers.words, response.partNumber, null, false));
    }

    public CrackResponse getCrackStatus(String requestId){
        HashRequest request = requestIdMap.entrySet().stream().filter(x -> x.getValue().equals(requestId)).map(Map.Entry::getKey).findFirst().orElse(null);
        if (request == null) {
            logger.warn("Request for requestId: {} not found", requestId); return null;
        }
        if (requestsQueue.contains(request)) return new CrackResponse(CrackStatus.IN_PROGRESS, null, 0, 0);
        List<CrackTask> currentTasks = new ArrayList<>();
        synchronized (currentWork){
            if(currentWork.isActive && currentWork.requestId.equals(requestId)) {
                currentTasks = new ArrayList<>(Collections.nCopies(currentWork.taskList.size(), null));
                Collections.copy(currentTasks, currentWork.taskList);
        }}
        if (currentTasks.isEmpty()) return crackedHash.stream().filter(e -> Objects.equals(requestId, e.getKey())).map(Map.Entry::getValue).findFirst().orElse(null);
        logger.info("Status for current requestId: {} generation", requestId);
        CrackResponse tempResponse = WorkedTaskStatus.collectResponse(currentTasks);
        tempResponse.status = CrackStatus.IN_PROGRESS;
        tempResponse.data = new ArrayList<>();
        tempResponse.leftsTime = 0;
        long tempWorkedCandidates = 0;
        long correctWorked = 0;
        for (int i = 0; i < currentTasks.size(); i++) {
            if (!currentTasks.get(i).isReady) {
                WorkerStatus tempStatus = getWorkerStatus(currentTasks.get(i).workerUrl);
                if ((tempStatus == null) || !tempStatus.response.requestId.equals(requestId) || (tempStatus.response.partNumber != i)) continue;
                if (tempStatus.response.answers.words != null)
                    tempResponse.data.addAll(tempStatus.response.answers.words);
                if (tempResponse.leftsTime < tempStatus.lefts) tempResponse.leftsTime = tempStatus.lefts;
                tempWorkedCandidates += tempStatus.worked;
            } else if (!currentTasks.get(i).isFailed) correctWorked++;
        }
        long total = 0;
        for (int len = 1; len <= request.maxLength; len++) {total += (long)Math.pow(alphabet.size(), len);}
        tempWorkedCandidates += (total / currentTasks.size()) * correctWorked;
        tempResponse.percent = 100f * (double)tempWorkedCandidates / total;
        return tempResponse;
    }

    private WorkerStatus getWorkerStatus(String workerUrl) {
        try {
            ResponseEntity<WorkerStatus> status = taskRestTemplate.getForEntity(workerUrl + "/internal/api/worker/hash/crack/status", WorkerStatus.class);
            if (status.getStatusCode() == HttpStatus.NOT_FOUND) return null;
            return status.getBody();
        } catch (Exception e) {
            logger.warn("Worker {} get status failed {}", workerUrl, e.getMessage());
            return null;
        }
    }

}
