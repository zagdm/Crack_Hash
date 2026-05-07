package org.crackHash.worker.controller;

import lombok.RequiredArgsConstructor;
import org.crackHash.internalApi.WorkerRequest;
import org.crackHash.internalApi.WorkerStatus;
import org.crackHash.worker.service.WorkerService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RequestMapping("/internal/api/worker")
@RestController
public class WorkerController {
    private final WorkerService workerService;
    public WorkerController(WorkerService workerService) {
        this.workerService = workerService;
    }

    @PostMapping(value = "/hash/crack/task", consumes = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity receiveWorkerRequest(@RequestBody WorkerRequest request) {
        workerService.procWorkerRequest(request);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/hash/crack/cancel")
    public ResponseEntity cancel() {
        workerService.cancelWork();
        return ResponseEntity.ok().build();
    }

    @GetMapping("/hash/crack/status")
    public ResponseEntity status() {
        WorkerStatus currentStatus = workerService.getStatus();
        if (currentStatus == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(currentStatus);
    }

    @GetMapping("/health")
    public ResponseEntity health() {
        return ResponseEntity.ok().build();
    }
}
