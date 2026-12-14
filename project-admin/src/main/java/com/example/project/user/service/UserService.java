package com.example.project.user.service;

import com.example.project.user.vo.UserVO;

public interface UserService {
    UserVO register(String username, String password, String nickname);
    UserVO login(String username, String password);
}
