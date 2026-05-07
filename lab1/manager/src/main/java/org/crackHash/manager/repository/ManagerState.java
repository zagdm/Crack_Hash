package org.crackHash.manager.repository;

import org.crackHash.manager.front_dto.CrackResponse;
import org.crackHash.manager.front_dto.HashRequest;
import org.crackHash.manager.service.WorkedTaskStatus;

import java.util.List;
import java.util.Map;

public class ManagerState {

    public List<HashRequestEntry> requestIdMap;

    public List<HashRequest> requestsQueue;

    public List<CrackResultEntry> crackedHash;

    public WorkedTaskStatus currentWork;

    public static class CrackResultEntry {
        public String requestId;
        public CrackResponse response;
    }
    public static class HashRequestEntry {
        public HashRequest request;
        public String requestId;
    }

}