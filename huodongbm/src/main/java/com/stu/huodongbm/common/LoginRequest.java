package com.stu.huodongbm.common;

import lombok.Data;

@Data
public class LoginRequest {
    private String username;
    private String password;
    private String realName;
    private String phone;
    private String oldPassword;
    private String newPassword;
}