package com.example.project.user.vo;

import lombok.Data;

// 返回给前端的用户视图：特意不含 password 字段
@Data
public class UserVO {
    private Long id;
    private String username;
    private String nickname;
}
