package com.example.practice.Controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class FistController {
    @GetMapping("/")
    public String home() {
        return "API is running Jazib";
    }

    @GetMapping("/hello")
    public String hello() {
        return "Hello World";
    }
}