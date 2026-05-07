package org.crackHash.manager.service;

import java.util.List;

public class CrackTaskResult {

    public CrackTaskResult(String requestId, List<String> results, int part, String workerUrl, boolean failed){
        this.requestId = requestId;
        this.results = results;
        this.failed = failed;
        this.part = part;
        this.worker = workerUrl;
    }
    public CrackTaskResult(){}

    public String requestId;
    public List<String> results;
    public boolean failed;
    public int part;
    public String worker;
}

