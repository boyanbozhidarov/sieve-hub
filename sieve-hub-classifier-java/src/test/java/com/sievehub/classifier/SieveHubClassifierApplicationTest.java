package com.sievehub.classifier;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.sievehub.classifier.service.EmailClassificationService;

@SpringBootTest(properties = "sieve.classifier.llm.api-key=test-key")
class SieveHubClassifierApplicationTest {

    @Autowired
    private EmailClassificationService service;

    @Test
    void contextLoads() {
        assertThat(service).isNotNull();
    }
}
