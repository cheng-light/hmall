package com.hmall.user.controller;

import com.hmall.user.domain.dto.LoginFormDTO;
import com.hmall.user.domain.vo.UserLoginVO;
import com.hmall.user.service.IUserService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiImplicitParam;
import io.swagger.annotations.ApiImplicitParams;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Api(tags = "用户相关接口")
@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class UserController {

    private final IUserService userService;

    @ApiOperation("用户登录接口")
    @PostMapping("login")
    public UserLoginVO login(@RequestBody @Validated LoginFormDTO loginFormDTO) {
        return userService.login(loginFormDTO);
    }

    @ApiOperation("刷新令牌")
    @PostMapping("/refresh")
    public UserLoginVO refresh(@RequestParam("refreshToken") String refreshToken) {
        return userService.refresh(refreshToken);
    }

    @ApiOperation("注销登录")
    @PostMapping("/logout")
    public void logout(@AuthenticationPrincipal Jwt jwt,
                       @RequestParam(value = "refreshToken", required = false) String refreshToken) {
        userService.logout(jwt, refreshToken);
    }

    @ApiOperation("扣减余额")
    @ApiImplicitParams({
            @ApiImplicitParam(name = "pw", value = "支付密码"),
            @ApiImplicitParam(name = "amount", value = "支付金额")
    })
    @PutMapping("/money/deduct")
    public void deductMoney(@RequestParam("pw") String pw, @RequestParam("amount") Integer amount,
                            @AuthenticationPrincipal Jwt jwt) {
        userService.deductMoney(Long.valueOf(jwt.getSubject()), pw, amount);
    }

    @ApiOperation("管理员数据总览（演示方法级权限，需要 ROLE_ADMIN）")
    @GetMapping("/admin/overview")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Long> adminOverview() {
        return userService.adminOverview();
    }
}
