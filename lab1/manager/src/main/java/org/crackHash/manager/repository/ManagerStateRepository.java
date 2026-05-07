package org.crackHash.manager.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.crackHash.manager.front_dto.CrackResponse;
import org.crackHash.manager.front_dto.HashRequest;
import org.crackHash.manager.service.WorkedTaskStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

@Component
public class ManagerStateRepository {

    private static final Logger logger = LoggerFactory.getLogger(ManagerStateRepository.class);
    private final ObjectMapper mapper;
    private final Path stateDir = Paths.get("state");
    private final Path requestIdMapFile = stateDir.resolve("request-id-map.json");
    private final Path requestsQueueFile = stateDir.resolve("requests-queue.json");
    private final Path crackedHashFile = stateDir.resolve("cracked-hash.json");
    private final Path currentWorkFile = stateDir.resolve("current-work.json");

    public ManagerStateRepository() {
        mapper = new ObjectMapper();
        mapper.enable(SerializationFeature.INDENT_OUTPUT);
        try {
            Files.createDirectories(stateDir);
        } catch (Exception e) {
            logger.error("Cannot create state dir", e);
        }
    }

    public synchronized void saveRequestIdMap(ConcurrentHashMap<HashRequest, String> requestIdMap) {
        try {
            List<ManagerState.HashRequestEntry> sv = new ArrayList<>();
            for (Map.Entry<HashRequest, String> entry : requestIdMap.entrySet()) {
                ManagerState.HashRequestEntry toAdd = new ManagerState.HashRequestEntry();
                toAdd.request = entry.getKey();
                toAdd.requestId = entry.getValue();
                sv.add(toAdd);
            }
            mapper.writeValue(requestIdMapFile.toFile(), sv);
        } catch (Exception e) {
            logger.error("Save requestIdMap failed", e);
        }
    }

    public synchronized void saveRequestsQueue(ConcurrentLinkedQueue<HashRequest> requestsQueue) {
        try {
            mapper.writeValue(requestsQueueFile.toFile(), new ArrayList<>(requestsQueue));
        } catch (Exception e) {
            logger.error("Save requestsQueue failed", e);
        }
    }

    public synchronized void saveCrackedHash(ConcurrentLinkedQueue<Map.Entry<String, CrackResponse>> crackedHash) {
        try {
            List<ManagerState.CrackResultEntry> data = new ArrayList<>();
            for (Map.Entry<String, CrackResponse> e : crackedHash) {
                ManagerState.CrackResultEntry entry = new ManagerState.CrackResultEntry();
                entry.requestId = e.getKey();
                entry.response = e.getValue();
                data.add(entry);
            }
            mapper.writeValue(crackedHashFile.toFile(), data);
        } catch (Exception e) {
            logger.error("Save crackedHash failed", e);
        }
    }

    public synchronized void saveCurrentWork(WorkedTaskStatus currentWork) {
        try {
            mapper.writeValue(currentWorkFile.toFile(), currentWork);
        } catch (Exception e) {
            logger.error("Save currentWork failed", e);
        }
    }

    public synchronized void restoreState(
            ConcurrentHashMap<HashRequest, String> requestIdMap,
            ConcurrentLinkedQueue<HashRequest> requestsQueue,
            ConcurrentLinkedQueue<Map.Entry<String, CrackResponse>> crackedHash,
            WorkedTaskStatus currentWork
    ) {
        ManagerState state = loadState();
        if (state == null) { return; }
        for (ManagerState.HashRequestEntry hashRequestEntry : state.requestIdMap) {
            requestIdMap.put(hashRequestEntry.request, hashRequestEntry.requestId);
        }
        requestsQueue.addAll(state.requestsQueue);
        for (ManagerState.CrackResultEntry e : state.crackedHash) {
            crackedHash.add(new AbstractMap.SimpleEntry<>(e.requestId, e.response));
        }
        if (state.currentWork != null) {
            currentWork.isActive = state.currentWork.isActive;
            currentWork.requestId = state.currentWork.requestId;
            currentWork.startTime = state.currentWork.startTime;
            currentWork.partReady = state.currentWork.partReady;
            currentWork.taskList = state.currentWork.taskList;
        }
    }

    private synchronized ManagerState loadState() {
        try {
            if (!Files.exists(stateDir)) {
                logger.info("State Dir not found");
                return null;
            }
            do {
                ManagerState state = new ManagerState();
                state.currentWork = loadCurrentWork();
                if (state.currentWork == null) break;
                state.crackedHash = loadCrackedHash();
                if (state.crackedHash == null) break;
                state.requestIdMap = loadRequestIdMap();
                if (state.requestIdMap == null) break;
                state.requestsQueue = loadRequestsQueue();
                if (state.requestsQueue == null) break;
                logger.info("Manager state restored");
                return state;
            } while (false);
            logger.info("Failed manager restoring state");
            return null;
        } catch (Exception e) {
            logger.error("Error restoring manager state", e);
            return null;
        }
    }

    private synchronized List<ManagerState.HashRequestEntry> loadRequestIdMap() {
        try {
            if (!Files.exists(requestIdMapFile)) return null;
            return mapper.readValue(requestIdMapFile.toFile(),
                    mapper.getTypeFactory().constructCollectionType(List.class, ManagerState.HashRequestEntry.class));
        } catch (Exception e) {
            logger.error("Load requestIdMap failed", e);
            return null;
        }
    }

    private synchronized List<HashRequest> loadRequestsQueue() {
        try {
            if (!Files.exists(requestsQueueFile)) return null;
            return mapper.readValue(requestsQueueFile.toFile(),
                    mapper.getTypeFactory().constructCollectionType(List.class, HashRequest.class)
            );
        } catch (Exception e) {
            logger.error("Load requestsQueue failed", e);
            return null;
        }
    }

    private synchronized List<ManagerState.CrackResultEntry> loadCrackedHash() {
        try {
            if (!Files.exists(crackedHashFile)) return null;
            return mapper.readValue(crackedHashFile.toFile(),
                    mapper.getTypeFactory().constructCollectionType(List.class, ManagerState.CrackResultEntry.class));
        } catch (Exception e) {
            logger.error("Load crackedHash failed", e);
            return null;
        }
    }

    private synchronized WorkedTaskStatus loadCurrentWork() {
        try {
            if (!Files.exists(currentWorkFile)) return null;
            return mapper.readValue(currentWorkFile.toFile(), WorkedTaskStatus.class);
        } catch (Exception e) {
            logger.error("Load currentWork failed", e);
            return null;
        }
    }
}



