package com.weizi.common.service;

import com.weizi.common.domain.dto.dataParam.DanmakuQueryParam;
import com.weizi.common.domain.dto.dataParam.DanmakuSendParam;
import com.weizi.common.domain.vo.list.DanmakuVO;
import com.weizi.common.response.WeiZiResult;

import java.util.List;

/**
 * 弹幕服务。
 * 职责：发送（含限流与敏感词过滤）、拉取、点赞、删除、举报、B站格式导入导出。
 */
public interface DanmakuService {

    /** 发送弹幕 */
    WeiZiResult send(DanmakuSendParam param);

    /** 拉取某影片/剧集的全部弹幕（按时间轴升序） */
    WeiZiResult list(DanmakuQueryParam param);

    /** 弹幕总数 */
    WeiZiResult count(Long contentId, Long episodeId, String movieMd5);

    /** 点赞 / 取消点赞（幂等切换） */
    WeiZiResult like(Long danmakuId);

    /** 删除自己发送的弹幕 */
    WeiZiResult delete(Long danmakuId);

    /** 举报弹幕 */
    WeiZiResult report(Long danmakuId, String reason);

    /**
     * 导入 B 站格式弹幕（自动识别 XML / JSON）。
     *
     * @param raw     文件内容
     * @param format  XML / JSON / AUTO
     */
    WeiZiResult importBilibili(String raw, String format, Long contentId, Long episodeId, String movieMd5);

    /** 导出为 B 站 XML 格式 */
    String exportXml(Long contentId, Long episodeId, String movieMd5);

    /** 导出为 B 站 JSON 格式 */
    List<DanmakuVO> exportJson(Long contentId, Long episodeId, String movieMd5);

    /**
     * 预览B站视频信息（自动拉取导入的第一步）。
     *
     * <p>用户给 BV 号或完整链接，返回标题、时长、分P列表，
     * 供界面确认"找对了片"。
     */
    WeiZiResult biliSearch(String bvOrUrl);

    /**
     * 从B站自动拉取弹幕并导入到指定影片/剧集。
     *
     * @param bvOrUrl  BV号或完整视频链接（链接可含 ?p=N 指定分P）
     * @param page     分P序号（从1开始；null 默认第1P）
     * @param offsetMs 时间轴偏移（毫秒）。正数=弹幕延后，负数=弹幕提前。
     *                 B站版本与本地片源片头不一致时用来校准。
     * @param replace  true 时先删除本影片此前导入的B站弹幕再写入（校准偏移后重导）
     */
    WeiZiResult biliImport(String bvOrUrl, Integer page,
                           Long contentId, Long episodeId, String movieMd5,
                           Integer offsetMs, Boolean replace);
}
