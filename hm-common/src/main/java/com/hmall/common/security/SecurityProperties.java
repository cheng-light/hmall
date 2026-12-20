package com.hmall.common.security;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.Collections;
import java.util.List;

@Data
@ConfigurationProperties(prefix = "hm.security")
public class SecurityProperties {

    /**
     * 这些用户名登录后获得 ROLE_ADMIN。
     * 演示方法级授权用；生产环境应从数据库的角色表读取。
     */
    private List<String> adminUsernames = Collections.singletonList("admin");

    /**
     * 允许的最大连续登录失败次数
     */
    private int maxLoginFailures = 5;

    /**
     * 连续登录失败达到阈值后的锁定时长
     */
    private Duration loginLockDuration = Duration.ofMinutes(10);
}
