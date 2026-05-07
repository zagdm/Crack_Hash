package org.crackHash.manager;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;


@SpringBootApplication
public class ManagerApplication {
	public static void main(String[] args) {
		SpringApplication.run(ManagerApplication.class, args);
	}
}
/*
  crackhash-worker-2:
    image: crackhash-worker:latest
    environment:
      CRACKHASH_MANAGER_URL: http://crackhash-manager:8080
      SERVER_PORT: "8081"
    depends_on:
      - crackhash-manager
      - crackhash-worker-1
    networks:
      - app-network

  crackhash-worker-3:
    image: crackhash-worker:latest
    environment:
      CRACKHASH_MANAGER_URL: http://crackhash-manager:8080
      SERVER_PORT: "8081"
    depends_on:
      - crackhash-manager
      - crackhash-worker-1
    networks:
      - app-network

* */