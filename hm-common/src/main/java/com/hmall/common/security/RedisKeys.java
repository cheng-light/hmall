package com.hmall.common.security;

public final class RedisKeys {

    /**
     * 已注销/吊销的 access token（值为 jti）
     */
    public static final String TOKEN_BLACKLIST = "auth:blacklist:jti:";

    /**
     * 刷新令牌（值为用户名）
     */
    public static final String REFRESH_TOKEN = "auth:refresh:";

    /**
     * 登录失败计数（值为次数）
     */
    public static final String LOGIN_FAILURE = "auth:login-fail:";

    private RedisKeys() {
    }
}
