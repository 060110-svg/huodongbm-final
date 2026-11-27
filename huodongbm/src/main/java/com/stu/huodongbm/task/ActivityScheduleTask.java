package com.stu.huodongbm.task;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.stu.huodongbm.entity.Activity;
import com.stu.huodongbm.entity.Registration;
import com.stu.huodongbm.service.ActivityService;
import com.stu.huodongbm.service.NotificationService;
import com.stu.huodongbm.service.RegistrationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.List;

@Component
public class ActivityScheduleTask {

    @Autowired
    private ActivityService activityService;

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private NotificationService notificationService;

    @Scheduled(cron = "0 * * * * ?")
    @Transactional(rollbackFor = Exception.class)
    public void updateActivityStatus() {
        Date now = new Date();

        // 先取出即将流转为进行中的活动，流转后给报名者发"活动已开始"通知
        List<Activity> starting = activityService.list(Wrappers.lambdaQuery(Activity.class)
                .eq(Activity::getStatus, "published")
                .le(Activity::getStartTime, now)
                .gt(Activity::getEndTime, now));

        LambdaUpdateWrapper<Activity> ongoingWrapper = new LambdaUpdateWrapper<>();
        ongoingWrapper.eq(Activity::getStatus, "published")
                .le(Activity::getStartTime, now)
                .gt(Activity::getEndTime, now)
                .set(Activity::getStatus, "ongoing");
        activityService.update(null, ongoingWrapper);

        LambdaUpdateWrapper<Activity> endedWrapper = new LambdaUpdateWrapper<>();
        endedWrapper.in(Activity::getStatus, "published", "ongoing")
                .le(Activity::getEndTime, now)
                .set(Activity::getStatus, "ended");
        activityService.update(null, endedWrapper);

        for (Activity a : starting) {
            List<Integer> userIds = registrationService.list(Wrappers.lambdaQuery(Registration.class)
                            .eq(Registration::getActivityId, a.getId())
                            .in(Registration::getStatus, "approved", "registered"))
                    .stream().map(Registration::getUserId).toList();
            notificationService.sendBatch(userIds, "活动已开始",
                    "「" + a.getTitle() + "」正在进行中，已通过审核的同学可凭签到码签到", "start", a.getId());
        }
    }
}