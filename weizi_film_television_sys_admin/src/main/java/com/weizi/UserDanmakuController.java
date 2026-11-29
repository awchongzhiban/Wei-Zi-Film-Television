package com.weizi;

import com.weizi.common.domain.dto.dataParam.DanmakuQueryParam;
import com.weizi.common.domain.dto.dataParam.DanmakuSendParam;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.DanmakuService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;

/**
 * 用户端弹幕接口（/user/danmaku）。
 * <p>
 * 该路径在 SecurityConfig 中已 permitAll；身份通过 {@code Weizi-User-Authorization} 头识别
 * （C端当前为前端生成的 UZ-{uuid} 伪 token，未登录时按 IP+UA 生成匿名标识）。
 * <p>
 * 返回字段命名对齐 B 站弹幕 JSON 格式（progress/mode/fontsize/color/midHash/ctime/pool）。
 */
@Slf4j
@RestController
@RequestMapping("user/danmaku")
public class UserDanmakuController {

    private final DanmakuService danmakuService;

    public UserDanmakuController(DanmakuService danmakuService) {
        this.danmakuService = danmakuService;
    }

    /** 拉取弹幕（支持 GET 查询参数，便于浏览器直接访问与缓存） */
    @GetMapping("list")
    public WeiZiResult list(@RequestParam(value = "contentId", required = false) Long contentId,
                            @RequestParam(value = "episodeId", required = false) Long episodeId,
                            @RequestParam(value = "movieMd5", required = false) String movieMd5,
                            @RequestParam(value = "limit", required = false) Integer limit) {
        DanmakuQueryParam param = new DanmakuQueryParam();
        param.setContentId(contentId);
        param.setEpisodeId(episodeId);
        param.setMovieMd5(movieMd5);
        param.setLimit(limit);
        return danmakuService.list(param);
    }

    /** 弹幕总数 */
    @GetMapping("count")
    public WeiZiResult count(@RequestParam(value = "contentId", required = false) Long contentId,
                             @RequestParam(value = "episodeId", required = false) Long episodeId,
                             @RequestParam(value = "movieMd5", required = false) String movieMd5) {
        return danmakuService.count(contentId, episodeId, movieMd5);
    }

    /** 发送弹幕 */
    @PostMapping("send")
    public WeiZiResult send(@RequestBody DanmakuSendParam param) {
        return danmakuService.send(param);
    }

    /** 点赞 / 取消点赞 */
    @PostMapping("like")
    public WeiZiResult like(@RequestParam("danmakuId") Long danmakuId) {
        return danmakuService.like(danmakuId);
    }

    /** 删除自己发送的弹幕 */
    @PostMapping("delete")
    public WeiZiResult delete(@RequestParam("danmakuId") Long danmakuId) {
        return danmakuService.delete(danmakuId);
    }

    /** 举报弹幕 */
    @PostMapping("report")
    public WeiZiResult report(@RequestParam("danmakuId") Long danmakuId,
                              @RequestParam(value = "reason", required = false) String reason) {
        return danmakuService.report(danmakuId, reason);
    }

    /** 导出为 B 站 XML 格式（.xml 文件下载） */
    @GetMapping("export/xml")
    public ResponseEntity<byte[]> exportXml(@RequestParam(value = "contentId", required = false) Long contentId,
                                            @RequestParam(value = "episodeId", required = false) Long episodeId,
                                            @RequestParam(value = "movieMd5", required = false) String movieMd5) {
        String xml = danmakuService.exportXml(contentId, episodeId, movieMd5);
        String filename = "danmaku-" + (contentId != null ? contentId : movieMd5) + ".xml";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.APPLICATION_XML)
                .body(xml.getBytes(StandardCharsets.UTF_8));
    }

    /** 导出为 B 站 JSON 格式 */
    @GetMapping("export/json")
    public WeiZiResult exportJson(@RequestParam(value = "contentId", required = false) Long contentId,
                                  @RequestParam(value = "episodeId", required = false) Long episodeId,
                                  @RequestParam(value = "movieMd5", required = false) String movieMd5) {
        return WeiZiResult.success(danmakuService.exportJson(contentId, episodeId, movieMd5));
    }

    // ==================== B站弹幕自动拉取导入 ====================

    /**
     * 第一步：预览B站视频信息。
     * 用户粘贴 BV 号或完整链接，返回标题/时长/分P列表，确认找对了片再导入。
     */
    @GetMapping("bilibili/search")
    public WeiZiResult biliSearch(@RequestParam("bv") String bv) {
        return danmakuService.biliSearch(bv);
    }

    /**
     * 第二步：执行导入。
     * 后端自己去B站拉取弹幕 XML 并写入本系统，用户无需手动下载任何文件。
     */
    @PostMapping("bilibili/import")
    public WeiZiResult biliImport(@RequestParam("bv") String bv,
                                  @RequestParam(value = "page", required = false) Integer page,
                                  @RequestParam(value = "contentId", required = false) Long contentId,
                                  @RequestParam(value = "episodeId", required = false) Long episodeId,
                                  @RequestParam(value = "movieMd5", required = false) String movieMd5,
                                  @RequestParam(value = "offsetMs", required = false) Integer offsetMs,
                                  @RequestParam(value = "replace", required = false, defaultValue = "true") Boolean replace) {
        return danmakuService.biliImport(bv, page, contentId, episodeId, movieMd5, offsetMs, replace);
    }
}
