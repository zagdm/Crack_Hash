package org.crackHash.manager.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.Date;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Document(collection = "crack_tasks")
public class CrackTask {
    @Id
    public String id;
    public String requestId;
    public int partNumber;
    public CrackTaskStatus status;
    public Date createdAt;
    public Date updatedAt;

    public CrackTask(String requestId, int partNumber, CrackTaskStatus status, Date createdAt, Date updatedAt){
        this.requestId = requestId;
        this.status = status;
        this.partNumber = partNumber;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }
}

