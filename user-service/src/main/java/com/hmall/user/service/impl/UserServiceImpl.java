package com.hmall.user.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmall.common.config.JwtProperties;
import com.hmall.common.exception.BadRequestException;
import com.hmall.common.exception.BizIllegalException;
import com.hmall.common.exception.ForbiddenException;
import com.hmall.common.security.JwtConstants;
import com.hmall.user.domain.dto.LoginFormDTO;
import com.hmall.user.domain.po.User;
import com.hmall.user.domain.vo.UserLoginVO;
import com.hmall.user.enums.UserStatus;
import com.hmall.user.mapper.UserMapper;
import com.hmall.user.security.LoginUser;
import com.hmall.user.security.TokenStore;
import com.hmall.user.service.IUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {

    private final PasswordEncoder passwordEncoder;

    private final AuthenticationManager authenticationManager;

    private final UserDetailsService userDetailsService;

    private final JwtEncoder jwtEncoder;

    private final JwtProperties jwtProperties;

    private final TokenStore tokenStore;

    /**
     * 登录
     */
    @Override
    public UserLoginVO login(LoginFormDTO loginDTO) {
        String username = loginDTO.getUsername();
        tokenStore.ensureNotLocked(username);
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(username, loginDTO.getPassword()));
        } catch (DisabledException e) {
            throw new ForbiddenException("用户被冻结");
        } catch (AuthenticationException e) {
            tokenStore.recordLoginFailure(username);
            throw new BadRequestException("用户名或密码错误");
        }
        tokenStore.clearLoginFailures(username);
        return buildLoginVO((LoginUser) authentication.getPrincipal());
    }

    /**
     * 刷新令牌
     */
    @Override
    public UserLoginVO refresh(String refreshToken) {
        String username = tokenStore.getRefreshUsername(refreshToken);
        if (username == null) {
            throw new BadRequestException("刷新令牌无效或已过期");
        }
        LoginUser loginUser;
        try {
            loginUser = (LoginUser) userDetailsService.loadUserByUsername(username);
        } catch (AuthenticationException e) {
            throw new BadRequestException("刷新令牌无效或已过期");
        }
        if (!loginUser.isEnabled()) {
            throw new ForbiddenException("用户被冻结");
        }
        // 旋转刷新令牌
        tokenStore.deleteRefreshToken(refreshToken);
        return buildLoginVO(loginUser);
    }

    /**
     * 退出登录
     */
    @Override
    public void logout(Jwt jwt, String refreshToken) {
        tokenStore.deleteRefreshToken(refreshToken);
        if (jwt == null || jwt.getId() == null || jwt.getExpiresAt() == null) {
            return;
        }
        Duration ttl = Duration.between(Instant.now(), jwt.getExpiresAt());
        tokenStore.blacklist(jwt.getId(), ttl);
    }

    /**
     * 构建登录VO
     */
    private UserLoginVO buildLoginVO(LoginUser loginUser) {
        String token = createToken(loginUser);
        String refreshToken = tokenStore.createRefreshToken(loginUser.getUsername());
        UserLoginVO vo = new UserLoginVO();
        vo.setUserId(loginUser.getUserId());
        vo.setUsername(loginUser.getUsername());
        vo.setBalance(loginUser.getBalance());
        vo.setToken(token);
        vo.setRefreshToken(refreshToken);
        return vo;
    }

    /**
     * 创建 JWT
     */
    private String createToken(LoginUser loginUser) {
        Instant now = Instant.now();
        List<String> roles = new ArrayList<>();
        List<String> permissions = new ArrayList<>();
        for (GrantedAuthority authority : loginUser.getAuthorities()) {
            String value = authority.getAuthority();
            if (value.startsWith("ROLE_")) {
                roles.add(value.substring("ROLE_".length()));
            } else {
                permissions.add(value);
            }
        }
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .id(UUID.randomUUID().toString())
                .issuer(JwtConstants.ISSUER)
                .subject(loginUser.getUserId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(jwtProperties.getTokenTTL()))
                .claim("roles", roles)
                .claim("permissions", permissions)
                .build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    /**
     * 扣款
     */
    @Override
    public void deductMoney(Long userId, String pw, Integer totalFee) {
        log.info("开始扣款");
        User user = getById(userId);
        if (user == null || !passwordEncoder.matches(pw, user.getPassword())) {
            throw new BizIllegalException("用户密码错误");
        }
        try {
            baseMapper.updateMoney(userId, totalFee);
        } catch (Exception e) {
            throw new RuntimeException("扣款失败，可能是余额不足！", e);
        }
        log.info("扣款成功");
    }

    /**
     * 管理员概览
     */
    @Override
    public Map<String, Long> adminOverview() {
        long total = count();
        long frozen = lambdaQuery().eq(User::getStatus, UserStatus.FROZEN).count();
        Map<String, Long> overview = new HashMap<>();
        overview.put("total", total);
        overview.put("frozen", frozen);
        return overview;
    }
}
