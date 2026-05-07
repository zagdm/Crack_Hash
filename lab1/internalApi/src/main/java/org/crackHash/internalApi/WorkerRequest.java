package org.crackHash.internalApi;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlElementWrapper;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlRootElement;
import lombok.Data;

import java.util.List;
import java.util.Objects;

@Data
@JacksonXmlRootElement(localName = "CrackHashWorkerRequest")
public class WorkerRequest {

    @JacksonXmlProperty(localName = "RequestId")
    public String requestId;

    @JacksonXmlProperty(localName = "PartNumber")
    public int partNumber;

    @JacksonXmlProperty(localName = "PartCount")
    public int partCount;

    @JacksonXmlProperty(localName = "Hash")
    public String hash;

    @JacksonXmlProperty(localName = "MaxLength")
    public int maxLength;

    @JacksonXmlElementWrapper(localName = "Alphabet")
    @JacksonXmlProperty(localName = "symbols")
    public List<String> alphabet;

    @Override
    public final boolean equals(Object o) {
        if (!(o instanceof WorkerRequest request)) return false;
        return partNumber == request.partNumber && partCount == request.partCount && maxLength == request.maxLength && Objects.equals(requestId, request.requestId) && Objects.equals(hash, request.hash) && Objects.equals(alphabet, request.alphabet);
    }

}