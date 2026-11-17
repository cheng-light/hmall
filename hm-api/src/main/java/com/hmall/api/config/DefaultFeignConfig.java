package com.hmall.api.config;

import com.hmall.common.utils.UserContext;
import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;

/**
 * Feign 调用时透传当前登录用户，保证下游服务能拿到 UserContext
 */
public class DefaultFeignConfig {

    /**
     * 透传当前登录用户
     * @return RequestInterceptor
     */
    @Bean
    public RequestInterceptor userInfoRequestInterceptor() {
        return template -> {
            Long userId = UserContext.getUser();
            if (userId != null) {
                template.header("user-info", userId.toString());
            }
        };
    }
}
