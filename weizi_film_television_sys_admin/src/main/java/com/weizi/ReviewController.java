package com.weizi;

import cn.hutool.core.util.ObjectUtil;
import com.weizi.common.domain.dto.dataParam.ReviewActionParam;
import com.weizi.common.domain.dto.dataParam.ReviewSubmitParam;
import com.weizi.common.domain.dto.dataParam.ReviewBatchActionParam;
import com.weizi.common.domain.dto.dataParam.ReviewBatchSubmitParam;
import com.weizi.common.domain.dto.dataParam.ReviewRemindParam;
import com.weizi.common.domain.vo.LoginAdminVO;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.ReviewService;
import com.weizi.common.utils.security.WeiZiSecurityUtil;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("admin/review")
public class ReviewController {
    private static final String REVIEW_PERM = "admin:review:approve";

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @PostMapping("submit")
    public WeiZiResult submit(@RequestBody ReviewSubmitParam param) {
        return reviewService.submitReview(param);
    }

    @PostMapping("submit/batch")
    public WeiZiResult submitBatch(@RequestBody ReviewBatchSubmitParam param) {
        return reviewService.submitReviewBatch(param);
    }

    @PostMapping("approve")
    public WeiZiResult approve(@RequestBody ReviewActionParam param) {
        if (!hasReviewPerm()) {
            return WeiZiResult.error("暂无审核权限");
        }
        if (ObjectUtil.isNull(param) || ObjectUtil.isNull(param.getReviewId())) {
            return WeiZiResult.error("reviewId不可为空");
        }
        return reviewService.approveReview(param);
    }

    @PostMapping("approve/batch")
    public WeiZiResult approveBatch(@RequestBody ReviewBatchActionParam param) {
        if (!hasReviewPerm()) {
            return WeiZiResult.error("暂无审核权限");
        }
        return reviewService.approveReviewBatch(param);
    }

    @PostMapping("reject")
    public WeiZiResult reject(@RequestBody ReviewActionParam param) {
        if (!hasReviewPerm()) {
            return WeiZiResult.error("暂无审核权限");
        }
        if (ObjectUtil.isNull(param) || ObjectUtil.isNull(param.getReviewId())) {
            return WeiZiResult.error("reviewId不可为空");
        }
        return reviewService.rejectReview(param);
    }

    @PostMapping("reject/batch")
    public WeiZiResult rejectBatch(@RequestBody ReviewBatchActionParam param) {
        if (!hasReviewPerm()) {
            return WeiZiResult.error("暂无审核权限");
        }
        return reviewService.rejectReviewBatch(param);
    }

    @PostMapping("remind")
    public WeiZiResult remind(@RequestBody ReviewRemindParam param) {
        return reviewService.remindReview(param);
    }

    @GetMapping("pending/list")
    public WeiZiResult pendingList(@RequestParam(value = "targetType", required = false) String targetType,
                                   @RequestParam(value = "pageNum", defaultValue = "1") Long pageNum,
                                   @RequestParam(value = "pageSize", defaultValue = "10") Long pageSize) {
        return WeiZiResult.success(reviewService.pagePending(targetType, pageNum, pageSize));
    }

    @GetMapping("detail")
    public WeiZiResult detail(@RequestParam("reviewId") Long reviewId) {
        if (ObjectUtil.isNull(reviewId)) {
            return WeiZiResult.error("reviewId不可为空");
        }
        return reviewService.detail(reviewId);
    }

    /**
     * 审核历史（含已通过/已驳回），支持按目标类型、状态、关键字、提交时间范围筛选。
     * 时间参数格式：yyyy-MM-dd HH:mm:ss
     */
    @GetMapping("history/list")
    public WeiZiResult historyList(@RequestParam(value = "targetType", required = false) String targetType,
                                   @RequestParam(value = "status", required = false) String status,
                                   @RequestParam(value = "keyword", required = false) String keyword,
                                   @RequestParam(value = "startTime", required = false) String startTime,
                                   @RequestParam(value = "endTime", required = false) String endTime,
                                   @RequestParam(value = "pageNum", defaultValue = "1") Long pageNum,
                                   @RequestParam(value = "pageSize", defaultValue = "10") Long pageSize) {
        return WeiZiResult.success(reviewService.pageHistory(
                targetType, status, keyword, parseTime(startTime), parseTime(endTime), pageNum, pageSize));
    }

    /** 审核统计：各状态数量、今日新增/处理、平均处理时长与平均催审次数 */
    @GetMapping("statistics")
    public WeiZiResult statistics(@RequestParam(value = "targetType", required = false) String targetType) {
        return reviewService.statistics(targetType);
    }

    /** 常用驳回原因，供管理端下拉快速选择，减少重复输入 */
    @GetMapping("reject-reasons")
    public WeiZiResult rejectReasons() {
        return WeiZiResult.success(DEFAULT_REJECT_REASONS);
    }

    private static final List<String> DEFAULT_REJECT_REASONS = List.of(
            "标题或简介含不规范表述，请规范后重新提交",
            "主海报不清晰或含水印，请替换为合规素材",
            "简介内容过少，请补充剧情介绍",
            "分类或标签选择不准确，请修正",
            "视频音画不同步或存在卡顿，请重新转码",
            "字幕缺失或时间轴错位，请修正后提交",
            "内容涉及版权风险，请补充授权材料",
            "信息填写不完整，请补全必填字段"
    );

    private LocalDateTime parseTime(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(text.trim(), java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        } catch (Exception e) {
            return null;
        }
    }

    private boolean hasReviewPerm() {
        LoginAdminVO loginAdmin = WeiZiSecurityUtil.getLoginAdmin();
        return loginAdmin.getAuthorities().stream().anyMatch(item -> REVIEW_PERM.equals(item.getAuthority()));
    }
}
