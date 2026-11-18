package com.hmall.api.fallback;

import com.hmall.api.client.CartClient;
import com.hmall.common.exception.BizIllegalException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.Collection;

@Slf4j
@Component
public class CartClientFallbackFactory implements FallbackFactory<CartClient> {

    @Override
    public CartClient create(Throwable cause) {
        return new CartClient() {
            @Override
            public void deleteCartItemByIds(Collection<Long> ids) {
                log.error("清理购物车失败，ids={}", ids, cause);
                // 下单流程要求购物车清理与其他分支同时成功，失败必须抛出以触发全局回滚
                throw new BizIllegalException("清理购物车失败，请稍后重试");
            }
        };
    }
}
