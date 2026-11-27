package com.stu.huodongbm.service;

import com.stu.huodongbm.entity.Notification;
import com.stu.huodongbm.mapper.NotificationMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 通知发送与查询：审核结果、活动开始、活动下线等节点向对应用户写入站内信。
 */
@Service
public class NotificationService {

    @Autowired
    private NotificationMapper notificationMapper;

    public void send(Integer userId, String title, String content, String type) {
        send(userId, title, content, type, null);
    }

    public void send(Integer userId, String title, String content, String type, Integer activityId) {
        if (userId == null) {
            return;
        }
        Notification n = new Notification();
        n.setUserId(userId);
        n.setTitle(title);
        n.setContent(content);
        n.setType(type);
        n.setActivityId(activityId);
        n.setReadFlag(0);
        notificationMapper.insert(n);
    }

    public void sendBatch(List<Integer> userIds, String title, String content, String type) {
        sendBatch(userIds, title, content, type, null);
    }

    public void sendBatch(List<Integer> userIds, String title, String content, String type, Integer activityId) {
        if (userIds == null) {
            return;
        }
        userIds.stream().distinct().forEach(id -> send(id, title, content, type, activityId));
    }
}