package org.crackHash.manager.repository;

import org.crackHash.manager.model.CrackTask;
import org.crackHash.manager.model.CrackTaskStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Date;
import java.util.List;
import java.util.Optional;

public interface CrackTaskRepository extends MongoRepository<CrackTask, String> {

    List<CrackTask> findByStatus(CrackTaskStatus status);

    Optional<CrackTask> findByRequestIdAndPartNumber(String requestId, int partNumber);

    void deleteByRequestIdAndPartNumber(String requestId, int partNumber);

    List<CrackTask> findByRequestId(String requestId);
    List<CrackTask> findByUpdatedAtLessThan(Date date);
}