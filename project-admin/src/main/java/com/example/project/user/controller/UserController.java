package com.example.project.user.controller;

import com.example.project.common.Result;
import com.example.project.user.model.SysUser;
import com.example.project.user.service.UserService;
import com.example.project.user.vo.UserVO;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

// 只做三件事：接参数、调 Service、包 Result，不写业务逻辑
@RestController
@RequestMapping("/api/user")
public class UserController {
    @Resource
    private UserService userService;

    @PostMapping("/login")
    public Result<UserVO> login(@RequestBody SysUser user) {
        try {
            return Result.ok(userService.login(user.getUsername(), user.getPassword()));
        } catch (IllegalArgumentException e) {
            return Result.fail(e.getMessage());
        }
    }

    @PostMapping("/register")
    public Result<UserVO> register(@RequestBody SysUser user) {
        try {
            return Result.ok(userService.register(user.getUsername(), user.getPassword(), user.getNickname()));
        } catch (IllegalArgumentException e) {
            return Result.fail(e.getMessage());
        }
    }
}
