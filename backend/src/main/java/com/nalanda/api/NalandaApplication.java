package com.nalanda.api;


/* Spring Boot entry point and component-scan root for the backend API. */
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class NalandaApplication {

    public static void main(String[] args) {
        SpringApplication.run(NalandaApplication.class, args);
    }
}