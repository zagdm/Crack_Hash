package org.crackHash.manager.front_dto;

import java.util.List;

public class CrackResponse {
    public CrackStatus status;
    public List<String> data;
    public double percent;
    public long leftsTime;
    public CrackResponse() {}
    public CrackResponse(CrackStatus status, List<String> data, double percent, long leftsTime){
        this.leftsTime = leftsTime;
        this.data = data;
        this.percent = percent;
        this.status = status;
    }

}
