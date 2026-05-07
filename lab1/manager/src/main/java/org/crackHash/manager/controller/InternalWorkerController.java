package org.crackHash.manager.controller;

import lombok.RequiredArgsConstructor;
import org.crackHash.internalApi.WorkerResponse;
import org.crackHash.manager.service.ManagerService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RequestMapping("/internal/api/manager/hash/crack")
@RestController
public class InternalWorkerController {
    private final ManagerService managerService;
    public InternalWorkerController(ManagerService managerService){
        this.managerService = managerService;
    }

    @PostMapping(value = "/request", consumes = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity receiveWorkerResult(@RequestBody WorkerResponse response) {
        managerService.procWorkerResponse(response);
        return ResponseEntity.ok().build();
    }

}
