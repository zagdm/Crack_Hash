package org.crackHash.manager.repository;

import org.crackHash.manager.front_dto.CrackStatus;
import org.crackHash.manager.model.CrackTask;
import org.crackHash.manager.model.WorkedRequest;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface HashRequestRepository extends MongoRepository<WorkedRequest, String>{
    Optional<WorkedRequest> findByHashAndMaxLength(String hash, int maxLength);
    Optional<WorkedRequest> findByStatus(CrackStatus status);
}
