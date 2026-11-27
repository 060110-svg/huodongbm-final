package com.stu.huodongbm.controller.api;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.stu.huodongbm.common.LoginUser;
import com.stu.huodongbm.common.Result;
import com.stu.huodongbm.common.UserContext;
import com.stu.huodongbm.entity.Notification;
import com.stu.huodongbm.mapper.NotificationMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class ApiNotificationController {

    @Autowired
    private NotificationMapper notificationMapper;

    @GetMapping
    public Result<Map<String, Object>> my() {
        LoginUser user = UserContext.get();
        if (user == null) {
            return Result.fail(401, "未登录");
        }
        List<Notification> list = notificationMapper.selectList(Wrappers.lambdaQuery(Notification.class)
                .eq(Notification::getUserId, user.getId())
                .orderByAsc(Notification::getReadFlag)
                .orderByDesc(Notification::getId)
                .last("LIMIT 50"));
        long unread = notificationMapper.selectCount(Wrappers.lambdaQuery(Notification.class)
                .eq(Notification::getUserId, user.getId())
                .eq(Notification::getReadFlag, 0));
        Map<String, Object> data = new HashMap<>();
        data.put("list", list);
        data.put("unread", unread);
        return Result.ok(data);
    }

    @PostMapping("/read-all")
    public Result<Void> readAll() {
        LoginUser user = UserContext.get();
        if (user == null) {
            return Result.fail(401, "未登录");
        }
        Notification update = new Notification();
        update.setReadFlag(1);
        notificationMapper.update(update, Wrappers.lambdaUpdate(Notification.class)
                .eq(Notification::getUserId, user.getId())
                .eq(Notification::getReadFlag, 0));
        return Result.ok();
    }

    @PostMapping("/{id}/read")
    public Result<Void> read(@PathVariable Integer id) {
        LoginUser user = UserContext.get();
        if (user == null) {
            return Result.fail(401, "未登录");
        }
        Notification update = new Notification();
        update.setReadFlag(1);
        notificationMapper.update(update, Wrappers.lambdaUpdate(Notification.class)
                .eq(Notification::getId, id)
                .eq(Notification::getUserId, user.getId()));
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Integer id) {
        LoginUser user = UserContext.get();
        if (user == null) {
            return Result.fail(401, "未登录");
        }
        notificationMapper.delete(Wrappers.lambdaQuery(Notification.class)
                .eq(Notification::getId, id)
                .eq(Notification::getUserId, user.getId()));
        return Result.ok();
    }
}