package com.hmall.trade.listener;

import com.hmall.trade.config.RabbitMqConfig;
import com.hmall.trade.service.IOrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.ExchangeTypes;
import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class PayStatusListener {

    private final IOrderService orderService;

    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(name = RabbitMqConfig.PAY_QUEUE, durable = "true"),
            exchange = @Exchange(name = RabbitMqConfig.PAY_EXCHANGE,
                    type = ExchangeTypes.TOPIC, durable = "true"),
            key = RabbitMqConfig.PAY_ROUTING_KEY
    ))
    public void listenPaySuccess(Long orderId) {
        boolean changed = orderService.markOrderPaySuccess(orderId);
        if (changed) {
            log.info("支付成功消息已处理，orderId={}", orderId);
        } else {
            log.warn("订单状态未变更，可能是重复消息或订单已关闭，orderId={}", orderId);
        }
    }
}
