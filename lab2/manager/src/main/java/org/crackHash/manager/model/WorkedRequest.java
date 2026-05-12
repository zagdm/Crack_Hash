package org.crackHash.manager.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.crackHash.internalApi.WorkerResponse;
import org.crackHash.manager.front_dto.CrackStatus;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Document(collection = "worked_requests")
public class WorkedRequest {
    @Id
    public String requestId;
    public String hash;
    public int maxLength;
    public CrackStatus status;
    public List<String> results = new ArrayList<>();
    public List<Integer> partReady = new ArrayList<>();
    public int totalParts;
    public Date lastResponseTime = new Date();

    public WorkedRequest(String requestId, String hash, int maxLength, CrackStatus status, int totalParts) {
        this.requestId = requestId;
        this.hash = hash;
        this.maxLength = maxLength;
        this.status = status;
        this.totalParts = totalParts;
    }

    public void addWorkerResponse(WorkerResponse result) {
        if (!Objects.equals(result.requestId, requestId) || result.partNumber >= totalParts || partReady.contains(result.partNumber)) return;
        status = CrackStatus.HALF_READY;
        if (result.answers != null && result.answers.words != null) {
            results.addAll(result.answers.words);
        }
        partReady.add(result.partNumber);
        if(partReady.size() == totalParts) status = CrackStatus.READY;
        lastResponseTime = new Date();
    }

    public boolean isCompleted(){
        return partReady.size() == totalParts;
    }
}