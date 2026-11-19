package com.hmall.trade.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.retry.MessageRecoverer;
import org.springframework.amqp.rabbit.retry.RepublishMessageRecoverer;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration
public class RabbitMqConfig {

    public static final String PAY_EXCHANGE = "pay.topic";
    public static final String PAY_QUEUE = "mark.order.pay.queue";
    public static final String PAY_ROUTING_KEY = "pay.success";

    public static final String DELAY_EXCHANGE = "trade.delay.topic";
    public static final String DELAY_QUEUE = "trade.order.delay.queue";
    public static final String DELAY_ROUTING_KEY = "order.query";

    public static final String ERROR_QUEUE = "error.queue";

    @Bean
    public MessageConverter messageConverter() {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter();
        converter.setCreateMessageIds(true);
        return converter;
    }

    @Bean
    public Queue errorQueue() {
        return QueueBuilder.durable(ERROR_QUEUE).build();
    }

    /**
     * 消费者本地重试耗尽后，把消息转投 error.queue，避免直接丢弃
     */
    @Bean
    public MessageRecoverer messageRecoverer(RabbitTemplate rabbitTemplate) {
        return new RepublishMessageRecoverer(rabbitTemplate, "", ERROR_QUEUE);
    }
}
