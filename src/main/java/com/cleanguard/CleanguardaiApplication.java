package com.cleanguard;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class CleanguardaiApplication {

    public static void main(String[] args) {
        SpringApplication.run(CleanguardaiApplication.class, args);
        System.out.println("================================================");
        System.out.println(" CleanGuard AI is running!");
        System.out.println(" Open your browser at: http://localhost:8080/login");
        System.out.println("================================================");
    }

}