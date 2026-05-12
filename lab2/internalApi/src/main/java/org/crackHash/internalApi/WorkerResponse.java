package org.crackHash.internalApi;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlElementWrapper;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlRootElement;
import lombok.Data;

import java.util.List;

@Data
@JacksonXmlRootElement(localName = "CrackHashWorkerResponse")
public class WorkerResponse {

    @JacksonXmlProperty(localName = "RequestId")
    public String requestId;

    @JacksonXmlProperty(localName = "PartNumber")
    public int partNumber;

    @JacksonXmlProperty(localName = "Answers")
    public Answers answers;

    @Data
    public static class Answers {
        @JacksonXmlElementWrapper(useWrapping = false)
        @JacksonXmlProperty(localName = "words")
        public List<String> words;
    }
}