package com.hmall.user.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmall.user.domain.dto.LoginFormDTO;
import com.hmall.user.domain.po.User;
import com.hmall.user.domain.vo.UserLoginVO;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Map;

public interface IUserService extends IService<User> {

    UserLoginVO login(LoginFormDTO loginFormDTO);

    UserLoginVO refresh(String refreshToken);

    void logout(Jwt jwt, String refreshToken);

    void deductMoney(Long userId, String pw, Integer totalFee);

    Map<String, Long> adminOverview();
}
