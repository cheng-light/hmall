package com.hmall.trade.mq;

import com.hmall.common.domain.mq.MultiDelayMessage;
import com.hmall.trade.config.RabbitMqConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.concurrent.ListenableFutureCallback;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderDelayMessageSender {

    private final RabbitTemplate rabbitTemplate;

    public void send(MultiDelayMessage<Long> message) {
        if (message == null || message.getDelayMillis() == null || message.getDelayMillis().isEmpty()) {
            return;
        }
        long delay = message.getDelayMillis().get(0);
        Long orderId = message.getData();
        try {
            CorrelationData correlationData = new CorrelationData(orderId + "-" + delay);
            correlationData.getFuture().addCallback(new ListenableFutureCallback<CorrelationData.Confirm>() {
                @Override
                public void onFailure(Throwable ex) {
                    log.error("延迟消息确认异常，orderId={}, delay={}", orderId, delay, ex);
                }

                @Override
                public void onSuccess(CorrelationData.Confirm confirm) {
                    if (confirm == null || !confirm.isAck()) {
                        log.error("延迟消息被 nack，orderId={}, delay={}", orderId, delay);
                    }
                }
            });
            rabbitTemplate.convertAndSend(RabbitMqConfig.DELAY_EXCHANGE,
                    RabbitMqConfig.DELAY_ROUTING_KEY, message,
                    m -> {
                        m.getMessageProperties().setDelay((int) delay);
                        return m;
                    },
                    correlationData);
        } catch (Exception e) {
            log.error("延迟消息发送失败，orderId={}, delay={}", orderId, delay, e);
        }
    }
}
