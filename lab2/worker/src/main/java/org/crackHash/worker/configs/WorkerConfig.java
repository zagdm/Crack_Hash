package org.crackHash.worker.configs;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;


@Configuration
public class WorkerConfig {

    @Bean
    public long calcPerMs(@Value("${crackhash.task.crack-speed-ms}") long count) {
        return count;
    }
    @Bean
    public long cacheCapacity(@Value("${crackhash.task.cacheCapacity}") long cap) {
        return cap;
    }

}
