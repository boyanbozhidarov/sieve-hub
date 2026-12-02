package com.sievehub.api.config;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.sievehub.contracts.Exchanges;

/**
 * api declares only the exchange it publishes to. Queues and their bindings belong to the
 * consuming services.
 */
@Configuration
@EnableScheduling
public class MessagingConfiguration {

    @Bean
    public TopicExchange apiExchange() {
        return new TopicExchange(Exchanges.API, true, false);
    }
}
