package com.database.courses_registry;
import reactor.core.publisher.Hooks;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class CoursesRegistryApplication {

	public static void main(String[] args) {
		Hooks.enableContextLossTracking();
		SpringApplication.run(CoursesRegistryApplication.class, args);
	}
}
