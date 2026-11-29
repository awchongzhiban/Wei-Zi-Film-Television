package com.weizi;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.weizi.common.domain.po.DanmakuPO;
import com.weizi.common.mapper.DanmakuMapper;
import com.weizi.common.response.WeiZiPageResult;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.DanmakuService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 管理端弹幕接口（/admin/danmaku）。
 * 提供分页检索、屏蔽/恢复、批量删除、B站格式导入等后台管理能力。
 */
@Slf4j
@RestController
@RequestMapping("admin/danmaku")
public class AdminDanmakuController {

    private final DanmakuMapper danmakuMapper;
    private final DanmakuService danmakuService;

    public AdminDanmakuController(DanmakuMapper danmakuMapper, DanmakuService danmakuService) {
        this.danmakuMapper = danmakuMapper;
        this.danmakuService = danmakuService;
    }

    /** 分页查询弹幕 */
    @GetMapping("list")
    public WeiZiResult list(@RequestParam(value = "contentId", required = false) Long contentId,
                            @RequestParam(value = "episodeId", required = false) Long episodeId,
                            @RequestParam(value = "movieMd5", required = false) String movieMd5,
                            @RequestParam(value = "keyword", required = false) String keyword,
                            @RequestParam(value = "status", required = false) Integer status,
                            @RequestParam(value = "pageNum", defaultValue = "1") Long pageNum,
                            @RequestParam(value = "pageSize", defaultValue = "20") Long pageSize) {
        LambdaQueryWrapper<DanmakuPO> w = new LambdaQueryWrapper<>();
        if (contentId != null) w.eq(DanmakuPO::getContentId, contentId);
        if (episodeId != null) w.eq(DanmakuPO::getEpisodeId, episodeId);
        if (StringUtils.hasText(movieMd5)) w.eq(DanmakuPO::getMovieMd5, movieMd5);
        if (status != null) w.eq(DanmakuPO::getStatus, status);
        if (StringUtils.hasText(keyword)) w.like(DanmakuPO::getContent, keyword.trim());
        w.orderByDesc(DanmakuPO::getCreateTime);

        Page<DanmakuPO> page = new Page<>(pageNum, pageSize);
        danmakuMapper.selectPage(page, w);
        return WeiZiResult.success(new WeiZiPageResult<>(page.getRecords(), page.getTotal()));
    }

    /** 屏蔽弹幕（status=2） */
    @PostMapping("block")
    public WeiZiResult block(@RequestBody List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return WeiZiResult.error("请选择要屏蔽的弹幕");
        }
        int n = 0;
        for (Long id : ids) {
            DanmakuPO po = danmakuMapper.selectById(id);
            if (po == null) continue;
            po.setStatus(2);
            po.setUpdateTime(null);
            danmakuMapper.updateById(po);
            n++;
        }
        return WeiZiResult.success("已屏蔽 " + n + " 条");
    }

    /** 恢复弹幕（status=0） */
    @PostMapping("restore")
    public WeiZiResult restore(@RequestBody List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return WeiZiResult.error("请选择要恢复的弹幕");
        }
        int n = 0;
        for (Long id : ids) {
            DanmakuPO po = danmakuMapper.selectById(id);
            if (po == null) continue;
            po.setStatus(0);
            po.setUpdateTime(null);
            danmakuMapper.updateById(po);
            n++;
        }
        return WeiZiResult.success("已恢复 " + n + " 条");
    }

    /** 删除弹幕（逻辑删除 status=3，支持批量） */
    @PostMapping("delete")
    public WeiZiResult delete(@RequestBody List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return WeiZiResult.error("请选择要删除的弹幕");
        }
        int n = 0;
        for (Long id : ids) {
            DanmakuPO po = danmakuMapper.selectById(id);
            if (po == null) continue;
            po.setStatus(3);
            po.setUpdateTime(null);
            danmakuMapper.updateById(po);
            n++;
        }
        return WeiZiResult.success("已删除 " + n + " 条");
    }

    /** 清空某影片/剧集的全部弹幕 */
    @PostMapping("clear")
    public WeiZiResult clear(@RequestParam(value = "contentId", required = false) Long contentId,
                             @RequestParam(value = "episodeId", required = false) Long episodeId,
                             @RequestParam(value = "movieMd5", required = false) String movieMd5) {
        if (contentId == null && !StringUtils.hasText(movieMd5)) {
            return WeiZiResult.error("请指定 contentId 或 movieMd5");
        }
        int n = danmakuMapper.deleteByTarget(contentId, episodeId, movieMd5);
        return WeiZiResult.success("已清空 " + n + " 条弹幕");
    }

    /**
     * 导入 B 站格式弹幕文件（.xml 或 .json）。
     * format 传 AUTO 时自动识别。
     */
    @PostMapping("import")
    public WeiZiResult importFile(@RequestPart("file") MultipartFile file,
                                  @RequestParam(value = "contentId", required = false) Long contentId,
                                  @RequestParam(value = "episodeId", required = false) Long episodeId,
                                  @RequestParam(value = "movieMd5", required = false) String movieMd5,
                                  @RequestParam(value = "format", defaultValue = "AUTO") String format) {
        if (file == null || file.isEmpty()) {
            return WeiZiResult.error("请选择要导入的文件");
        }
        try {
            String raw = new String(file.getBytes(), StandardCharsets.UTF_8);
            return danmakuService.importBilibili(raw, format, contentId, episodeId, movieMd5);
        } catch (IOException e) {
            log.warn("弹幕导入读取文件失败 | {}", e.getMessage());
            return WeiZiResult.error("文件读取失败");
        }
    }
}
