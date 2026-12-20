package com.hmall.user.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hmall.common.security.SecurityProperties;
import com.hmall.user.domain.po.RolePermission;
import com.hmall.user.domain.po.User;
import com.hmall.user.mapper.RolePermissionMapper;
import com.hmall.user.mapper.UserMapper;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
/**
 * 自定义用户详情服务
 */
@Service
public class HmallUserDetailsService implements UserDetailsService {

    private final UserMapper userMapper;
    private final RolePermissionMapper rolePermissionMapper;
    private final SecurityProperties securityProperties;


    public HmallUserDetailsService(UserMapper userMapper,
                                   RolePermissionMapper rolePermissionMapper,
                                   SecurityProperties securityProperties) {
        this.userMapper = userMapper;
        this.rolePermissionMapper = rolePermissionMapper;
        this.securityProperties = securityProperties;
    }

    /**
     * 根据用户名加载用户详情
     */
    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        User user = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (user == null) {
            throw new UsernameNotFoundException("用户名不存在: " + username);
        }
        List<String> roles = new ArrayList<>();
        roles.add("USER");
        List<String> adminUsernames = securityProperties.getAdminUsernames();
        if (adminUsernames != null && adminUsernames.contains(user.getUsername())) {
            roles.add("ADMIN");
        }
        List<String> permissions = rolePermissionMapper.selectList(
                        new LambdaQueryWrapper<RolePermission>().in(RolePermission::getRole, roles))
                .stream()
                .map(RolePermission::getPermission)
                .distinct()
                .sorted()
                .collect(Collectors.toList());
        return new LoginUser(user.getId(), user.getUsername(), user.getPassword(),
                user.getBalance(), user.getStatus(), roles, permissions);
    }
}
