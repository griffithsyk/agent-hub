package com.platform.agenthub.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
public class SpaForwardController {

    @RequestMapping(value = {
            "/",
            "/agent",
            "/agent/**",
            "/dapr",
            "/dapr/**",
            "/capability-catalog",
            "/capability-catalog/**",
            "/model-configs",
            "/model-configs/**",
            "/prompt-configs",
            "/prompt-configs/**",
            "/billing/**"
    })
    public String forward() {
        return "forward:/index.html";
    }
}
