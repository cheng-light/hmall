package com.hmall.pay.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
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

    @Bean
    public MessageConverter messageConverter() {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter();
        converter.setCreateMessageIds(true);
        return converter;
    }

    /**
     * 生产者也声明拓扑：交易服务未启动时，支付消息仍能进入队列等待消费
     */
    @Bean
    public Declarables payTopology() {
        TopicExchange exchange = new TopicExchange(PAY_EXCHANGE, true, false);
        Queue queue = QueueBuilder.durable(PAY_QUEUE).build();
        Binding binding = BindingBuilder.bind(queue).to(exchange).with(PAY_ROUTING_KEY);
        return new Declarables(exchange, queue, binding);
    }
}
