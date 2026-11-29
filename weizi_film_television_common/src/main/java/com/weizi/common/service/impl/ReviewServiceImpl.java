package com.weizi.common.service.impl;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.dao.DataAccessException;
import com.weizi.common.domain.dto.dataParam.AdminNotificationCreateParam;
import com.weizi.common.domain.dto.dataParam.ReviewActionParam;
import com.weizi.common.domain.dto.dataParam.ReviewBatchActionParam;
import com.weizi.common.domain.dto.dataParam.ReviewBatchSubmitParam;
import com.weizi.common.domain.dto.dataParam.ReviewRemindParam;
import com.weizi.common.domain.dto.dataParam.ReviewSubmitParam;
import com.weizi.common.domain.po.AdminPO;
import com.weizi.common.domain.po.ContentPO;
import com.weizi.common.domain.po.ReviewLogPO;
import com.weizi.common.domain.po.ReviewRemindLogPO;
import com.weizi.common.domain.po.ReviewSnapshotPO;
import com.weizi.common.domain.po.ReviewTaskPO;
import com.weizi.common.domain.po.ContentMediaPO;
import com.weizi.common.domain.po.SeriesEpisodePO;
import com.weizi.common.domain.vo.list.ReviewTaskVO;
import com.weizi.common.mapper.AdminMapper;
import com.weizi.common.mapper.ReviewLogMapper;
import com.weizi.common.mapper.ReviewRemindLogMapper;
import com.weizi.common.mapper.ReviewSnapshotMapper;
import com.weizi.common.mapper.ReviewTaskMapper;
import com.weizi.common.mapper.SeriesEpisodeMapper;
import com.weizi.common.response.WeiZiPageResult;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.AdminNotificationService;
import com.weizi.common.service.ContentMediaService;
import com.weizi.common.service.ContentService;
import com.weizi.common.service.ReviewService;
import com.weizi.common.utils.redis.AdminTreeService;
import com.weizi.common.utils.security.WeiZiSecurityUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ReviewServiceImpl implements ReviewService {
    private static final String REVIEW_APPROVE_PERM = "admin:review:approve";
    private static final String REVIEW_SCOPE_FULL = "FULL";
    private static final String REVIEW_SCOPE_DELTA = "DELTA";

    private final ReviewTaskMapper reviewTaskMapper;
    private final ReviewLogMapper reviewLogMapper;
    private final ReviewSnapshotMapper reviewSnapshotMapper;
    private final ReviewRemindLogMapper reviewRemindLogMapper;
    private final ContentService contentService;
    private final SeriesEpisodeMapper seriesEpisodeMapper;
    private final AdminTreeService adminTreeService;
    private final AdminMapper adminMapper;
    private final AdminNotificationService adminNotificationService;
    private final ContentMediaService contentMediaService;

    public ReviewServiceImpl(
            ReviewTaskMapper reviewTaskMapper,
            ReviewLogMapper reviewLogMapper,
            ReviewSnapshotMapper reviewSnapshotMapper,
            ReviewRemindLogMapper reviewRemindLogMapper,
            ContentService contentService,
            SeriesEpisodeMapper seriesEpisodeMapper,
            AdminTreeService adminTreeService,
            AdminMapper adminMapper,
            AdminNotificationService adminNotificationService,
            ContentMediaService contentMediaService
    ) {
        this.reviewTaskMapper = reviewTaskMapper;
        this.reviewLogMapper = reviewLogMapper;
        this.reviewSnapshotMapper = reviewSnapshotMapper;
        this.reviewRemindLogMapper = reviewRemindLogMapper;
        this.contentService = contentService;
        this.seriesEpisodeMapper = seriesEpisodeMapper;
        this.adminTreeService = adminTreeService;
        this.adminMapper = adminMapper;
        this.adminNotificationService = adminNotificationService;
        this.contentMediaService = contentMediaService;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WeiZiResult submitReview(ReviewSubmitParam param) {
        if (ObjectUtil.isNull(param) || StrUtil.isBlank(param.getTargetType()) || ObjectUtil.isNull(param.getTargetId())) {
            return WeiZiResult.error("审核参数不完整");
        }
        try {
            return submitSingle(param.getTargetType(), param.getTargetId(), param.getSubmitRemark(), param.getReviewScope());
        } catch (DataAccessException ex) {
            String msg = ex.getMessage();
            if (msg != null && msg.contains("review_scope")) {
                return WeiZiResult.error("数据库缺少review_scope字段，请先执行最新SQL增量脚本");
            }
            throw ex;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WeiZiResult submitReviewBatch(ReviewBatchSubmitParam param) {
        if (ObjectUtil.isNull(param) || StrUtil.isBlank(param.getTargetType())) {
            return WeiZiResult.error("批量审核参数不完整");
        }
        List<Long> targetIds = resolveBatchTargetIds(param);
        if (targetIds.isEmpty()) {
            return WeiZiResult.error("未找到可提交审核的目标");
        }
        try {
            int successCount = 0;
            int mergedCount = 0;
            List<Long> successReviewIds = new ArrayList<>();
            for (Long targetId : targetIds) {
                WeiZiResult result = submitSingle(param.getTargetType(), targetId, param.getSubmitRemark(), param.getReviewScope());
                if (!result.isSuccess()) {
                    continue;
                }
                successCount++;
                Object data = result.get(WeiZiResult.DATA_TAG);
                if (data instanceof Long id) {
                    successReviewIds.add(id);
                } else if (data instanceof Map<?, ?> map) {
                    Object reviewIdObj = map.get("reviewId");
                    if (reviewIdObj instanceof Long id) {
                        successReviewIds.add(id);
                    }
                    if (Boolean.TRUE.equals(map.get("merged"))) {
                        mergedCount++;
                    }
                }
            }
            return WeiZiResult.success("批量提交完成", Map.of(
                    "total", targetIds.size(),
                    "successCount", successCount,
                    "mergedCount", mergedCount,
                    "reviewIdList", successReviewIds
            ));
        } catch (DataAccessException ex) {
            String msg = ex.getMessage();
            if (msg != null && msg.contains("review_scope")) {
                return WeiZiResult.error("数据库缺少review_scope字段，请先执行最新SQL增量脚本");
            }
            throw ex;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WeiZiResult approveReview(ReviewActionParam param) {
        if (ObjectUtil.isNull(param) || ObjectUtil.isNull(param.getReviewId())) {
            return WeiZiResult.error("reviewId不可为空");
        }
        return handleReviewAction(param.getReviewId(), param.getReviewRemark(), true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WeiZiResult approveReviewBatch(ReviewBatchActionParam param) {
        return batchReviewAction(param, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WeiZiResult rejectReview(ReviewActionParam param) {
        if (ObjectUtil.isNull(param) || ObjectUtil.isNull(param.getReviewId())) {
            return WeiZiResult.error("reviewId不可为空");
        }
        // 驳回必须写明原因：否则提交者无从得知如何修改，审核流程会陷入“反复提交-反复驳回”
        WeiZiResult remarkCheck = validateRejectRemark(param.getReviewRemark());
        if (!remarkCheck.isSuccess()) {
            return remarkCheck;
        }
        return handleReviewAction(param.getReviewId(), param.getReviewRemark(), false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WeiZiResult rejectReviewBatch(ReviewBatchActionParam param) {
        if (ObjectUtil.isNull(param) || ObjectUtil.isEmpty(param.getReviewIdList())) {
            return WeiZiResult.error("reviewIdList不可为空");
        }
        WeiZiResult remarkCheck = validateRejectRemark(param.getReviewRemark());
        if (!remarkCheck.isSuccess()) {
            return remarkCheck;
        }
        return batchReviewAction(param, false);
    }

    /** 驳回原因校验：必填且长度合理 */
    private WeiZiResult validateRejectRemark(String remark) {
        if (StrUtil.isBlank(remark)) {
            return WeiZiResult.error("驳回原因不可为空，请说明需要修改的内容");
        }
        String trimmed = remark.trim();
        if (trimmed.length() < 2) {
            return WeiZiResult.error("驳回原因过短，请填写具体修改建议（至少2个字）");
        }
        if (trimmed.length() > 500) {
            return WeiZiResult.error("驳回原因过长，请控制在500字以内");
        }
        return WeiZiResult.success();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WeiZiResult remindReview(ReviewRemindParam param) {
        if (ObjectUtil.isNull(param) || ObjectUtil.isNull(param.getReviewId())) {
            return WeiZiResult.error("reviewId不可为空");
        }
        ReviewTaskPO task = reviewTaskMapper.selectById(param.getReviewId());
        if (ObjectUtil.isNull(task) || !"PENDING".equals(task.getStatus())) {
            return WeiZiResult.error("审核任务不存在或状态已变更");
        }
        LocalDateTime now = LocalDateTime.now();
        if (Duration.between(task.getCreateTime(), now).toHours() < 24) {
            return WeiZiResult.error("提交不足24小时，暂不可催审");
        }
        if (ObjectUtil.isNotNull(task.getLastRemindTime()) && Duration.between(task.getLastRemindTime(), now).toHours() < 24) {
            return WeiZiResult.error("24小时内已催审，请稍后再试");
        }
        if (reviewTaskMapper.increaseRemind(task.getReviewId(), now) <= 0) {
            return WeiZiResult.error("催审失败");
        }
        notifyReviewTargets(task, true, param.getRemindRemark());
        return WeiZiResult.success("催审已发送");
    }

    @Override
    public WeiZiPageResult<ReviewTaskVO> pagePending(String targetType, Long pageNum, Long pageSize) {
        Long offset = (pageNum - 1) * pageSize;
        int total = reviewTaskMapper.countPending(targetType);
        if (total == 0) {
            return new WeiZiPageResult<>(Collections.emptyList(), 0);
        }
        List<ReviewTaskVO> list = reviewTaskMapper.selectPendingPage(targetType, offset, pageSize);
        return new WeiZiPageResult<>(list, total);
    }

    @Override
    public WeiZiResult detail(Long reviewId) {
        ReviewTaskPO task = reviewTaskMapper.selectById(reviewId);
        if (ObjectUtil.isNull(task)) {
            return WeiZiResult.error("审核任务不存在");
        }
        List<ReviewLogPO> logs = reviewLogMapper.selectList(
                new QueryWrapper<ReviewLogPO>()
                        .eq("review_id", reviewId)
                        .orderByAsc("log_id")
        );
        List<ReviewSnapshotPO> snapshots = reviewSnapshotMapper.selectList(
                new QueryWrapper<ReviewSnapshotPO>()
                        .eq("review_id", reviewId)
                        .orderByAsc("snapshot_id")
        );
        Map<String, Object> diff = buildSnapshotDiff(snapshots);
        Map<String, Object> preview = buildPreviewData(task, snapshots);
        return WeiZiResult.success(Map.of(
                "task", task,
                "logs", buildLogVOList(logs),
                "snapshots", snapshots,
                "diff", diff,
                "preview", preview
        ));
    }

    @Override
    public WeiZiPageResult<ReviewTaskVO> pageHistory(String targetType, String status, String keyword,
                                                     LocalDateTime startTime, LocalDateTime endTime,
                                                     Long pageNum, Long pageSize) {
        long safePageNum = (pageNum == null || pageNum < 1) ? 1 : pageNum;
        long safePageSize = (pageSize == null || pageSize < 1) ? 10 : Math.min(pageSize, 200);
        Long offset = (safePageNum - 1) * safePageSize;
        String safeKeyword = StrUtil.isBlank(keyword) ? null : keyword.trim();

        int total = reviewTaskMapper.countHistory(targetType, status, safeKeyword, startTime, endTime);
        if (total == 0) {
            return new WeiZiPageResult<>(Collections.emptyList(), 0);
        }
        List<ReviewTaskVO> list = reviewTaskMapper.selectHistoryPage(
                targetType, status, safeKeyword, startTime, endTime, offset, safePageSize);
        return new WeiZiPageResult<>(list, total);
    }

    @Override
    public WeiZiResult statistics(String targetType) {
        Map<String, Object> result = new LinkedHashMap<>();

        // 各状态数量
        Map<String, Long> statusCount = new LinkedHashMap<>();
        for (String s : List.of("PENDING", "APPROVED", "REJECTED")) {
            statusCount.put(s, 0L);
        }
        List<Map<String, Object>> statusRows = reviewTaskMapper.countByStatus(targetType);
        if (ObjectUtil.isNotEmpty(statusRows)) {
            for (Map<String, Object> row : statusRows) {
                Object name = row.get("name");
                Object value = row.get("value");
                if (ObjectUtil.isNotNull(name)) {
                    statusCount.put(String.valueOf(name), value instanceof Number n ? n.longValue() : 0L);
                }
            }
        }
        result.put("statusCount", statusCount);
        result.put("pendingCount", statusCount.getOrDefault("PENDING", 0L));

        // 今日新增与今日处理
        Map<String, Object> today = reviewTaskMapper.countToday(targetType);
        result.put("todaySubmitted", toLong(today == null ? null : today.get("todaySubmitted")));
        result.put("todayReviewed", toLong(today == null ? null : today.get("todayReviewed")));

        // 效率：平均处理时长与平均催审次数
        Map<String, Object> eff = reviewTaskMapper.statEfficiency(targetType);
        result.put("reviewedCount", toLong(eff == null ? null : eff.get("reviewedCount")));
        result.put("avgHours", eff == null ? 0 : ObjectUtil.defaultIfNull(eff.get("avgHours"), 0));
        result.put("avgRemindCount", eff == null ? 0 : ObjectUtil.defaultIfNull(eff.get("avgRemindCount"), 0));

        return WeiZiResult.success(result);
    }

    private Long toLong(Object value) {
        if (value instanceof Number n) {
            return n.longValue();
        }
        return 0L;
    }

    /** 审核日志补充操作人姓名（当前只有 operatorAdminId，界面无法直接识别） */
    private List<Map<String, Object>> buildLogVOList(List<ReviewLogPO> logs) {
        if (ObjectUtil.isEmpty(logs)) {
            return Collections.emptyList();
        }
        // 收集需要查询的 adminId，避免逐条查库
        List<Long> adminIds = logs.stream()
                .map(ReviewLogPO::getOperatorAdminId)
                .filter(ObjectUtil::isNotNull)
                .distinct()
                .collect(Collectors.toList());
        Map<Long, String> nameMap = new LinkedHashMap<>();
        if (ObjectUtil.isNotEmpty(adminIds)) {
            List<AdminPO> admins = adminMapper.selectBatchIds(adminIds);
            if (ObjectUtil.isNotEmpty(admins)) {
                for (AdminPO admin : admins) {
                    nameMap.put(admin.getAdminId(),
                            StrUtil.isNotBlank(admin.getNickname()) ? admin.getNickname() : admin.getUsername());
                }
            }
        }
        List<Map<String, Object>> result = new ArrayList<>(logs.size());
        for (ReviewLogPO log : logs) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("logId", log.getLogId());
            item.put("action", log.getAction());
            item.put("operatorAdminId", log.getOperatorAdminId());
            item.put("operatorName", nameMap.getOrDefault(log.getOperatorAdminId(), "-"));
            item.put("actionRemark", log.getActionRemark());
            item.put("createTime", log.getCreateTime());
            result.add(item);
        }
        return result;
    }

    private Map<String, Object> buildPreviewData(ReviewTaskPO task, List<ReviewSnapshotPO> snapshots) {
        Object source = null;
        if (ObjectUtil.isNotEmpty(snapshots)) {
            ReviewSnapshotPO latest = snapshots.get(snapshots.size() - 1);
            if (StrUtil.isNotBlank(latest.getSnapshotData())) {
                source = JSON.parseObject(latest.getSnapshotData(), Map.class);
            }
        }
        if (source == null) {
            if ("CONTENT".equals(task.getTargetType())) {
                source = contentService.getContentById(task.getTargetId());
            } else if ("EPISODE".equals(task.getTargetType())) {
                source = contentService.getEpisodeById(task.getTargetId());
            }
        }
        if (!(source instanceof Map<?, ?> dataMap)) {
            return Collections.emptyMap();
        }
        return Map.of(
                "title", ObjectUtil.defaultIfNull(dataMap.get("title"), ""),
                "originalTitle", ObjectUtil.defaultIfNull(dataMap.get("originalTitle"), ""),
                "description", ObjectUtil.defaultIfNull(dataMap.get("description"), ""),
                "mainPosterUrl", ObjectUtil.defaultIfNull(dataMap.get("mainPosterUrl"), ""),
                "trailerUrl", ObjectUtil.defaultIfNull(dataMap.get("trailerUrl"), ""),
                "posterGalleryJson", ObjectUtil.defaultIfNull(dataMap.get("posterGalleryJson"), ""),
                "releaseDate", ObjectUtil.defaultIfNull(dataMap.get("releaseDate"), ""),
                "releaseYear", ObjectUtil.defaultIfNull(dataMap.get("releaseYear"), ""),
                "expectedOnlineTime", ObjectUtil.defaultIfNull(dataMap.get("expectedOnlineTime"), "")
        );
    }

    private WeiZiResult submitSingle(String targetType, Long targetId, String submitRemark, String requestedScope) {
        WeiZiResult submitPermCheck = validateSubmitterPerm(targetType, targetId);
        if (!submitPermCheck.isSuccess()) {
            return submitPermCheck;
        }
        WeiZiResult bindingCheck = validateVideoBinding(targetType, targetId);
        if (!bindingCheck.isSuccess()) {
            return bindingCheck;
        }
        String reviewScope = resolveReviewScope(targetType, targetId, requestedScope);
        ReviewTaskPO pending = reviewTaskMapper.selectPendingByTarget(targetType, targetId);
        if (ObjectUtil.isNotNull(pending)) {
            return mergePendingTask(pending, submitRemark, reviewScope, targetType, targetId);
        }

        ReviewTaskPO po = new ReviewTaskPO();
        po.setTargetType(targetType);
        po.setTargetId(targetId);
        po.setSubmitterAdminId(WeiZiSecurityUtil.getAdminId());
        po.setSubmitRemark(submitRemark);
        po.setReviewScope(reviewScope);
        po.setStatus("PENDING");
        po.setRemindCount(0);

        if (reviewTaskMapper.insert(po) <= 0) {
            return WeiZiResult.error("提交审核失败");
        }

        // 增量审核不改变当前已上线内容状态，仅记录审核任务
        if (REVIEW_SCOPE_FULL.equals(reviewScope)) {
            if ("CONTENT".equals(targetType)) {
                contentService.markContentReviewStatus(targetId, "PENDING_REVIEW", "PENDING");
            } else if ("EPISODE".equals(targetType)) {
                contentService.markEpisodeReviewStatus(targetId, "PENDING_REVIEW", "PENDING");
            }
        }

        insertReviewLog(po.getReviewId(), "SUBMIT", WeiZiSecurityUtil.getAdminId(), submitRemark);
        insertSnapshot(po.getReviewId(), "SUBMIT", po.getTargetType(), po.getTargetId(), WeiZiSecurityUtil.getAdminId());
        notifyReviewTargets(po, false, null);
        return WeiZiResult.success("提交审核成功", Map.of(
                "reviewId", po.getReviewId(),
                "reviewScope", reviewScope,
                "merged", false
        ));
    }

    private WeiZiResult batchReviewAction(ReviewBatchActionParam param, boolean approved) {
        if (ObjectUtil.isNull(param) || ObjectUtil.isEmpty(param.getReviewIdList())) {
            return WeiZiResult.error("reviewIdList不可为空");
        }
        List<Long> reviewIds = param.getReviewIdList().stream()
                .filter(ObjectUtil::isNotNull)
                .distinct()
                .collect(Collectors.toList());
        if (reviewIds.isEmpty()) {
            return WeiZiResult.error("reviewIdList不可为空");
        }

        List<ReviewTaskPO> taskList = reviewTaskMapper.selectPendingByIds(reviewIds);
        int successCount = 0;
        int failCount = 0;
        List<Long> deniedReviewIds = new ArrayList<>();
        for (ReviewTaskPO task : taskList) {
            if (!canReview(task)) {
                failCount++;
                deniedReviewIds.add(task.getReviewId());
                continue;
            }
            if (doReview(task, param.getReviewRemark(), approved)) {
                successCount++;
            } else {
                failCount++;
            }
        }
        return WeiZiResult.success(approved ? "批量审核通过完成" : "批量审核驳回完成", Map.of(
                "total", reviewIds.size(),
                "successCount", successCount,
                "failCount", failCount,
                "deniedReviewIds", deniedReviewIds
        ));
    }

    private WeiZiResult handleReviewAction(Long reviewId, String reviewRemark, boolean approved) {
        ReviewTaskPO task = reviewTaskMapper.selectById(reviewId);
        if (ObjectUtil.isNull(task) || !"PENDING".equals(task.getStatus())) {
            return WeiZiResult.error("审核任务不存在或状态已变更");
        }
        if (!canReview(task)) {
            return WeiZiResult.error("仅提交者上级链路或超级管理员可审核");
        }
        boolean ok = doReview(task, reviewRemark, approved);
        if (!ok) {
            return WeiZiResult.error(approved ? "审核通过失败" : "审核驳回失败");
        }
        return WeiZiResult.success(approved ? "审核通过" : "审核已驳回");
    }

    private boolean doReview(ReviewTaskPO task, String reviewRemark, boolean approved) {
        String status = approved ? "APPROVED" : "REJECTED";
        task.setStatus(status);
        task.setReviewerAdminId(WeiZiSecurityUtil.getAdminId());
        task.setReviewTime(LocalDateTime.now());
        task.setReviewRemark(reviewRemark);
        if (reviewTaskMapper.updateById(task) <= 0) {
            return false;
        }

        // FULL 审核才影响发布状态；DELTA 审核只记录审核结果，不影响已上线内容
        if (REVIEW_SCOPE_FULL.equals(task.getReviewScope())) {
            if ("CONTENT".equals(task.getTargetType())) {
                contentService.markContentReviewStatus(task.getTargetId(), status, status);
            } else if ("EPISODE".equals(task.getTargetType())) {
                contentService.markEpisodeReviewStatus(task.getTargetId(), status, status);
            }
        }

        insertReviewLog(task.getReviewId(), approved ? "APPROVE" : "REJECT", WeiZiSecurityUtil.getAdminId(), reviewRemark);
        insertSnapshot(task.getReviewId(), "REVIEW", task.getTargetType(), task.getTargetId(), WeiZiSecurityUtil.getAdminId());
        return true;
    }

    private boolean canReview(ReviewTaskPO task) {
        Long currentAdminId = WeiZiSecurityUtil.getAdminId();
        if (WeiZiSecurityUtil.isSuperAdmin()) {
            return true;
        }
        if (!hasApprovePerm(currentAdminId)) {
            return false;
        }
        return adminTreeService.isInMyBranch(currentAdminId, task.getSubmitterAdminId());
    }

    private List<Long> resolveBatchTargetIds(ReviewBatchSubmitParam param) {
        if (ObjectUtil.isNotEmpty(param.getTargetIdList())) {
            return param.getTargetIdList().stream()
                    .filter(ObjectUtil::isNotNull)
                    .distinct()
                    .collect(Collectors.toList());
        }
        if ("EPISODE".equals(param.getTargetType()) && ObjectUtil.isNotNull(param.getContentId())) {
            return seriesEpisodeMapper.selectEpisodeIdsByScope(param.getContentId(), param.getSeasonId());
        }
        return Collections.emptyList();
    }

    private void notifyReviewTargets(ReviewTaskPO task, boolean remind, String remindRemark) {
        List<Long> targetAdminIds = resolveTargetApprovers(task.getSubmitterAdminId());
        if (targetAdminIds.isEmpty()) {
            return;
        }
        Long operatorAdminId = WeiZiSecurityUtil.getAdminId();
        for (Long targetAdminId : targetAdminIds) {
            AdminNotificationCreateParam param = new AdminNotificationCreateParam();
            param.setTitle(remind ? "审核催办提醒" : "新的审核任务");
            param.setContent(remind
                    ? "审核任务#" + task.getReviewId() + " 已被催办，请尽快处理"
                    : "收到新的审核任务#" + task.getReviewId() + "，请及时处理");
            param.setLevel(remind ? "WARNING" : "INFO");
            param.setEventType(remind ? "REVIEW_REMIND" : "REVIEW_SUBMIT");
            param.setAudienceScope("SELF");
            param.setTargetAdminId(targetAdminId);
            param.setTargetPath("EPISODE".equals(task.getTargetType()) ? "/media/series/review" : "/media/movie/review");
            param.setTargetQuery("reviewId=" + task.getReviewId());
            param.setRelatedType("REVIEW");
            param.setRelatedId(String.valueOf(task.getReviewId()));
            adminNotificationService.create(param, operatorAdminId);

            if (remind) {
                ReviewRemindLogPO remindLogPO = new ReviewRemindLogPO();
                remindLogPO.setReviewId(task.getReviewId());
                remindLogPO.setFromAdminId(operatorAdminId);
                remindLogPO.setToAdminId(targetAdminId);
                remindLogPO.setRemindRemark(remindRemark);
                reviewRemindLogMapper.insert(remindLogPO);
                insertReviewLog(task.getReviewId(), "REMIND", operatorAdminId, remindRemark);
            }
        }
    }

    private List<Long> resolveTargetApprovers(Long submitterAdminId) {
        LinkedHashSet<Long> targetAdminSet = new LinkedHashSet<>();
        if (hasApprovePerm(submitterAdminId)) {
            targetAdminSet.add(submitterAdminId);
        } else {
            Long cursor = submitterAdminId;
            int depth = 0;
            while (ObjectUtil.isNotNull(cursor) && cursor > 0 && depth < 32) {
                cursor = adminMapper.selectParentAdminId(cursor);
                if (ObjectUtil.isNull(cursor) || cursor <= 0) {
                    break;
                }
                if (hasApprovePerm(cursor)) {
                    targetAdminSet.add(cursor);
                    break;
                }
                depth++;
            }
        }
        return new ArrayList<>(targetAdminSet);
    }

    private boolean hasApprovePerm(Long adminId) {
        return adminMapper.countAdminPerm(adminId, REVIEW_APPROVE_PERM) > 0;
    }

    private void insertReviewLog(Long reviewId, String action, Long operatorAdminId, String remark) {
        ReviewLogPO log = new ReviewLogPO();
        log.setReviewId(reviewId);
        log.setAction(action);
        log.setOperatorAdminId(operatorAdminId);
        log.setActionRemark(remark);
        reviewLogMapper.insert(log);
    }

    private void insertSnapshot(Long reviewId, String phase, String targetType, Long targetId, Long operatorAdminId) {
        Object snapshotTarget = null;
        if ("CONTENT".equals(targetType)) {
            snapshotTarget = contentService.getContentById(targetId);
        } else if ("EPISODE".equals(targetType)) {
            snapshotTarget = contentService.getEpisodeById(targetId);
        }
        ReviewSnapshotPO snapshotPO = new ReviewSnapshotPO();
        snapshotPO.setReviewId(reviewId);
        snapshotPO.setSnapshotPhase(phase);
        snapshotPO.setTargetType(targetType);
        snapshotPO.setTargetId(targetId);
        snapshotPO.setSnapshotData(snapshotTarget == null ? null : JSON.toJSONString(snapshotTarget));
        snapshotPO.setOperatorAdminId(operatorAdminId);
        reviewSnapshotMapper.insert(snapshotPO);
    }

    private WeiZiResult validateVideoBinding(String targetType, Long targetId) {
        if ("CONTENT".equals(targetType)) {
            ContentPO content = contentService.getContentById(targetId);
            if (ObjectUtil.isNull(content)) {
                return WeiZiResult.error("内容不存在");
            }
            if (contentMediaService.listMovieMd5(targetId, ContentMediaPO.OWNER_CONTENT).isEmpty()) {
                return WeiZiResult.error("请先绑定视频，再提交审核");
            }
        } else if ("EPISODE".equals(targetType)) {
            SeriesEpisodePO episode = contentService.getEpisodeById(targetId);
            if (ObjectUtil.isNull(episode)) {
                return WeiZiResult.error("剧集不存在");
            }
            if (contentMediaService.listMovieMd5(targetId, ContentMediaPO.OWNER_EPISODE).isEmpty()) {
                return WeiZiResult.error("请先绑定视频，再提交审核");
            }
        }
        return WeiZiResult.success();
    }

    private WeiZiResult mergePendingTask(
            ReviewTaskPO pending,
            String submitRemark,
            String reviewScope,
            String targetType,
            Long targetId
    ) {
        String currentSnapshotData = buildCurrentSnapshotData(targetType, targetId);
        String latestSnapshotData = queryLatestSnapshotData(pending.getReviewId());
        if (StrUtil.isNotBlank(currentSnapshotData) && StrUtil.equals(currentSnapshotData, latestSnapshotData)) {
            return WeiZiResult.error(602, "当前内容无变更，无需重复提交")
                    .put(WeiZiResult.DATA_TAG, Map.of(
                            "reviewId", pending.getReviewId(),
                            "canRemind", true
                    ));
        }

        pending.setSubmitRemark(mergeRemark(pending.getSubmitRemark(), submitRemark));
        pending.setReviewScope(mergeScope(pending.getReviewScope(), reviewScope));
        if (reviewTaskMapper.updateById(pending) <= 0) {
            return WeiZiResult.error("合并待审核任务失败");
        }
        insertReviewLog(pending.getReviewId(), "MERGE", WeiZiSecurityUtil.getAdminId(), submitRemark);
        insertSnapshot(pending.getReviewId(), "MERGE", pending.getTargetType(), pending.getTargetId(), WeiZiSecurityUtil.getAdminId());
        return WeiZiResult.success("已合并到待审核任务", Map.of(
                "reviewId", pending.getReviewId(),
                "reviewScope", pending.getReviewScope(),
                "merged", true
        ));
    }

    private String queryLatestSnapshotData(Long reviewId) {
        if (ObjectUtil.isNull(reviewId)) {
            return null;
        }
        ReviewSnapshotPO snapshotPO = reviewSnapshotMapper.selectOne(
                new QueryWrapper<ReviewSnapshotPO>()
                        .eq("review_id", reviewId)
                        .orderByDesc("snapshot_id")
                        .last("limit 1")
        );
        return snapshotPO == null ? null : snapshotPO.getSnapshotData();
    }

    private String buildCurrentSnapshotData(String targetType, Long targetId) {
        if ("CONTENT".equals(targetType)) {
            ContentPO content = contentService.getContentById(targetId);
            return content == null ? null : JSON.toJSONString(content);
        }
        if ("EPISODE".equals(targetType)) {
            SeriesEpisodePO episode = contentService.getEpisodeById(targetId);
            return episode == null ? null : JSON.toJSONString(episode);
        }
        return null;
    }

    private String resolveReviewScope(String targetType, Long targetId, String requestedScope) {
        if (REVIEW_SCOPE_FULL.equals(requestedScope) || REVIEW_SCOPE_DELTA.equals(requestedScope)) {
            return requestedScope;
        }
        if ("CONTENT".equals(targetType)) {
            ContentPO content = contentService.getContentById(targetId);
            if (ObjectUtil.isNotNull(content) && isOnlineOrApproved(content.getPublishStatus(), content.getLatestReviewStatus())) {
                return REVIEW_SCOPE_DELTA;
            }
        } else if ("EPISODE".equals(targetType)) {
            SeriesEpisodePO episode = contentService.getEpisodeById(targetId);
            if (ObjectUtil.isNotNull(episode) && isOnlineOrApproved(episode.getPublishStatus(), episode.getLatestReviewStatus())) {
                return REVIEW_SCOPE_DELTA;
            }
        }
        return REVIEW_SCOPE_FULL;
    }

    private boolean isOnlineOrApproved(String publishStatus, String latestReviewStatus) {
        return "ONLINE".equals(publishStatus)
                || "APPROVED".equals(publishStatus)
                || "APPROVED".equals(latestReviewStatus);
    }

    private String mergeScope(String oldScope, String newScope) {
        if (REVIEW_SCOPE_FULL.equals(oldScope) || REVIEW_SCOPE_FULL.equals(newScope)) {
            return REVIEW_SCOPE_FULL;
        }
        return REVIEW_SCOPE_DELTA;
    }

    private String mergeRemark(String oldRemark, String newRemark) {
        if (StrUtil.isBlank(newRemark)) {
            return oldRemark;
        }
        if (StrUtil.isBlank(oldRemark)) {
            return newRemark;
        }
        return oldRemark + "\n[MERGE " + LocalDateTime.now() + "] " + newRemark;
    }

    private Map<String, Object> buildSnapshotDiff(List<ReviewSnapshotPO> snapshots) {
        if (ObjectUtil.isEmpty(snapshots) || snapshots.size() < 2) {
            return Collections.emptyMap();
        }
        List<ReviewSnapshotPO> validSnapshots = snapshots.stream()
                .filter(item -> StrUtil.isNotBlank(item.getSnapshotData()))
                .sorted(Comparator.comparing(ReviewSnapshotPO::getSnapshotId))
                .collect(Collectors.toList());
        if (validSnapshots.size() < 2) {
            return Collections.emptyMap();
        }
        ReviewSnapshotPO beforeSnapshot = validSnapshots.get(validSnapshots.size() - 2);
        ReviewSnapshotPO afterSnapshot = validSnapshots.get(validSnapshots.size() - 1);
        Map<String, Object> beforeMap = JSON.parseObject(beforeSnapshot.getSnapshotData(), Map.class);
        Map<String, Object> afterMap = JSON.parseObject(afterSnapshot.getSnapshotData(), Map.class);
        if (beforeMap == null) {
            beforeMap = Collections.emptyMap();
        }
        if (afterMap == null) {
            afterMap = Collections.emptyMap();
        }
        LinkedHashMap<String, Object> changeMap = new LinkedHashMap<>();
        LinkedHashSet<String> keys = new LinkedHashSet<>();
        keys.addAll(beforeMap.keySet());
        keys.addAll(afterMap.keySet());
        for (String key : keys) {
            Object beforeValue = beforeMap.get(key);
            Object afterValue = afterMap.get(key);
            if (!ObjectUtil.equal(beforeValue, afterValue)) {
                changeMap.put(key, Map.of("before", beforeValue, "after", afterValue));
            }
        }
        return Map.of(
                "beforeSnapshotId", beforeSnapshot.getSnapshotId(),
                "afterSnapshotId", afterSnapshot.getSnapshotId(),
                "changes", changeMap
        );
    }

    private WeiZiResult validateSubmitterPerm(String targetType, Long targetId) {
        if (WeiZiSecurityUtil.isSuperAdmin()) {
            return WeiZiResult.success();
        }
        Long ownerAdminId = resolveOwnerAdminId(targetType, targetId);
        if (ObjectUtil.isNull(ownerAdminId)) {
            return WeiZiResult.success();
        }
        Long currentAdminId = WeiZiSecurityUtil.getAdminId();
        if (ObjectUtil.equal(currentAdminId, ownerAdminId) || adminTreeService.isInMyBranch(currentAdminId, ownerAdminId)) {
            return WeiZiResult.success();
        }
        return WeiZiResult.error("仅上传者本人或其上级可提交审核");
    }

    private Long resolveOwnerAdminId(String targetType, Long targetId) {
        if ("CONTENT".equals(targetType)) {
            ContentPO content = contentService.getContentById(targetId);
            if (ObjectUtil.isNull(content)) {
                return null;
            }
            if (ObjectUtil.isNotNull(content.getUploaderAdminId())) {
                return content.getUploaderAdminId();
            }
            return content.getCreatorAdminId();
        }
        if ("EPISODE".equals(targetType)) {
            SeriesEpisodePO episode = contentService.getEpisodeById(targetId);
            if (ObjectUtil.isNull(episode) || ObjectUtil.isNull(episode.getContentId())) {
                return null;
            }
            ContentPO content = contentService.getContentById(episode.getContentId());
            if (ObjectUtil.isNull(content)) {
                return null;
            }
            if (ObjectUtil.isNotNull(content.getUploaderAdminId())) {
                return content.getUploaderAdminId();
            }
            return content.getCreatorAdminId();
        }
        return null;
    }
}
