package com.hmall.gateway.config;

import com.hmall.common.config.JwtProperties;
import com.hmall.common.security.JwtConstants;
import com.hmall.common.security.RedisKeys;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.rsa.crypto.KeyStoreKeyFactory;
import org.springframework.security.web.server.SecurityWebFilterChain;
import reactor.core.publisher.Mono;

import java.security.KeyPair;
import java.security.interfaces.RSAPublicKey;
import java.util.List;

@Configuration
@EnableConfigurationProperties({JwtProperties.class, AuthProperties.class})
public class SecurityConfig {

    @Bean
    public KeyPair keyPair(JwtProperties properties) {
        KeyStoreKeyFactory keyStoreKeyFactory =
                new KeyStoreKeyFactory(properties.getLocation(), properties.getPassword().toCharArray());
        return keyStoreKeyFactory.getKeyPair(properties.getAlias(), properties.getPassword().toCharArray());
    }

    /**
     * 验签 + issuer 校验 + 注销黑名单校验
     */
    @Bean
    public ReactiveJwtDecoder reactiveJwtDecoder(KeyPair keyPair,
                                                 ReactiveStringRedisTemplate redisTemplate) {
        NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder
                .withPublicKey((RSAPublicKey) keyPair.getPublic())
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(JwtConstants.ISSUER));
        return token -> decoder.decode(token).flatMap(jwt -> {
            String jti = jwt.getId();
            if (jti == null) {
                return Mono.just(jwt);
            }
            return redisTemplate.hasKey(RedisKeys.TOKEN_BLACKLIST + jti)
                    .flatMap(revoked -> {
                        if (revoked) {
                            return Mono.<Jwt>error(new BadJwtException("令牌已失效"));
                        }
                        return Mono.just(jwt);
                    });
        });
    }

    @Bean
    public RestServerAuthenticationEntryPoint restServerAuthenticationEntryPoint() {
        return new RestServerAuthenticationEntryPoint();
    }

    @Bean
    public SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http,
                                                         AuthProperties authProperties,
                                                         RestServerAuthenticationEntryPoint entryPoint) {
        List<String> excludePaths = authProperties.getExcludePaths();
        return http
                .csrf(csrf -> csrf.disable())
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable())
                .logout(logout -> logout.disable())
                .authorizeExchange(exchange -> {
                    if (excludePaths != null && !excludePaths.isEmpty()) {
                        exchange.pathMatchers(excludePaths.toArray(new String[0])).permitAll();
                    }
                    exchange.anyExchange().authenticated();
                })
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                .exceptionHandling(handling -> handling.authenticationEntryPoint(entryPoint))
                .build();
    }
}
