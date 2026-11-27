package com.stu.huodongbm.controller.api;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.stu.huodongbm.common.LoginUser;
import com.stu.huodongbm.common.RequireAdmin;
import com.stu.huodongbm.common.Result;
import com.stu.huodongbm.common.UserContext;
import com.stu.huodongbm.entity.Activity;
import com.stu.huodongbm.entity.Registration;
import com.stu.huodongbm.entity.User;
import com.stu.huodongbm.service.ActivityService;
import com.stu.huodongbm.service.RegistrationService;
import com.stu.huodongbm.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletResponse;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/registrations")
public class ApiRegistrationController {

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private ActivityService activityService;

    @Autowired
    private UserService userService;

    @Autowired
    private com.stu.huodongbm.service.NotificationService notificationService;

    private static final int PAGE_SIZE = 10;

    // 转义 LIKE 通配符，避免用户输入 % / _ 时匹配范围失真（反斜杠为 MySQL 默认转义符）
    private static String escapeLike(String kw) {
        return kw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private Activity lockActivity(Integer activityId) {
        return activityService.getOne(Wrappers.lambdaQuery(Activity.class)
                .eq(Activity::getId, activityId)
                .last("FOR UPDATE"));
    }

    private int countByStatus(Integer activityId, String status) {
        return (int) registrationService.count(Wrappers.lambdaQuery(Registration.class)
                .eq(Registration::getActivityId, activityId)
                .eq(Registration::getStatus, status));
    }

    private void syncCurrentParticipants(Activity activity) {
        if (activity != null) {
            activity.setCurrentParticipants(countByStatus(activity.getId(), "approved"));
            activityService.updateById(activity);
        }
    }

    @PostMapping("/join")
    @Transactional(rollbackFor = Exception.class)
    public Result<Void> join(@RequestParam Integer activityId) {
        LoginUser user = UserContext.get();
        if (user == null) {
            return Result.fail(401, "未登录");
        }
        if (!"student".equals(user.getRole())) {
            return Result.fail(403, "仅学生账号可以报名参加活动");
        }

        Activity activity = lockActivity(activityId);
        if (activity == null) {
            return Result.fail(404, "活动不存在");
        }
        if (!"published".equals(activity.getStatus())) {
            if ("ended".equals(activity.getStatus())) {
                return Result.fail(400, "活动已结束，无法报名");
            }
            if ("ongoing".equals(activity.getStatus())) {
                return Result.fail(400, "活动正在进行中，无法报名");
            }
            if ("offline".equals(activity.getStatus())) {
                return Result.fail(400, "活动已下线");
            }
            return Result.fail(400, "该活动当前不可报名");
        }
        if (activity.getDeadline() != null && activity.getDeadline().before(new Date())) {
            return Result.fail(400, "报名截止时间已过");
        }

        long existing = registrationService.count(Wrappers.lambdaQuery(Registration.class)
                .eq(Registration::getUserId, user.getId())
                .eq(Registration::getActivityId, activityId)
                .in(Registration::getStatus, "registered", "approved"));
        if (existing > 0) {
            return Result.fail(400, "您已报名该活动，请勿重复提交");
        }

        if (activity.getMaxParticipants() != null && activity.getMaxParticipants() > 0) {
            int approvedCount = countByStatus(activityId, "approved");
            int pendingCount = countByStatus(activityId, "registered");
            if (approvedCount + pendingCount >= activity.getMaxParticipants()) {
                return Result.fail(400, "报名名额已满");
            }
        }

        Registration registration = new Registration();
        registration.setUserId(user.getId());
        registration.setActivityId(activityId);
        registration.setStatus("registered");
        registrationService.save(registration);

        notifyAdminsNewRegistration(user, activity);
        return Result.ok();
    }

    private void notifyAdminsNewRegistration(LoginUser student, Activity activity) {
        List<User> admins = userService.list(Wrappers.lambdaQuery(User.class)
                .eq(User::getRole, "admin"));
        if (admins == null || admins.isEmpty()) {
            return;
        }
        List<Integer> adminIds = admins.stream().map(User::getId).toList();
        String name = student.getRealName();
        if (name == null || name.trim().isEmpty()) {
            name = student.getUsername();
        }
        notificationService.sendBatch(adminIds, "新报名待审核",
                "学生「" + name + "」报名了活动「" + activity.getTitle() + "」，请前往报名管理审核",
                "register", activity.getId());
    }

    @GetMapping("/my")
    public Result<List<Registration>> my(@RequestParam(required = false) String status) {
        LoginUser user = UserContext.get();
        if (user == null) {
            return Result.fail(401, "未登录");
        }
        LambdaQueryWrapper<Registration> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(Registration::getUserId, user.getId());
        if (status != null && !status.trim().isEmpty()) {
            wrapper.eq(Registration::getStatus, status.trim());
        }
        wrapper.orderByDesc(Registration::getRegisterTime);
        List<Registration> registrationList = registrationService.list(wrapper);

        if (!registrationList.isEmpty()) {
            List<Integer> activityIds = registrationList.stream()
                    .map(Registration::getActivityId).distinct().toList();
            Map<Integer, String> titleMap = new HashMap<>();
            for (Activity a : activityService.listByIds(activityIds)) {
                titleMap.put(a.getId(), a.getTitle());
            }
            for (Registration reg : registrationList) {
                reg.setActivityTitle(titleMap.get(reg.getActivityId()));
            }
        }
        return Result.ok(registrationList);
    }

    @PostMapping("/{id}/cancel")
    @Transactional(rollbackFor = Exception.class)
    public Result<Void> cancel(@PathVariable Integer id) {
        LoginUser currentUser = UserContext.get();
        if (currentUser == null) {
            return Result.fail(401, "未登录");
        }
        Registration registration = registrationService.getById(id);
        if (registration == null) {
            return Result.fail(404, "报名记录不存在");
        }
        if (!registration.getUserId().equals(currentUser.getId())) {
            return Result.fail(403, "无权操作他人的报名记录");
        }

        if ("approved".equals(registration.getStatus())) {
            Activity activity = lockActivity(registration.getActivityId());
            registration.setStatus("cancelled");
            registrationService.updateById(registration);
            syncCurrentParticipants(activity);
            return Result.ok();
        } else if ("registered".equals(registration.getStatus())) {
            registration.setStatus("cancelled");
            registrationService.updateById(registration);
            return Result.ok();
        } else {
            return Result.fail(400, "当前状态无法取消");
        }
    }

    @RequireAdmin
    @PostMapping("/{id}/approve")
    @Transactional(rollbackFor = Exception.class)
    public Result<Void> approve(@PathVariable Integer id) {
        Registration registration = registrationService.getById(id);
        if (registration == null) {
            return Result.fail(404, "报名记录不存在");
        }
        if ("cancelled".equals(registration.getStatus())) {
            return Result.fail(400, "已取消的报名无法重新审核");
        }

        boolean alreadyApproved = "approved".equals(registration.getStatus());
        if (alreadyApproved) {
            return Result.ok();
        }
        Activity activity = lockActivity(registration.getActivityId());
        if (activity != null
                && activity.getMaxParticipants() != null && activity.getMaxParticipants() > 0) {
            int approvedCount = countByStatus(activity.getId(), "approved");
            if (approvedCount >= activity.getMaxParticipants()) {
                return Result.fail(400, "该活动报名名额已满，无法通过审核");
            }
        }

        registration.setStatus("approved");
        registrationService.updateById(registration);
        syncCurrentParticipants(activity);
        notificationService.send(registration.getUserId(), "报名审核通过",
                "您对「" + (activity != null ? activity.getTitle() : "活动") + "」的报名已通过审核",
                "approve", activity != null ? activity.getId() : null);
        return Result.ok();
    }

    @RequireAdmin
    @PostMapping("/{id}/reject")
    @Transactional(rollbackFor = Exception.class)
    public Result<Void> reject(@PathVariable Integer id,
                               @RequestParam(required = false) String remark) {
        if (remark != null && remark.trim().length() > 255) {
            return Result.fail(400, "拒绝原因不能超过255个字符");
        }
        Registration registration = registrationService.getById(id);
        if (registration == null) {
            return Result.fail(404, "报名记录不存在");
        }
        if ("cancelled".equals(registration.getStatus())) {
            return Result.fail(400, "已取消的报名无法重新审核");
        }
        if (registration.getCheckinTime() != null) {
            return Result.fail(400, "已签到的报名无法拒绝");
        }

        Activity activity = lockActivity(registration.getActivityId());
        registration.setStatus("rejected");
        registration.setRemark(remark == null ? "" : remark.trim());
        registrationService.updateById(registration);
        syncCurrentParticipants(activity);
        notificationService.send(registration.getUserId(), "报名审核未通过",
                "您对「" + (activity != null ? activity.getTitle() : "活动") + "」的报名被拒绝"
                        + (remark != null && !remark.trim().isEmpty() ? "，原因：" + remark.trim() : ""),
                "reject", activity != null ? activity.getId() : null);
        return Result.ok();
    }

    @RequireAdmin
    @PostMapping("/{id}/reaudit")
    @Transactional(rollbackFor = Exception.class)
    public Result<Void> reaudit(@PathVariable Integer id) {
        Registration registration = registrationService.getById(id);
        if (registration == null) {
            return Result.fail(404, "报名记录不存在");
        }
        if ("cancelled".equals(registration.getStatus()) || "registered".equals(registration.getStatus())) {
            return Result.fail(400, "当前状态无法重新审核");
        }
        if (registration.getCheckinTime() != null) {
            return Result.fail(400, "已签到的报名无法重新审核");
        }

        Activity activity = lockActivity(registration.getActivityId());
        registration.setStatus("registered");
        registration.setRemark("");
        registrationService.updateById(registration);
        syncCurrentParticipants(activity);
        return Result.ok();
    }

    @PostMapping("/checkin")
    @Transactional(rollbackFor = Exception.class)
    public Result<Void> checkin(@RequestParam String code) {
        LoginUser user = UserContext.get();
        if (user == null) {
            return Result.fail(401, "未登录");
        }
        String normalized = code == null ? "" : code.trim();
        if (normalized.isEmpty()) {
            return Result.fail(400, "请输入签到码");
        }
        List<Activity> matched = activityService.list(Wrappers.lambdaQuery(Activity.class)
                .eq(Activity::getCheckinCode, normalized));
        Activity activity = matched.isEmpty() ? null : matched.get(0);
        if (activity == null) {
            return Result.fail(404, "签到码无效，请核对后重新输入");
        }
        if (!"ongoing".equals(activity.getStatus())) {
            return Result.fail(400, "活动未在进行中，无法签到");
        }
        Registration registration = registrationService.list(Wrappers.lambdaQuery(Registration.class)
                        .eq(Registration::getUserId, user.getId())
                        .eq(Registration::getActivityId, activity.getId())
                        .orderByDesc(Registration::getId))
                .stream()
                .filter(r -> "approved".equals(r.getStatus()))
                .findFirst()
                .orElse(null);
        if (registration == null) {
            return Result.fail(400, "仅审核通过的报名可以签到（待审核/被拒绝/已取消均不可）");
        }
        if (registration.getCheckinTime() != null) {
            return Result.fail(400, "您已签到，无需重复操作");
        }
        Registration update = new Registration();
        update.setId(registration.getId());
        update.setCheckinTime(new Date());
        // 条件更新兜底并发重复提交：仅当签到时间仍为空时才写入
        boolean written = registrationService.update(update, Wrappers.lambdaUpdate(Registration.class)
                .eq(Registration::getId, registration.getId())
                .isNull(Registration::getCheckinTime));
        if (!written) {
            return Result.fail(400, "您已签到，无需重复操作");
        }
        return Result.ok();
    }

    /** 列表与导出共用的查询条件构建：活动 / 状态 / 关键词 + 按报名时间倒序 */
    private LambdaQueryWrapper<Registration> buildListWrapper(Integer activityId, String status, String keyword) {
        LambdaQueryWrapper<Registration> wrapper = Wrappers.lambdaQuery();
        if (activityId != null) {
            wrapper.eq(Registration::getActivityId, activityId);
        }
        if (status != null && !status.trim().isEmpty()) {
            wrapper.eq(Registration::getStatus, status.trim());
        }
        // 关键词搜索：跨表匹配用户名 / 真实姓名 / 活动标题（先查出命中的活动与用户 id，再用 IN 过滤，避免 SQL 注入）
        if (keyword != null && !keyword.trim().isEmpty()) {
            String kw = escapeLike(keyword.trim());
            List<Integer> matchedActivityIds = activityService.list(Wrappers.lambdaQuery(Activity.class)
                            .like(Activity::getTitle, kw).select(Activity::getId))
                    .stream().map(Activity::getId).toList();
            List<Integer> matchedUserIds = userService.list(Wrappers.lambdaQuery(User.class)
                            .like(User::getUsername, kw).or().like(User::getRealName, kw).select(User::getId))
                    .stream().map(User::getId).toList();
            boolean hasActivity = !matchedActivityIds.isEmpty();
            boolean hasUser = !matchedUserIds.isEmpty();
            if (!hasActivity && !hasUser) {
                // 没有任何匹配，强制返回空结果
                wrapper.eq(Registration::getId, -1);
            } else {
                wrapper.and(w -> {
                    if (hasActivity) {
                        w.in(Registration::getActivityId, matchedActivityIds);
                    }
                    if (hasUser) {
                        if (hasActivity) {
                            w.or();
                        }
                        w.in(Registration::getUserId, matchedUserIds);
                    }
                });
            }
        }
        wrapper.orderByDesc(Registration::getRegisterTime);
        return wrapper;
    }

    /** 填充用户名 / 姓名 / 手机号 / 活动标题（列表与导出共用） */
    private void enrichRegistrations(List<Registration> registrationList) {
        if (registrationList == null || registrationList.isEmpty()) {
            return;
        }
        List<Integer> userIds = registrationList.stream()
                .map(Registration::getUserId).distinct().toList();
        List<Integer> activityIds = registrationList.stream()
                .map(Registration::getActivityId).distinct().toList();
        Map<Integer, User> userMap = new HashMap<>();
        for (User u : userService.listByIds(userIds)) {
            userMap.put(u.getId(), u);
        }
        Map<Integer, String> titleMap = new HashMap<>();
        for (Activity a : activityService.listByIds(activityIds)) {
            titleMap.put(a.getId(), a.getTitle());
        }
        for (Registration reg : registrationList) {
            User u = userMap.get(reg.getUserId());
            if (u != null) {
                reg.setUsername(u.getUsername());
                reg.setRealName(u.getRealName());
                reg.setPhone(u.getPhone());
            }
            String t = titleMap.get(reg.getActivityId());
            reg.setActivityTitle(t != null ? t : "（活动已删除）");
        }
    }

    @RequireAdmin
    @GetMapping
    public Result<Map<String, Object>> list(@RequestParam(required = false) Integer activityId,
                                            @RequestParam(required = false) String status,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(name = "page", defaultValue = "1") int page) {
        LambdaQueryWrapper<Registration> wrapper = buildListWrapper(activityId, status, keyword);

        if (page < 1) {
            page = 1;
        }
        Page<Registration> pageResult = registrationService.page(new Page<>(page, PAGE_SIZE), wrapper);
        if (pageResult.getPages() > 0 && page > pageResult.getPages()) {
            page = (int) pageResult.getPages();
            pageResult = registrationService.page(new Page<>(page, PAGE_SIZE), wrapper);
        }
        List<Registration> registrationList = pageResult.getRecords();
        enrichRegistrations(registrationList);

        List<Activity> activityList = activityService.list(
                Wrappers.lambdaQuery(Activity.class).orderByDesc(Activity::getId));

        int totalPages = (int) pageResult.getPages();
        int currentPage = (int) pageResult.getCurrent();
        Map<String, Object> data = new HashMap<>();
        data.put("list", registrationList);
        data.put("activities", activityList);
        data.put("total", pageResult.getTotal());
        data.put("currentPage", currentPage);
        data.put("totalPages", totalPages);
        data.put("pageSize", PAGE_SIZE);
        data.put("pageStart", Math.max(1, currentPage - 2));
        data.put("pageEnd", Math.min(totalPages, currentPage + 2));
        data.put("activityId", activityId);
        data.put("status", status);
        data.put("keyword", keyword);
        // 签到统计：已通过人数与已签到人数（供管理端展示签到率）
        if (activityId != null) {
            data.put("approvedCount", countByStatus(activityId, "approved"));
            data.put("checkedCount", registrationService.count(Wrappers.lambdaQuery(Registration.class)
                    .eq(Registration::getActivityId, activityId)
                    .isNotNull(Registration::getCheckinTime)));
        }
        return Result.ok(data);
    }

    /** 导出当前筛选条件下的全部报名名单为 Excel（不分页，与列表筛选项保持一致） */
    @RequireAdmin
    @GetMapping("/export")
    public void export(@RequestParam(required = false) Integer activityId,
                       @RequestParam(required = false) String status,
                       @RequestParam(required = false) String keyword,
                       HttpServletResponse response) throws IOException {
        List<Registration> list = registrationService.list(buildListWrapper(activityId, status, keyword));
        enrichRegistrations(list);

        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm");
        Map<String, String> statusLabel = Map.of(
                "registered", "待审核",
                "approved", "已通过",
                "rejected", "已拒绝",
                "cancelled", "已取消");

        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("报名名单");
            Row head = sheet.createRow(0);
            String[] cols = {"报名ID", "用户名", "姓名", "手机号", "活动名称", "报名时间", "状态", "签到时间", "备注"};
            for (int i = 0; i < cols.length; i++) {
                head.createCell(i).setCellValue(cols[i]);
            }
            int rowIdx = 1;
            for (Registration reg : list) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(reg.getId() == null ? "" : String.valueOf(reg.getId()));
                row.createCell(1).setCellValue(nullToEmpty(reg.getUsername()));
                row.createCell(2).setCellValue(nullToEmpty(reg.getRealName()));
                row.createCell(3).setCellValue(nullToEmpty(reg.getPhone()));
                row.createCell(4).setCellValue(nullToEmpty(reg.getActivityTitle()));
                row.createCell(5).setCellValue(reg.getRegisterTime() == null ? "" : sdf.format(reg.getRegisterTime()));
                String st = reg.getStatus();
                row.createCell(6).setCellValue(statusLabel.getOrDefault(st, nullToEmpty(st)));
                row.createCell(7).setCellValue(reg.getCheckinTime() == null ? "" : sdf.format(reg.getCheckinTime()));
                row.createCell(8).setCellValue(nullToEmpty(reg.getRemark()));
            }
            // 手动设定列宽：autoSizeColumn 对 CJK 字符宽度计算偏窄，会导致中文列显示不全
            int[] colWidths = {10, 16, 12, 16, 32, 20, 10, 20, 32};
            for (int i = 0; i < cols.length; i++) {
                sheet.setColumnWidth(i, colWidths[i] * 256);
            }
            String fileName = "报名名单_" + System.currentTimeMillis() + ".xlsx";
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setHeader("Content-Disposition",
                    "attachment; filename*=UTF-8''" + URLEncoder.encode(fileName, StandardCharsets.UTF_8));
            wb.write(response.getOutputStream());
            response.flushBuffer();
        }
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}