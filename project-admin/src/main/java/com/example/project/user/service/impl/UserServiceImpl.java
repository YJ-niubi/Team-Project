package com.example.project.user.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.project.user.mapper.SysUserMapper;
import com.example.project.user.model.SysUser;
import com.example.project.user.service.UserService;
import com.example.project.user.vo.UserVO;
import jakarta.annotation.Resource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class UserServiceImpl implements UserService {
    @Resource
    private SysUserMapper mapper;

    // BCrypt：存库的是加密串，登录时拿明文和它比对；同一密码每次加密结果都不同
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @Override
    public UserVO register(String username, String password, String nickname) {
        // 用户名唯一，先查重
        if (mapper.selectOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username)) != null) {
            throw new IllegalArgumentException("用户名已存在");
        }
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(encoder.encode(password));
        user.setNickname(nickname);
        mapper.insert(user);
        return toVO(user);
    }

    @Override
    public UserVO login(String username, String password) {
        SysUser user = mapper.selectOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        if (user == null) throw new IllegalArgumentException("用户不存在");
        if (!encoder.matches(password, user.getPassword())) throw new IllegalArgumentException("密码错误");
        return toVO(user);
    }

    // 实体 → VO，避开 password 字段
    private UserVO toVO(SysUser user) {
        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        return vo;
    }
}
