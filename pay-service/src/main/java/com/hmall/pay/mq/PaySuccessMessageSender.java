package com.hmall.pay.mq;

import com.hmall.pay.config.RabbitMqConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.concurrent.ListenableFutureCallback;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaySuccessMessageSender {

    private final RabbitTemplate rabbitTemplate;

    public void send(Long orderId) {
        try {
            CorrelationData correlationData = new CorrelationData(orderId.toString());
            correlationData.getFuture().addCallback(new ListenableFutureCallback<CorrelationData.Confirm>() {
                @Override
                public void onFailure(Throwable ex) {
                    log.error("支付成功消息确认异常，orderId={}", orderId, ex);
                }

                @Override
                public void onSuccess(CorrelationData.Confirm confirm) {
                    if (confirm == null || !confirm.isAck()) {
                        log.error("支付成功消息被 nack，orderId={}, reason={}", orderId,
                                confirm == null ? "null" : confirm.getReason());
                    } else {
                        log.info("支付成功消息已投递，orderId={}", orderId);
                    }
                }
            });
            rabbitTemplate.convertAndSend(RabbitMqConfig.PAY_EXCHANGE,
                    RabbitMqConfig.PAY_ROUTING_KEY, orderId, correlationData);
        } catch (Exception e) {
            // 支付已成功，通知失败不能回滚支付，交给交易服务的定时任务兜底
            log.error("支付成功消息发送失败，等待定时任务补偿，orderId={}", orderId, e);
        }
    }
}
