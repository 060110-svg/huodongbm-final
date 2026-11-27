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
import com.stu.huodongbm.service.ActivityService;
import com.stu.huodongbm.service.NotificationService;
import com.stu.huodongbm.service.RegistrationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/activities")
public class ApiActivityController {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(ApiActivityController.class);

    @Autowired
    private ActivityService activityService;

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private NotificationService notificationService;

    private static final String UPLOAD_DIR = System.getProperty("user.dir") + "/uploads/";
    private static final List<String> ALLOWED_EXT = List.of("jpg", "jpeg", "png", "gif", "webp");
    private static final int PAGE_SIZE = 9;

    private static String escapeLike(String kw) {
        return kw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /** 签到码仅管理员可见：学生端列表/详情接口一律抹掉，防止远程代签 */
    private void maskCheckinCode(List<Activity> activities) {
        LoginUser user = UserContext.get();
        if (user != null && user.isAdmin()) {
            return;
        }
        for (Activity a : activities) {
            a.setCheckinCode(null);
        }
    }

    private String handleCoverUpload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return null;
        }
        String originalName = file.getOriginalFilename();
        String ext = originalName == null ? ""
                : originalName.substring(originalName.lastIndexOf('.') + 1).toLowerCase();
        if (!ALLOWED_EXT.contains(ext)) {
            throw new IllegalArgumentException("封面图仅支持 JPG / JPEG / PNG / GIF / WEBP 格式");
        }
        if (file.getSize() > 10 * 1024 * 1024) {
            throw new IllegalArgumentException("封面图大小不能超过 10MB");
        }
        String fileName = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        File dir = new File(UPLOAD_DIR);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        File dest = new File(dir, fileName);
        try {
            file.transferTo(dest);
            return "/uploads/" + fileName;
        } catch (IOException e) {
            throw new IllegalArgumentException("封面图保存失败，请稍后重试");
        }
    }

    private void normalizeCategory(Activity activity) {
        if (activity.getCategory() != null) {
            String trimmed = activity.getCategory().trim();
            activity.setCategory(trimmed.isEmpty() ? null : trimmed);
        }
    }

    private String validate(Activity activity) {
        if (activity.getTitle() == null || activity.getTitle().trim().isEmpty()) {
            return "活动标题不能为空";
        }
        if (activity.getTitle().trim().length() > 100) {
            return "活动标题不能超过100个字符";
        }
        if (activity.getLocation() != null && activity.getLocation().trim().length() > 100) {
            return "活动地点不能超过100个字符";
        }
        if (activity.getCategory() != null && activity.getCategory().trim().length() > 20) {
            return "活动分类不能超过20个字符";
        }
        if (activity.getStartTime() == null || activity.getEndTime() == null) {
            return "开始时间和结束时间不能为空";
        }
        if (!activity.getEndTime().after(activity.getStartTime())) {
            return "结束时间必须晚于开始时间";
        }
        if (activity.getDeadline() != null && !activity.getDeadline().before(activity.getStartTime())) {
            return "报名截止时间必须早于开始时间";
        }
        return null;
    }

    @GetMapping
    public Result<Map<String, Object>> list(@RequestParam(required = false) String title,
                                            @RequestParam(required = false) String status,
                                            @RequestParam(required = false) String category,
                                            @RequestParam(name = "page", defaultValue = "1") int page) {
        LambdaQueryWrapper<Activity> wrapper = Wrappers.lambdaQuery();
        if (title != null && !title.trim().isEmpty()) {
            wrapper.like(Activity::getTitle, escapeLike(title.trim()));
        }
        if (status != null && !status.trim().isEmpty()) {
            wrapper.eq(Activity::getStatus, status.trim());
        }
        if (category != null && !category.trim().isEmpty()) {
            wrapper.eq(Activity::getCategory, category.trim());
        }
        wrapper.orderByDesc(Activity::getCreateTime).orderByDesc(Activity::getId);

        if (page < 1) {
            page = 1;
        }
        Page<Activity> pageResult = activityService.page(new Page<>(page, PAGE_SIZE), wrapper);
        if (pageResult.getPages() > 0 && page > pageResult.getPages()) {
            page = (int) pageResult.getPages();
            pageResult = activityService.page(new Page<>(page, PAGE_SIZE), wrapper);
        }

        List<Activity> activityList = pageResult.getRecords();
        activityService.fillRegisteredCount(activityList);
        maskCheckinCode(activityList);

        int totalPages = (int) pageResult.getPages();
        int currentPage = (int) pageResult.getCurrent();
        Map<String, Object> data = new HashMap<>();
        data.put("list", activityList);
        data.put("total", pageResult.getTotal());
        data.put("currentPage", currentPage);
        data.put("totalPages", totalPages);
        data.put("pageSize", PAGE_SIZE);
        data.put("pageStart", Math.max(1, currentPage - 2));
        data.put("pageEnd", Math.min(totalPages, currentPage + 2));
        data.put("title", title);
        data.put("status", status);
        data.put("category", category);
        return Result.ok(data);
    }

    @GetMapping("/{id}")
    public Result<Activity> detail(@PathVariable Integer id) {
        Activity activity = id != null ? activityService.getById(id) : null;
        if (activity == null) {
            return Result.fail(404, "活动不存在或已被删除");
        }
        activityService.fillRegisteredCount(List.of(activity));
        maskCheckinCode(List.of(activity));
        return Result.ok(activity);
    }

    @RequireAdmin
    @PostMapping("/{id}/checkin-code")
    public Result<String> generateCheckinCode(@PathVariable Integer id) {
        Activity activity = activityService.getById(id);
        if (activity == null) {
            return Result.fail(404, "活动不存在或已被删除");
        }
        if ("ended".equals(activity.getStatus()) || "offline".equals(activity.getStatus())) {
            return Result.fail(400, "已结束或已下线的活动不能生成签到码");
        }
        // 循环生成直到唯一，避免两个活动签到码重复导致签到接口 getOne 匹配多条而 500
        String code;
        do {
            code = String.format("%06d", java.util.concurrent.ThreadLocalRandom.current().nextInt(1_000_000));
        } while (activityService.count(Wrappers.lambdaQuery(Activity.class)
                .eq(Activity::getCheckinCode, code)) > 0);
        activity.setCheckinCode(code);
        activityService.updateById(activity);
        return Result.ok(code);
    }

    @RequireAdmin
    @PostMapping
    public Result<Activity> save(Activity activity,
                                 @RequestParam(value = "coverFile", required = false) MultipartFile coverFile) {
        normalizeCategory(activity);
        String err = validate(activity);
        if (err != null) {
            return Result.fail(400, err);
        }
        if (activity.getStatus() == null) {
            activity.setStatus("published");
        }
        if (activity.getCurrentParticipants() == null) {
            activity.setCurrentParticipants(0);
        }
        try {
            String coverPath = handleCoverUpload(coverFile);
            if (coverPath != null) {
                activity.setCoverImage(coverPath);
            }
        } catch (IllegalArgumentException e) {
            return Result.fail(400, e.getMessage());
        }
        activityService.save(activity);
        return Result.ok(activity);
    }

    @RequireAdmin
    @PutMapping("/{id}")
    public Result<Activity> update(@PathVariable Integer id, Activity activity,
                                   @RequestParam(value = "coverFile", required = false) MultipartFile coverFile,
                                   @RequestParam(value = "clearCover", required = false) Boolean clearCover) {
        Activity existing = activityService.getById(id);
        if (existing == null) {
            return Result.fail(404, "活动不存在或已被删除");
        }
        activity.setId(id);
        normalizeCategory(activity);
        String err = validate(activity);
        if (err != null) {
            return Result.fail(400, err);
        }
        try {
            String coverPath = handleCoverUpload(coverFile);
            if (coverPath != null) {
                activity.setCoverImage(coverPath);
            }
        } catch (IllegalArgumentException e) {
            return Result.fail(400, e.getMessage());
        }
        boolean hasNewCover = activity.getCoverImage() != null;
        com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<Activity> uw = Wrappers.lambdaUpdate(Activity.class)
                .eq(Activity::getId, id)
                .set(activity.getDeadline() == null, Activity::getDeadline, null);
        // 仅当没有上传新封面时，clearCover 才把封面置空（避免新图被覆盖）
        if (Boolean.TRUE.equals(clearCover) && !hasNewCover) {
            uw.set(Activity::getCoverImage, null);
        }
        activityService.update(activity, uw);
        // 状态变为下线时，通知所有待审核/已通过的报名者
        if (!"offline".equals(existing.getStatus()) && "offline".equals(activity.getStatus())) {
            List<Integer> userIds = registrationService.list(Wrappers.lambdaQuery(Registration.class)
                            .eq(Registration::getActivityId, id)
                            .in(Registration::getStatus, "registered", "approved"))
                    .stream().map(Registration::getUserId).toList();
            notificationService.sendBatch(userIds, "活动已下线",
                    "您报名的「" + existing.getTitle() + "」已被管理员下线", "offline", id);
        }
        return Result.ok(activityService.getById(id));
    }

    @RequireAdmin
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Integer id) {
        Activity activity = activityService.getById(id);
        activityService.removeById(id);
        // 报名记录由外键级联删除；封面文件无级联机制，需手动清理，避免 uploads/ 留下孤儿文件
        if (activity != null && activity.getCoverImage() != null
                && activity.getCoverImage().startsWith("/uploads/")) {
            File cover = new File(UPLOAD_DIR, activity.getCoverImage().substring("/uploads/".length()));
            if (cover.exists() && !cover.delete()) {
                log.warn("封面文件删除失败: {}", cover.getAbsolutePath());
            }
        }
        return Result.ok();
    }
}