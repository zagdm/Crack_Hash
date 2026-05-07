package org.crackHash.worker;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;
import java.time.Duration;


@Configuration
public class WorkerConfig {
    @Bean
    public RestTemplate responseRestTemplate(
            @Value("${crackhash.response.connect-timeout-ms}") int connectMs,
            @Value("${crackhash.response.read-timeout-ms}") int readMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(connectMs));
        factory.setReadTimeout(Duration.ofMillis(readMs));

        return new RestTemplate(factory);
    }

    @Bean
    public String managerUrl(@Value("${crackhash.manager.url}") String url) {
        return url;
    }

    @Bean
    public long calcPerMs(@Value("${crackhash.task.crack-speed-ms}") long count) {
        return count;
    }

}
