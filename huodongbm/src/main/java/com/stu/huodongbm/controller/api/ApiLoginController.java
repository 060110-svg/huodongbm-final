package com.stu.huodongbm.controller.api;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.stu.huodongbm.common.LoginRequest;
import com.stu.huodongbm.common.LoginUser;
import com.stu.huodongbm.common.Result;
import com.stu.huodongbm.common.UserContext;
import com.stu.huodongbm.entity.User;
import com.stu.huodongbm.service.LoginAttemptService;
import com.stu.huodongbm.service.UserService;
import com.stu.huodongbm.util.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ApiLoginController {

    private static final BCryptPasswordEncoder ENCODER = new BCryptPasswordEncoder();

    @Autowired
    private UserService userService;

    @Autowired
    private LoginAttemptService loginAttemptService;

    @Autowired
    private JwtUtil jwtUtil;

    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody LoginRequest req, HttpServletRequest request) {
        String username = req.getUsername();
        String password = req.getPassword();
        if (username == null || username.trim().isEmpty() || password == null) {
            return Result.fail("用户名和密码不能为空");
        }

        String attemptKey = request.getRemoteAddr() + "|" + username;
        if (loginAttemptService.isBlocked(attemptKey)) {
            return Result.fail("失败次数过多，请10分钟后再试");
        }

        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(User::getUsername, username);
        User user = userService.getOne(wrapper);

        if (user != null && passwordMatches(password, user.getPassword())) {
            loginAttemptService.recordSuccess(attemptKey);
            if (!isHashed(user.getPassword())) {
                user.setPassword(ENCODER.encode(password));
                userService.updateById(user);
            }

            String token = jwtUtil.generate(user.getId(), user.getUsername(), user.getRealName(), user.getRole());

            Map<String, Object> data = new HashMap<>();
            data.put("token", token);
            LoginUser loginUser = new LoginUser(user.getId(), user.getUsername(), user.getRealName(), user.getRole());
            loginUser.setPhone(user.getPhone());
            data.put("user", loginUser);
            return Result.ok(data);
        } else {
            loginAttemptService.recordFailure(attemptKey);
            return Result.fail("用户名或密码错误");
        }
    }

    @GetMapping("/user/info")
    public Result<LoginUser> info() {
        LoginUser user = UserContext.get();
        if (user == null) {
            return Result.fail(401, "未登录");
        }
        User db = userService.getById(user.getId());
        if (db != null) {
            user.setRealName(db.getRealName());
            user.setPhone(db.getPhone());
        }
        return Result.ok(user);
    }

    @PostMapping("/logout")
    public Result<Void> logout() {
        return Result.ok();
    }

    /** 注册时检查用户名是否可用：true=可用，false=已被占用 */
    @GetMapping("/register/check")
    public Result<Map<String, Object>> checkUsername(@RequestParam(required = false) String username) {
        String u = username == null ? "" : username.trim();
        Map<String, Object> data = new HashMap<>();
        if (u.isEmpty()) {
            data.put("available", true);
            return Result.ok(data);
        }
        boolean taken = userService.count(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, u)) > 0;
        data.put("available", !taken);
        return Result.ok(data);
    }

    /** 学生自助注册：仅可注册学生账号，注册成功后自动登录返回 token */
    @PostMapping("/register")
    public Result<Map<String, Object>> register(@RequestBody LoginRequest req) {
        String username = req.getUsername() == null ? "" : req.getUsername().trim();
        String password = req.getPassword();
        String realName = req.getRealName() == null ? "" : req.getRealName().trim();
        String phone = req.getPhone() == null ? "" : req.getPhone().trim();

        if (username.isEmpty()) {
            return Result.fail("用户名不能为空");
        }
        if (username.length() < 3 || username.length() > 50) {
            return Result.fail("用户名长度需在 3-50 个字符之间");
        }
        if (password == null || password.length() < 6) {
            return Result.fail("密码至少 6 位");
        }
        if (realName.isEmpty()) {
            return Result.fail("真实姓名不能为空");
        }
        if (realName.length() > 50) {
            return Result.fail("真实姓名不能超过 50 个字符");
        }
        if (phone.length() > 20) {
            return Result.fail("手机号不能超过 20 个字符");
        }
        if (userService.count(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, username)) > 0) {
            return Result.fail("该用户名已被注册");
        }

        User u = new User();
        u.setUsername(username);
        u.setPassword(ENCODER.encode(password));
        u.setRealName(realName);
        u.setRole("student");
        u.setPhone(phone.isEmpty() ? null : phone);
        userService.save(u);

        String token = jwtUtil.generate(u.getId(), u.getUsername(), u.getRealName(), u.getRole());
        LoginUser loginUser = new LoginUser(u.getId(), u.getUsername(), u.getRealName(), u.getRole());
        loginUser.setPhone(u.getPhone());
        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        data.put("user", loginUser);
        return Result.ok(data);
    }

    /** 修改个人资料：真实姓名与手机号 */
    @PutMapping("/user/profile")
    public Result<LoginUser> updateProfile(@RequestBody LoginRequest req) {
        LoginUser current = UserContext.get();
        if (current == null) {
            return Result.fail(401, "未登录");
        }
        String realName = req.getRealName() == null ? "" : req.getRealName().trim();
        String phone = req.getPhone() == null ? "" : req.getPhone().trim();
        if (realName.isEmpty()) {
            return Result.fail("真实姓名不能为空");
        }
        if (realName.length() > 50) {
            return Result.fail("真实姓名不能超过 50 个字符");
        }
        if (phone.length() > 20) {
            return Result.fail("手机号不能超过 20 个字符");
        }
        User u = userService.getById(current.getId());
        if (u == null) {
            return Result.fail(404, "用户不存在");
        }
        u.setRealName(realName);
        u.setPhone(phone.isEmpty() ? null : phone);
        userService.updateById(u);

        LoginUser loginUser = new LoginUser(u.getId(), u.getUsername(), u.getRealName(), u.getRole());
        loginUser.setPhone(u.getPhone());
        return Result.ok(loginUser);
    }

    /** 修改密码：需校验旧密码，成功后前端重新登录 */
    @PutMapping("/user/password")
    public Result<Void> updatePassword(@RequestBody LoginRequest req) {
        LoginUser current = UserContext.get();
        if (current == null) {
            return Result.fail(401, "未登录");
        }
        String oldPassword = req.getOldPassword();
        String newPassword = req.getNewPassword();
        if (oldPassword == null || oldPassword.isEmpty()) {
            return Result.fail("请输入原密码");
        }
        if (newPassword == null || newPassword.length() < 6) {
            return Result.fail("新密码至少 6 位");
        }
        User u = userService.getById(current.getId());
        if (u == null) {
            return Result.fail(404, "用户不存在");
        }
        if (!passwordMatches(oldPassword, u.getPassword())) {
            return Result.fail("原密码不正确");
        }
        u.setPassword(ENCODER.encode(newPassword));
        userService.updateById(u);
        return Result.ok();
    }

    private static boolean isHashed(String stored) {
        return stored != null && stored.length() == 60 && stored.startsWith("$2");
    }

    private static boolean passwordMatches(String raw, String stored) {
        if (raw == null || stored == null) {
            return false;
        }
        if (isHashed(stored)) {
            return ENCODER.matches(raw, stored);
        }
        return stored.equals(raw);
    }
}