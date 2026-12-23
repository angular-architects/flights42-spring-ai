package com.flights42.aiserver;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Tells the Angular client which backend it talks to and what it supports. */
@RestController
class InfoController {

    record Info(String name, boolean dashboardCaching) {
    }

    @GetMapping("/info")
    Info info() {
        return new Info("Spring AI", false);
    }
}
