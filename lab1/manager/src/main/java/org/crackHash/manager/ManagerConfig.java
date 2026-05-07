package org.crackHash.manager;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Configuration
public class ManagerConfig {
    @Bean
    public RestTemplate taskRestTemplate(
            @Value("${crackhash.worker.connect-timeout-ms}") int connectMs,
            @Value("${crackhash.worker.read-timeout-ms}") int readMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(connectMs));
        factory.setReadTimeout(Duration.ofMillis(readMs));
        return new RestTemplate(factory);
    }

    @Bean
    public RestTemplate healthRestTemplate(
            @Value("${crackhash.health-check.connect-timeout-ms}") int connectMs,
            @Value("${crackhash.health-check.read-timeout-ms}") int readMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(connectMs));
        factory.setReadTimeout(Duration.ofMillis(readMs));
        return new RestTemplate(factory);
    }

    @Bean
    public List<String> workersUrls(@Value("${crackhash.worker.urls}") String urls) {
        return Arrays.stream(urls.split(",")).map(String::trim).filter(s -> !s.isEmpty()).collect(Collectors.toList());
    }

    @Bean
    public long requestTimeout(@Value("${crackhash.task.timeout-seconds}") long timeout) {
        return timeout*1000;
    }

    @Bean
    public List<String> alphabet(@Value("${crackhash.task.alphabet}") String chars_string) {
        return Arrays.stream(chars_string.split("(?!^)")).toList();
    }

    @Bean
    public int resultQueueCapacity(@Value("${crackhash.task.resultCapacity}") int resultQueueCapacity) {
        return resultQueueCapacity;
    }

    @Bean
    public int requestQueueCapacity(@Value("${crackhash.task.requestCapacity}") int requestQueueCapacity) {
        return requestQueueCapacity;
    }

}
