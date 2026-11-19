package com.hmall.api.fallback;

import com.hmall.api.client.PayClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class PayClientFallbackFactory implements FallbackFactory<PayClient> {

    /**
     * 降级返回 null
     */
    @Override
    public PayClient create(Throwable cause) {
        return bizOrderNo -> {
            log.warn("查询支付状态失败，降级返回 null，bizOrderNo={}", bizOrderNo, cause);
            return null;
        };
    }
}
