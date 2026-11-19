package com.hmall.trade.listener;

import com.hmall.common.domain.mq.MultiDelayMessage;
import com.hmall.trade.config.RabbitMqConfig;
import com.hmall.trade.domain.po.Order;
import com.hmall.trade.mq.OrderDelayMessageSender;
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
public class OrderTimeoutListener {

    private final IOrderService orderService;
    private final OrderDelayMessageSender delayMessageSender;

    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(name = RabbitMqConfig.DELAY_QUEUE, durable = "true"),
            exchange = @Exchange(name = RabbitMqConfig.DELAY_EXCHANGE,
                    type = ExchangeTypes.TOPIC, durable = "true", delayed = "true"),
            key = RabbitMqConfig.DELAY_ROUTING_KEY
    ))
    public void listenOrderDelayMessage(MultiDelayMessage<Long> message) {
        if (message == null || message.getDelayMillis() == null || message.getDelayMillis().isEmpty()) {
            return;
        }
        Long orderId = message.getData();
        // 当前档位已到期，先弹出
        message.removeNextDelay();

        Order order = orderService.getById(orderId);
        if (order == null || order.getStatus() == null || order.getStatus() != 1) {
            log.info("订单不存在或已支付/已关闭，停止超时检查，orderId={}", orderId);
            return;
        }
        if (message.hasNextDelay()) {
            log.info("订单仍未支付，进入下一档延迟检查，orderId={}, remaining={}", orderId, message.getDelayMillis().size());
            delayMessageSender.send(message);
            return;
        }
        log.info("订单超时未支付，准备取消，orderId={}", orderId);
        orderService.cancelOrder(orderId);
    }
}
