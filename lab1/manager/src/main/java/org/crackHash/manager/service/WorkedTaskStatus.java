package org.crackHash.manager.service;

import org.crackHash.manager.front_dto.CrackResponse;
import org.crackHash.manager.front_dto.CrackStatus;

import java.util.ArrayList;
import java.util.List;

public class WorkedTaskStatus {
    public boolean isActive;
    public String requestId;
    public int partReady;
    public long startTime;
    public List<CrackTask> taskList;

    public static CrackResponse collectResponse(List<CrackTask> taskList){
        int failed = 0;
        List<String> resultsAcc = new ArrayList<>();
        for (CrackTask res : taskList) {
            if (res.isFailed) failed++;
            else if (res.result != null) resultsAcc.addAll(res.result);
        }
        if (failed == taskList.size()) return new CrackResponse(CrackStatus.ERROR, null, 0, 0);
        if (failed == 0) return new CrackResponse(CrackStatus.READY, resultsAcc, 100, 0);
        double percent =  (taskList.size() - failed) * 100f / taskList.size();
        return new CrackResponse(CrackStatus.HALF_READY, resultsAcc, percent, 0);
    }

    public synchronized WorkedTaskStatus copy() {
        WorkedTaskStatus copy = new WorkedTaskStatus();
        copy.isActive = isActive;
        copy.requestId = requestId;
        copy.startTime = startTime;
        copy.partReady = partReady;
        copy.taskList = new ArrayList<>();
        if (taskList != null) {
            for (CrackTask task : taskList) {
                CrackTask taskCopy = new CrackTask();
                taskCopy.workerUrl = task.workerUrl;
                taskCopy.isReady = task.isReady;
                taskCopy.isFailed = task.isFailed;
                taskCopy.result = (task.result == null) ? null : new ArrayList<>(task.result);
                copy.taskList.add(taskCopy);
            }
        }
        return copy;
    }
}


