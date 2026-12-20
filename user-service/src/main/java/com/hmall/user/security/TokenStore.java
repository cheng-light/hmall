package com.hmall.user.security;

import com.hmall.common.config.JwtProperties;
import com.hmall.common.exception.ForbiddenException;
import com.hmall.common.security.RedisKeys;
import com.hmall.common.security.SecurityProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.UUID;

/**
 * 基于 Redis 的令牌存储：注销黑名单、刷新令牌、登录失败计数
 */
@Service
@RequiredArgsConstructor
public class TokenStore {

    private final StringRedisTemplate redisTemplate;
    private final JwtProperties jwtProperties;
    private final SecurityProperties securityProperties;

    public void blacklist(String jti, Duration ttl) {
        if (jti == null || ttl == null || ttl.isNegative() || ttl.isZero()) {
            return;
        }
        redisTemplate.opsForValue().set(RedisKeys.TOKEN_BLACKLIST + jti, "1", ttl);
    }

    public boolean isBlacklisted(String jti) {
        return jti != null && Boolean.TRUE.equals(redisTemplate.hasKey(RedisKeys.TOKEN_BLACKLIST + jti));
    }

    public String createRefreshToken(String username) {
        String token = UUID.randomUUID().toString().replace("-", "");
        redisTemplate.opsForValue()
                .set(RedisKeys.REFRESH_TOKEN + token, username, jwtProperties.getRefreshTTL());
        return token;
    }

    public String getRefreshUsername(String refreshToken) {
        if (refreshToken == null || refreshToken.isEmpty()) {
            return null;
        }
        return redisTemplate.opsForValue().get(RedisKeys.REFRESH_TOKEN + refreshToken);
    }

    public void deleteRefreshToken(String refreshToken) {
        if (refreshToken != null && !refreshToken.isEmpty()) {
            redisTemplate.delete(RedisKeys.REFRESH_TOKEN + refreshToken);
        }
    }

    public void ensureNotLocked(String username) {
        String value = redisTemplate.opsForValue().get(RedisKeys.LOGIN_FAILURE + username);
        if (value != null && Long.parseLong(value) >= securityProperties.getMaxLoginFailures()) {
            throw new ForbiddenException("密码错误次数过多，请稍后再试");
        }
    }

    public void recordLoginFailure(String username) {
        String key = RedisKeys.LOGIN_FAILURE + username;
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redisTemplate.expire(key, securityProperties.getLoginLockDuration());
        }
    }

    public void clearLoginFailures(String username) {
        redisTemplate.delete(RedisKeys.LOGIN_FAILURE + username);
    }
}
