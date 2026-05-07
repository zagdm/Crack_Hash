package org.crackHash.internalApi;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlRootElement;
import lombok.Data;

@Data
@JacksonXmlRootElement(localName = "CrackHashWorkerStatus")
public class WorkerStatus {

    @JacksonXmlProperty(localName = "ResponseId")
    public WorkerResponse response;

    @JacksonXmlProperty(localName = "Lefts")
    public long lefts;

    @JacksonXmlProperty(localName = "WorkedCandidates")
    public long worked;
}