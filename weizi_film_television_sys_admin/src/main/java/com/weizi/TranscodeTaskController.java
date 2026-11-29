package com.weizi;

import cn.hutool.core.util.ObjectUtil;
import com.weizi.common.domain.vo.transcode.TranscodeTaskVO;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.taskProcessors.TranscodeTaskManager;
import com.weizi.common.utils.security.WeiZiSecurityUtil;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("admin/transcode")
public class TranscodeTaskController {

    private final TranscodeTaskManager transcodeTaskManager;

    public TranscodeTaskController(TranscodeTaskManager transcodeTaskManager) {
        this.transcodeTaskManager = transcodeTaskManager;
    }

    @GetMapping("my/list")
    public WeiZiResult myList() {
        Long adminId = WeiZiSecurityUtil.getAdminId();
        List<TranscodeTaskVO> list = transcodeTaskManager.listByAdmin(adminId);
        return WeiZiResult.success(list);
    }

    @GetMapping("all/list")
    public WeiZiResult allList() {
        List<TranscodeTaskVO> list = transcodeTaskManager.listAll();
        return WeiZiResult.success(list);
    }

    @PostMapping("priority")
    public WeiZiResult updatePriority(
            @RequestBody Map<String, Object> body,
            @RequestParam(value = "preempt", defaultValue = "true") boolean preempt
    ) {
        String movieMd5 = body.get("movieMd5") == null ? null : String.valueOf(body.get("movieMd5"));
        Integer priority = body.get("priority") == null ? null : Integer.parseInt(String.valueOf(body.get("priority")));
        if (ObjectUtil.isNull(movieMd5) || movieMd5.isBlank()) {
            return WeiZiResult.error("movieMd5不可为空");
        }
        if (ObjectUtil.isNull(priority)) {
            return WeiZiResult.error("priority不可为空");
        }
        if (transcodeTaskManager.changePriority(movieMd5, priority, preempt)) {
            return WeiZiResult.success("优先级更新成功");
        }
        return WeiZiResult.error("更新失败，任务不存在");
    }

    @PostMapping("pause")
    public WeiZiResult pause(@RequestParam("movieMd5") String movieMd5) {
        if (ObjectUtil.isNull(movieMd5) || movieMd5.isBlank()) {
            return WeiZiResult.error("movieMd5不可为空");
        }
        if (transcodeTaskManager.pause(movieMd5, false)) {
            return WeiZiResult.success("暂停成功");
        }
        return WeiZiResult.error("暂停失败");
    }

    @PostMapping("resume")
    public WeiZiResult resume(@RequestParam("movieMd5") String movieMd5) {
        if (ObjectUtil.isNull(movieMd5) || movieMd5.isBlank()) {
            return WeiZiResult.error("movieMd5不可为空");
        }
        if (transcodeTaskManager.resume(movieMd5)) {
            return WeiZiResult.success("恢复成功");
        }
        return WeiZiResult.error("恢复失败");
    }
}
