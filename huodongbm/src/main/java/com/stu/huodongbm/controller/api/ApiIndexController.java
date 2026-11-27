package com.stu.huodongbm.controller.api;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.stu.huodongbm.common.LoginUser;
import com.stu.huodongbm.common.RequireAdmin;
import com.stu.huodongbm.common.Result;
import com.stu.huodongbm.common.UserContext;
import com.stu.huodongbm.entity.Activity;
import com.stu.huodongbm.entity.Registration;
import com.stu.huodongbm.service.ActivityService;
import com.stu.huodongbm.service.RegistrationService;
import com.stu.huodongbm.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ApiIndexController {

    @Autowired
    private ActivityService activityService;

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private UserService userService;

    @RequireAdmin
    @GetMapping("/dashboard")
    public Result<Map<String, Object>> dashboard() {
        LoginUser user = UserContext.get();
        if (user == null) {
            return Result.fail(401, "未登录");
        }

        long activityCount = activityService.count();
        long publishedCount = activityService.count(new LambdaQueryWrapper<Activity>().eq(Activity::getStatus, "published"));
        long registrationCount = registrationService.count(new LambdaQueryWrapper<Registration>().eq(Registration::getStatus, "registered"));
        long userCount = userService.count();

        List<Activity> recentActivities = activityService.list(
                new LambdaQueryWrapper<Activity>().orderByDesc(Activity::getCreateTime).orderByDesc(Activity::getId).last("LIMIT 5")
        );
        activityService.fillRegisteredCount(recentActivities);

        // 近 7 日报名趋势（按天聚合，缺失日期补 0）
        java.time.LocalDate today = java.time.LocalDate.now();
        java.util.Date from = java.sql.Date.valueOf(today.minusDays(6));
        List<Map<String, Object>> trendRows = registrationService.listMaps(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Registration>()
                        .select("DATE_FORMAT(register_time,'%Y-%m-%d') AS d", "COUNT(*) AS cnt")
                        .ge("register_time", from)
                        .groupBy("d"));
        Map<String, Long> byDay = new HashMap<>();
        for (Map<String, Object> row : trendRows) {
            byDay.put(String.valueOf(row.get("d")), ((Number) row.get("cnt")).longValue());
        }
        List<Map<String, Object>> registrationTrend = new java.util.ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            java.time.LocalDate d = today.minusDays(i);
            Map<String, Object> point = new HashMap<>();
            point.put("date", d.format(java.time.format.DateTimeFormatter.ofPattern("MM-dd")));
            point.put("count", byDay.getOrDefault(d.toString(), 0L));
            registrationTrend.add(point);
        }

        // 活动状态分布
        List<Map<String, Object>> statusDistribution = new java.util.ArrayList<>();
        for (String s : List.of("published", "ongoing", "ended", "offline")) {
            Map<String, Object> item = new HashMap<>();
            item.put("status", s);
            item.put("count", activityService.count(new LambdaQueryWrapper<Activity>().eq(Activity::getStatus, s)));
            statusDistribution.add(item);
        }

        Map<String, Object> data = new HashMap<>();
        data.put("user", user);
        data.put("activityCount", activityCount);
        data.put("publishedCount", publishedCount);
        data.put("registrationCount", registrationCount);
        data.put("userCount", userCount);
        data.put("recentActivities", recentActivities);
        data.put("registrationTrend", registrationTrend);
        data.put("statusDistribution", statusDistribution);
        return Result.ok(data);
    }
}