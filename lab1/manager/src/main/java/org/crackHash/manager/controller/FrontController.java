package org.crackHash.manager.controller;

import lombok.RequiredArgsConstructor;
import org.crackHash.manager.front_dto.StringInc;
import org.crackHash.manager.service.ManagerService;
import org.crackHash.manager.front_dto.CrackResponse;
import org.crackHash.manager.front_dto.HashRequest;
import org.crackHash.manager.util.MD5HashCracker;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;


@Controller
public class FrontController {
    private final ManagerService managerService;
    public FrontController(ManagerService managerService){
        this.managerService = managerService;
    }

    @GetMapping("/index")
    public String indexPage(Model model) {
        if (!model.containsAttribute("request")) model.addAttribute("request", new HashRequest());
        if (!model.containsAttribute("requestId")) model.addAttribute("requestId", new StringInc());
        if (!model.containsAttribute("origin")) model.addAttribute("origin", new StringInc());
        return "index";
    }

    @PostMapping("/api/hash/crack")
    public String crackHash(@ModelAttribute("request") HashRequest request, Model model) {
        String requestId = managerService.procRequest(request);
        model.addAttribute("requestIdRes", requestId);
        if (requestId == null) model.addAttribute("flag_fail_request", true);
        else {
            StringInc str = new StringInc();
            str.val = requestId;
            model.addAttribute("requestId", str);
            model.addAttribute("flag_fail_request", false);
        }
        return indexPage(model);
    }

    @GetMapping("/api/hash/status")
    public String getStatus(@ModelAttribute("requestId") StringInc requestId, Model model) {
        CrackResponse response = managerService.getCrackStatus(requestId.val);
        model.addAttribute("response", response);
        if (response == null) model.addAttribute("flag_fail_status", true);
        else {
            model.addAttribute("flag_fail_status", false);
            Duration duration = Duration.ofMillis(response.leftsTime);
            long minutes = duration.toMinutes();
            long seconds = duration.getSeconds() % 60;
            model.addAttribute("response_time", String.format("%d:%02d", minutes, seconds));
        }
        return indexPage(model);
    }

    @GetMapping("/api/hash/getHash")
    public String getHash(@ModelAttribute("origin") StringInc origin, Model model) {
        String hash = MD5HashCracker.hash(origin.val);
        HashRequest request = new HashRequest();
        request.setHash(hash);
        model.addAttribute("hash", hash);
        model.addAttribute("request", request);
        return indexPage(model);
    }

}