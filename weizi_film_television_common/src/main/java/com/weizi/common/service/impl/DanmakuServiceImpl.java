package com.weizi.common.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.weizi.common.domain.dto.dataParam.DanmakuQueryParam;
import com.weizi.common.domain.dto.dataParam.DanmakuSendParam;
import com.weizi.common.domain.po.DanmakuLikePO;
import com.weizi.common.domain.po.DanmakuPO;
import com.weizi.common.domain.vo.list.DanmakuVO;
import com.weizi.common.mapper.DanmakuLikeMapper;
import com.weizi.common.mapper.DanmakuMapper;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.utils.BiliHttpUtil;
import com.weizi.common.utils.security.WeiZiSecurityUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 弹幕服务实现。
 * <p>
 * 设计要点：
 * 1. 发送限流：Redis 滑动窗口，防刷屏（默认 5 秒 1 条 + 单内容上限）；
 * 2. 敏感词：命中禁止词直接拒绝，命中替换词以 *** 代替（可配置进审核）；
 * 3. 内容关联：contentId(内容) + episodeId(剧集) 双维度，movieMd5 兼容老影片；
 * 4. 导入导出：兼容 B 站 XML(d@p) 与 JSON 两种格式。
 */
@Slf4j
@Service
public class DanmakuServiceImpl implements com.weizi.common.service.DanmakuService {

    private static final int MAX_CONTENT_LENGTH = 255;
    private static final int DEFAULT_LIMIT = 8000;
    private static final int MAX_IMPORT_SIZE = 20000;
    private static final String USER_TOKEN_HEADER = "Weizi-User-Authorization";

    private final DanmakuMapper danmakuMapper;
    private final DanmakuLikeMapper danmakuLikeMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 发送间隔（秒） */
    @Value("${weizi.danmaku.send-interval-seconds:3}")
    private int sendIntervalSeconds;

    /** 单条内容每用户每天最多发送条数 */
    @Value("${weizi.danmaku.daily-limit-per-user:200}")
    private int dailyLimitPerUser;

    /** 敏感词（禁止发送），生产环境建议入库维护 */
    @Value("${weizi.danmaku.block-words:}")
    private String blockWords;

    /** 是否开启发送审核（开启后新弹幕需后台审核才可见） */
    @Value("${weizi.danmaku.need-review:false}")
    private boolean needReview;

    public DanmakuServiceImpl(DanmakuMapper danmakuMapper,
                              DanmakuLikeMapper danmakuLikeMapper,
                              StringRedisTemplate stringRedisTemplate) {
        this.danmakuMapper = danmakuMapper;
        this.danmakuLikeMapper = danmakuLikeMapper;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    // ==================== 发送 ====================

    @Override
    public WeiZiResult send(DanmakuSendParam param) {
        if (param == null || !StringUtils.hasText(param.getContent())) {
            return WeiZiResult.error("弹幕内容不可为空");
        }
        String content = param.getContent().trim();
        if (content.length() > MAX_CONTENT_LENGTH) {
            return WeiZiResult.error("弹幕内容过长（最多 " + MAX_CONTENT_LENGTH + " 字）");
        }
        if (!hasTarget(param.getContentId(), param.getEpisodeId(), param.getMovieMd5())) {
            return WeiZiResult.error("缺少关联对象（contentId 或 movieMd5）");
        }
        String midHash = currentMidHash();

        // 1) 限流：发送间隔
        if (!checkRateLimit(midHash)) {
            return WeiZiResult.error("发送过于频繁，请稍后再试");
        }
        // 2) 限流：每日上限
        if (!checkDailyLimit(midHash, param)) {
            return WeiZiResult.error("今日弹幕发送已达上限");
        }
        // 3) 敏感词
        if (containsBlockWord(content)) {
            return WeiZiResult.error("弹幕包含违规内容，无法发送");
        }

        DanmakuPO po = new DanmakuPO();
        po.setContentId(param.getContentId());
        po.setEpisodeId(param.getEpisodeId());
        po.setMovieMd5(param.getMovieMd5());
        po.setMidHash(midHash);
        po.setContent(content);
        po.setVideoTime(param.getVideoTime() == null ? 0 : Math.max(0, param.getVideoTime()));
        po.setMode(normalizeMode(param.getMode()));
        po.setFontSize(normalizeFontSize(param.getFontSize()));
        po.setColor(param.getColor() == null ? 0xFFFFFF : param.getColor());
        po.setPool(param.getPool() == null ? 0 : param.getPool());
        po.setWeight(10);
        po.setAttr(0);
        po.setLikeCount(0);
        po.setStatus(needReview ? 1 : 0);
        po.setSource("USER");

        danmakuMapper.insert(po);
        return WeiZiResult.success("发送成功", toVO(po, midHash));
    }

    // ==================== 查询 ====================

    @Override
    public WeiZiResult list(DanmakuQueryParam param) {
        if (param == null) {
            return WeiZiResult.error("参数不可为空");
        }
        List<DanmakuPO> list = queryTarget(param.getContentId(), param.getEpisodeId(), param.getMovieMd5(),
                param.getLimit() == null ? DEFAULT_LIMIT : param.getLimit());
        String midHash = currentMidHash();
        List<DanmakuVO> voList = new ArrayList<>(list.size());
        for (DanmakuPO po : list) {
            boolean liked = Boolean.TRUE.equals(isLiked(po.getId(), midHash));
            voList.add(toVO(po, midHash));
        }
        voList.forEach(v -> v.setLiked(isLiked(v.getId(), midHash)));
        return WeiZiResult.success(voList);
    }

    @Override
    public WeiZiResult count(Long contentId, Long episodeId, String movieMd5) {
        Integer total = danmakuMapper.countByContent(contentId, episodeId, movieMd5);
        return WeiZiResult.success(total == null ? 0 : total);
    }

    // ==================== 点赞 / 删除 / 举报 ====================

    @Override
    public WeiZiResult like(Long danmakuId) {
        String midHash = currentMidHash();
        DanmakuPO po = danmakuMapper.selectById(danmakuId);
        if (po == null || po.getStatus() == null || po.getStatus() == 3) {
            return WeiZiResult.error("弹幕不存在");
        }
        boolean liked = Boolean.TRUE.equals(isLiked(danmakuId, midHash));
        if (liked) {
            // 取消点赞
            danmakuLikeMapper.delete(new LambdaQueryWrapper<DanmakuLikePO>()
                    .eq(DanmakuLikePO::getDanmakuId, danmakuId)
                    .eq(DanmakuLikePO::getMidHash, midHash));
            po.setLikeCount(Math.max(0, (po.getLikeCount() == null ? 0 : po.getLikeCount()) - 1));
        } else {
            DanmakuLikePO likePO = new DanmakuLikePO();
            likePO.setDanmakuId(danmakuId);
            likePO.setMidHash(midHash);
            danmakuLikeMapper.insert(likePO);
            po.setLikeCount((po.getLikeCount() == null ? 0 : po.getLikeCount()) + 1);
        }
        po.setUpdateTime(null);
        danmakuMapper.updateById(po);
        return WeiZiResult.success(liked ? "已取消点赞" : "点赞成功", !liked);
    }

    @Override
    public WeiZiResult delete(Long danmakuId) {
        String midHash = currentMidHash();
        DanmakuPO po = danmakuMapper.selectById(danmakuId);
        if (po == null) {
            return WeiZiResult.error("弹幕不存在");
        }
        // 仅允许删除自己发送的；管理员可删任意
        boolean own = midHash != null && midHash.equals(po.getMidHash());
        if (!own && !isAdmin()) {
            return WeiZiResult.error("只能删除自己发送的弹幕");
        }
        po.setStatus(3);
        po.setUpdateTime(null);
        danmakuMapper.updateById(po);
        return WeiZiResult.success("已删除");
    }

    @Override
    public WeiZiResult report(Long danmakuId, String reason) {
        String midHash = currentMidHash();
        DanmakuPO po = danmakuMapper.selectById(danmakuId);
        if (po == null) {
            return WeiZiResult.error("弹幕不存在");
        }
        // 举报后降权，权重低于阈值时前端默认不展示
        po.setWeight(Math.max(0, (po.getWeight() == null ? 10 : po.getWeight()) - 3));
        po.setUpdateTime(null);
        danmakuMapper.updateById(po);
        log.info("弹幕举报 | danmakuId={} | midHash={} | reason={}", danmakuId, midHash, reason);
        return WeiZiResult.success("举报已受理，我们会尽快处理");
    }

    // ==================== B站格式导入导出 ====================
    @Override
    public WeiZiResult importBilibili(String raw, String format, Long contentId, Long episodeId, String movieMd5) {
        if (!StringUtils.hasText(raw)) {
            return WeiZiResult.error("导入内容不可为空");
        }
        if (!hasTarget(contentId, episodeId, movieMd5)) {
            return WeiZiResult.error("缺少关联对象（contentId 或 movieMd5）");
        }
        String fmt = StringUtils.hasText(format) ? format.toUpperCase(Locale.ROOT) : "AUTO";
        if ("AUTO".equals(fmt)) {
            String trimmed = raw.trim();
            fmt = trimmed.startsWith("{") || trimmed.startsWith("[") ? "JSON" : "XML";
        }
        List<DanmakuPO> list;
        try {
            if ("JSON".equals(fmt)) {
                list = parseBilibiliJson(raw);
            } else if ("XML".equals(fmt)) {
                list = parseBilibiliXml(raw);
            } else {
                return WeiZiResult.error("不支持的格式：" + format);
            }
        } catch (Exception e) {
            log.warn("弹幕导入解析失败 | format={} | {}", fmt, e.getMessage());
            return WeiZiResult.error("解析失败，请检查文件格式是否正确");
        }
        if (list.isEmpty()) {
            return WeiZiResult.error("未解析到任何弹幕");
        }
        if (list.size() > MAX_IMPORT_SIZE) {
            list = list.subList(0, MAX_IMPORT_SIZE);
        }
        for (DanmakuPO po : list) {
            po.setContentId(contentId);
            po.setEpisodeId(episodeId);
            po.setMovieMd5(movieMd5);
            po.setStatus(0);
            if (po.getWeight() == null) po.setWeight(10);
            if (po.getAttr() == null) po.setAttr(0);
            if (po.getLikeCount() == null) po.setLikeCount(0);
        }
        // 分批插入，避免单次 SQL 过大
        int batchSize = 500;
        int imported = 0;
        for (int i = 0; i < list.size(); i += batchSize) {
            List<DanmakuPO> sub = list.subList(i, Math.min(i + batchSize, list.size()));
            danmakuMapper.insertBatch(sub);
            imported += sub.size();
        }
        return WeiZiResult.success("导入成功，共 " + imported + " 条", imported);
    }

    @Override
    public String exportXml(Long contentId, Long episodeId, String movieMd5) {
        List<DanmakuPO> list = queryTarget(contentId, episodeId, movieMd5, MAX_IMPORT_SIZE);
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<i>\n");
        sb.append("    <chatserver>local</chatserver>\n");
        sb.append("    <chatid>0</chatid>\n");
        sb.append("    <mission>0</mission>\n");
        sb.append("    <maxlimit>").append(DEFAULT_LIMIT).append("</maxlimit>\n");
        sb.append("    <state>0</state>\n");
        sb.append("    <real_name>0</real_name>\n");
        sb.append("    <source>k-v</source>\n");
        for (DanmakuPO po : list) {
            // B站 p 属性：时间(秒),模式,字号,颜色,发送时间戳,弹幕池,用户hash,数据库ID
            double sec = (po.getVideoTime() == null ? 0 : po.getVideoTime()) / 1000.0;
            long ctime = po.getCreateTime() == null ? 0
                    : po.getCreateTime().atZone(java.time.ZoneId.systemDefault()).toEpochSecond();
            sb.append("    <d p=\"")
                    .append(String.format(Locale.ROOT, "%.3f", sec)).append(',')
                    .append(po.getMode() == null ? 1 : po.getMode()).append(',')
                    .append(po.getFontSize() == null ? 25 : po.getFontSize()).append(',')
                    .append(po.getColor() == null ? 0xFFFFFF : po.getColor()).append(',')
                    .append(ctime).append(',')
                    .append(po.getPool() == null ? 0 : po.getPool()).append(',')
                    .append(po.getMidHash() == null ? "" : po.getMidHash()).append(',')
                    .append(po.getId() == null ? 0 : po.getId())
                    .append("\">").append(escapeXml(po.getContent())).append("</d>\n");
        }
        sb.append("</i>");
        return sb.toString();
    }

    @Override
    public List<DanmakuVO> exportJson(Long contentId, Long episodeId, String movieMd5) {
        List<DanmakuPO> list = queryTarget(contentId, episodeId, movieMd5, MAX_IMPORT_SIZE);
        List<DanmakuVO> voList = new ArrayList<>(list.size());
        for (DanmakuPO po : list) {
            voList.add(toVO(po, null));
        }
        return voList;
    }

    // ==================== 私有工具方法 ====================

    private List<DanmakuPO> queryTarget(Long contentId, Long episodeId, String movieMd5, int limit) {
        LambdaQueryWrapper<DanmakuPO> w = new LambdaQueryWrapper<DanmakuPO>()
                .eq(DanmakuPO::getStatus, 0);
        if (contentId != null) {
            w.eq(DanmakuPO::getContentId, contentId);
            if (episodeId != null) {
                w.eq(DanmakuPO::getEpisodeId, episodeId);
            } else {
                w.isNull(DanmakuPO::getEpisodeId);
            }
        } else if (StringUtils.hasText(movieMd5)) {
            w.isNull(DanmakuPO::getContentId).eq(DanmakuPO::getMovieMd5, movieMd5);
        } else {
            return List.of();
        }
        w.orderByAsc(DanmakuPO::getVideoTime).orderByAsc(DanmakuPO::getId);
        w.last("LIMIT " + Math.min(limit, MAX_IMPORT_SIZE));
        return danmakuMapper.selectList(w);
    }

    /** 解析 B 站 XML 格式：<d p="时间,模式,字号,颜色,时间戳,池,hash,ID">内容</d> */
    private List<DanmakuPO> parseBilibiliXml(String xml) {
        List<DanmakuPO> list = new ArrayList<>();
        Pattern pattern = Pattern.compile("<d p=\"([^\"]*)\"[^>]*>(.*?)</d>", Pattern.DOTALL);
        Matcher m = pattern.matcher(xml);
        while (m.find() && list.size() < MAX_IMPORT_SIZE) {
            String[] p = m.group(1).split(",");
            DanmakuPO po = new DanmakuPO();
            if (p.length > 0) {
                try {
                    po.setVideoTime((int) Math.round(Double.parseDouble(p[0].trim()) * 1000));
                } catch (NumberFormatException ignored) {
                    po.setVideoTime(0);
                }
            }
            po.setMode(p.length > 1 ? parseIntOr(p[1], 1) : 1);
            po.setFontSize(p.length > 2 ? parseIntOr(p[2], 25) : 25);
            po.setColor(p.length > 3 ? parseIntOr(p[3], 0xFFFFFF) : 0xFFFFFF);
            // p[4] 发送时间戳（导入时忽略，用当前时间）
            po.setPool(p.length > 5 ? parseIntOr(p[5], 0) : 0);
            po.setMidHash(p.length > 6 ? p[6] : null);
            if (p.length > 7) po.setExternalId(p[7]);
            po.setSource("BILIBILI_XML");
            po.setContent(unescapeXml(m.group(2)));
            list.add(po);
        }
        list.sort(Comparator.comparingInt(po -> po.getVideoTime() == null ? 0 : po.getVideoTime()));
        return list;
    }

    /** 解析 B 站 JSON 格式：{ code, data: [{ progress, mode, fontsize, color, content, ... }] } */
    private List<DanmakuPO> parseBilibiliJson(String json) throws Exception {
        List<DanmakuPO> list = new ArrayList<>();
        JsonNode root = objectMapper.readTree(json);
        JsonNode dataNode = root.isArray() ? root
                : (root.has("data") ? root.get("data") : root);
        if (dataNode == null || !dataNode.isArray()) {
            return list;
        }
        for (JsonNode n : dataNode) {
            if (list.size() >= MAX_IMPORT_SIZE) break;
            DanmakuPO po = new DanmakuPO();
            po.setVideoTime(n.has("progress") ? n.get("progress").asInt() : 0);
            po.setMode(n.has("mode") ? n.get("mode").asInt() : 1);
            po.setFontSize(n.has("fontsize") ? n.get("fontsize").asInt() : 25);
            po.setColor(n.has("color") ? n.get("color").asInt() : 0xFFFFFF);
            po.setPool(n.has("pool") ? n.get("pool").asInt() : 0);
            po.setWeight(n.has("weight") ? n.get("weight").asInt() : 10);
            po.setAttr(n.has("attr") ? n.get("attr").asInt() : 0);
            po.setMidHash(n.has("midHash") ? n.get("midHash").asText() : null);
            po.setExternalId(n.has("idStr") ? n.get("idStr").asText()
                    : (n.has("id") ? n.get("id").asText() : null));
            po.setContent(n.has("content") ? n.get("content").asText() : "");
            po.setSource("BILIBILI_JSON");
            if (StringUtils.hasText(po.getContent())) {
                list.add(po);
            }
        }
        list.sort(Comparator.comparingInt(po -> po.getVideoTime() == null ? 0 : po.getVideoTime()));
        return list;
    }

    private DanmakuVO toVO(DanmakuPO po, String currentMidHash) {
        DanmakuVO vo = new DanmakuVO();
        vo.setId(po.getId());
        vo.setIdStr(String.valueOf(po.getId()));
        vo.setProgress(po.getVideoTime());
        vo.setMode(po.getMode());
        vo.setFontsize(po.getFontSize());
        vo.setColor(po.getColor());
        vo.setMidHash(po.getMidHash());
        vo.setContent(po.getContent());
        vo.setCtime(po.getCreateTime() == null ? 0
                : po.getCreateTime().atZone(java.time.ZoneId.systemDefault()).toEpochSecond());
        vo.setPool(po.getPool());
        vo.setWeight(po.getWeight());
        vo.setAttr(po.getAttr());
        vo.setLikeCount(po.getLikeCount());
        vo.setSelf(currentMidHash != null && currentMidHash.equals(po.getMidHash()));
        return vo;
    }

    private boolean hasTarget(Long contentId, Long episodeId, String movieMd5) {
        return contentId != null || StringUtils.hasText(movieMd5) || episodeId != null;
    }

    /**
     * 获取当前用户标识（midHash）。
     * <p>
     * C 端当前使用前端生成的伪 token：{@code UZ-{uuid}-{timestamp}}（尚无后端用户表），
     * 因此这里解析 uuid 作为用户标识；未携带 token 时按 IP+UA 生成匿名标识，
     * 保证匿名用户在同网络同浏览器下仍能管理自己发送的弹幕。
     * <p>
     * 未来接入真实用户体系后，此处改为解析 JWT 中的 userId 即可，其余逻辑无需改动。
     */
    private String currentMidHash() {
        try {
            org.springframework.web.context.request.ServletRequestAttributes attrs =
                    (org.springframework.web.context.request.ServletRequestAttributes)
                            org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
            if (attrs != null) {
                jakarta.servlet.http.HttpServletRequest req = attrs.getRequest();
                String token = req.getHeader(USER_TOKEN_HEADER);
                if (StringUtils.hasText(token)) {
                    // 格式：UZ-{uuid}-{timestamp}
                    String[] parts = token.split("-");
                    if (parts.length >= 2 && "UZ".equalsIgnoreCase(parts[0])) {
                        return hash(parts[1]);
                    }
                    // 非法/未知格式也直接哈希，保证同 token 同一身份
                    return hash(token);
                }
                // 匿名：IP + UA
                String ip = req.getHeader("X-Forwarded-For");
                if (!StringUtils.hasText(ip)) ip = req.getRemoteAddr();
                String ua = req.getHeader("User-Agent");
                return hash("anon:" + ip + ":" + ua);
            }
        } catch (Exception e) {
            log.debug("解析用户标识失败，回退匿名 | {}", e.getMessage());
        }
        return hash("anonymous");
    }

    /** 当前是否为管理员（后台审核/删除用） */
    private boolean isAdmin() {
        try {
            return WeiZiSecurityUtil.getLoginAdmin() != null;
        } catch (Exception e) {
            return false;
        }
    }

    // ==================== B站弹幕自动拉取导入 ====================

    /** BV号正则（BV + 10位字母数字） */
    private static final Pattern BVID_PATTERN = Pattern.compile("(BV[0-9A-Za-z]{10})");

    /**
     * 预览B站视频信息（导入前的确认步骤）。
     *
     * <p>用户输入的可能是完整链接（含 ?p=2 分P参数）也可能是纯 BV 号，
     * 这里统一解析后调B站 view 接口，返回标题、时长、分P列表，
     * 让用户确认"找对了片"再执行导入。
     */
    @Override
    public WeiZiResult biliSearch(String bvOrUrl) {
        String bvid = extractBvid(bvOrUrl);
        if (bvid == null) {
            return WeiZiResult.error("无法识别BV号，请输入完整链接或 BV 开头的编号");
        }

        JsonNode data = fetchBiliView(bvid);
        if (data == null) {
            return WeiZiResult.error("查询B站视频失败：接口不可达或视频不存在");
        }

        // 链接里带了 ?p=N 时，标出默认选中的分P
        Integer pageFromUrl = extractPageFromUrl(bvOrUrl);

        java.util.Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("bvid", data.path("bvid").asText(bvid));
        result.put("title", data.path("title").asText(""));
        result.put("pic", data.path("pic").asText(""));
        result.put("duration", data.path("duration").asInt(0));

        java.util.List<java.util.Map<String, Object>> pages = new ArrayList<>();
        JsonNode pagesNode = data.path("pages");
        if (pagesNode.isArray()) {
            for (JsonNode p : pagesNode) {
                java.util.Map<String, Object> item = new java.util.LinkedHashMap<>();
                item.put("page", p.path("page").asInt(1));
                item.put("part", p.path("part").asText(""));
                item.put("cid", p.path("cid").asLong());
                item.put("duration", p.path("duration").asInt(0));
                pages.add(item);
            }
        }
        // 单P视频 pages 也有一项，前端统一按分P列表渲染即可
        result.put("pages", pages);
        result.put("defaultPage", pageFromUrl != null && pageFromUrl > 0 ? pageFromUrl : 1);

        return WeiZiResult.success(result);
    }

    /**
     * 从B站自动拉取弹幕并导入到指定影片。
     *
     * <p>与 {@link #importBilibili} 的区别：那边要求用户手动复制 XML 文本粘贴过来，
     * 这里只需给 BV 号，后端自己去B站拉取（省去用户找 cid、下载 XML 的全部步骤）。
     *
     * <p>时间轴偏移（offsetMs）：B站视频与本地片源的片头/版本可能不一致，
     * 允许用户整体平移弹幕时间。正数 = 弹幕延后，负数 = 弹幕提前。
     */
    @Override
    public WeiZiResult biliImport(String bvOrUrl, Integer page,
                                  Long contentId, Long episodeId, String movieMd5,
                                  Integer offsetMs, Boolean replace) {
        if (!hasTarget(contentId, episodeId, movieMd5)) {
            return WeiZiResult.error("缺少关联对象（contentId 或 movieMd5）");
        }
        String bvid = extractBvid(bvOrUrl);
        if (bvid == null) {
            return WeiZiResult.error("无法识别BV号");
        }

        JsonNode data = fetchBiliView(bvid);
        if (data == null) {
            return WeiZiResult.error("查询B站视频失败：接口不可达或视频不存在");
        }

        // 定位目标分P的 cid
        long cid = resolveCid(data, page);
        if (cid <= 0) {
            return WeiZiResult.error("无法确定分P，请指定正确的 page 序号");
        }

        // 拉取弹幕 XML（list.so）
        String xml;
        try {
            xml = BiliHttpUtil.getString("https://api.bilibili.com/x/v1/dm/list.so?oid=" + cid);
        } catch (Exception e) {
            log.warn("拉取B站弹幕失败 | cid={} | {}", cid, e.getMessage());
            return WeiZiResult.error("拉取B站弹幕失败：" + e.getMessage());
        }

        List<DanmakuPO> list;
        try {
            list = parseBilibiliXml(xml);
        } catch (Exception e) {
            log.warn("B站弹幕XML解析失败 | {}", e.getMessage());
            return WeiZiResult.error("弹幕XML解析失败");
        }
        if (list.isEmpty()) {
            return WeiZiResult.error("该分P没有可导入的弹幕");
        }

        // 应用时间轴偏移与模式修正
        int offset = offsetMs == null ? 0 : offsetMs;
        List<DanmakuPO> adjusted = new ArrayList<>(list.size());
        for (DanmakuPO po : list) {
            int t = (po.getVideoTime() == null ? 0 : po.getVideoTime()) + offset;
            if (t < 0) continue; // 平移到片头之前的直接丢弃
            po.setVideoTime(t);

            // B站 mode：1滚动 2底部 3顶部 4逆向 5定位 6代码。
            // 我们的渲染只支持 1-4；5/6 的高级弹幕丢失了定位信息，
            // 统一降级为滚动（文字仍有价值），比整条丢弃体验好。
            Integer mode = po.getMode();
            if (mode != null && mode >= 5) {
                po.setMode(1);
            }

            po.setContentId(contentId);
            po.setEpisodeId(episodeId);
            po.setMovieMd5(movieMd5);
            po.setStatus(0);
            if (po.getWeight() == null) po.setWeight(10);
            if (po.getAttr() == null) po.setAttr(0);
            if (po.getLikeCount() == null) po.setLikeCount(0);
            adjusted.add(po);
        }
        if (adjusted.isEmpty()) {
            return WeiZiResult.error("应用时间偏移后没有剩余弹幕，请检查偏移值");
        }
        if (adjusted.size() > MAX_IMPORT_SIZE) {
            adjusted = adjusted.subList(0, MAX_IMPORT_SIZE);
        }

        // replace=true：清掉本影片此前从B站导入的旧弹幕再写入，
        // 方便用户校准偏移量后重新导入，而不是越导越多。
        if (Boolean.TRUE.equals(replace)) {
            LambdaQueryWrapper<DanmakuPO> del = new LambdaQueryWrapper<>();
            if (contentId != null) {
                del.eq(DanmakuPO::getContentId, contentId);
                if (episodeId != null) del.eq(DanmakuPO::getEpisodeId, episodeId);
            } else {
                del.isNull(DanmakuPO::getContentId).eq(DanmakuPO::getMovieMd5, movieMd5);
            }
            del.in(DanmakuPO::getSource, "BILIBILI_XML", "BILIBILI_JSON");
            danmakuMapper.delete(del);
        }

        int batchSize = 500;
        int imported = 0;
        for (int i = 0; i < adjusted.size(); i += batchSize) {
            List<DanmakuPO> sub = adjusted.subList(i, Math.min(i + batchSize, adjusted.size()));
            danmakuMapper.insertBatch(sub);
            imported += sub.size();
        }

        String title = data.path("title").asText("");
        return WeiZiResult.success("已从B站导入 " + imported + " 条弹幕"
                + (StringUtils.hasText(title) ? "（来源：" + title + "）" : ""), imported);
    }

    /** 从用户输入中提取 BV 号（兼容完整链接 / 纯编号） */
    private String extractBvid(String input) {
        if (!StringUtils.hasText(input)) return null;
        Matcher m = BVID_PATTERN.matcher(input.trim());
        return m.find() ? m.group(1) : null;
    }

    /** 从完整链接中提取 ?p=N 分P参数 */
    private Integer extractPageFromUrl(String input) {
        if (input == null) return null;
        Matcher m = Pattern.compile("[?&]p=(\\d+)").matcher(input);
        if (m.find()) {
            try {
                return Integer.parseInt(m.group(1));
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    /** 调B站 view 接口，成功返回 data 节点，失败返回 null（不抛异常） */
    private JsonNode fetchBiliView(String bvid) {
        try {
            String json = BiliHttpUtil.getString(
                    "https://api.bilibili.com/x/web-interface/view?bvid=" + bvid);
            JsonNode root = objectMapper.readTree(json);
            if (root.path("code").asInt(-1) != 0) {
                log.info("B站view接口返回业务错误 | bvid={} | {}",
                        bvid, root.path("message").asText(""));
                return null;
            }
            return root.path("data");
        } catch (Exception e) {
            log.warn("B站view接口调用失败 | bvid={} | {}", bvid, e.getMessage());
            return null;
        }
    }

    /** 根据分P序号（从1开始）取对应 cid；单P或未指定用默认 cid */
    private long resolveCid(JsonNode data, Integer page) {
        long defaultCid = data.path("cid").asLong(0);
        if (page == null || page <= 1) {
            return defaultCid;
        }
        JsonNode pages = data.path("pages");
        if (pages.isArray()) {
            for (JsonNode p : pages) {
                if (p.path("page").asInt(-1) == page) {
                    return p.path("cid").asLong(0);
                }
            }
        }
        return 0;
    }

    /** 通用哈希（8位十六进制，与 midHash 长度匹配） */
    private String hash(String input) {
        if (input == null) return "";
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
            byte[] bytes = md.digest(input.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8 && i < bytes.length; i++) {
                sb.append(String.format("%02x", bytes[i]));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(Math.abs(input.hashCode()));
        }
    }

    /** 限流：同一用户发送间隔 */
    private boolean checkRateLimit(String midHash) {
        if (stringRedisTemplate == null || sendIntervalSeconds <= 0) return true;
        String key = "danmaku:rate:" + midHash;
        try {
            Boolean ok = stringRedisTemplate.opsForValue()
                    .setIfAbsent(key, "1", Duration.ofSeconds(sendIntervalSeconds));
            return Boolean.TRUE.equals(ok);
        } catch (Exception e) {
            log.warn("弹幕限流检查失败（放行） | {}", e.getMessage());
            return true;
        }
    }

    /** 限流：单用户单内容每日上限 */
    private boolean checkDailyLimit(String midHash, DanmakuSendParam param) {
        if (stringRedisTemplate == null || dailyLimitPerUser <= 0) return true;
        String target = param.getContentId() != null
                ? "c" + param.getContentId() + (param.getEpisodeId() != null ? "e" + param.getEpisodeId() : "")
                : "m" + param.getMovieMd5();
        String key = "danmaku:daily:" + midHash + ":" + target;
        try {
            Long cnt = stringRedisTemplate.opsForValue().increment(key);
            if (cnt != null && cnt == 1) {
                stringRedisTemplate.expire(key, Duration.ofDays(1));
            }
            return cnt == null || cnt <= dailyLimitPerUser;
        } catch (Exception e) {
            log.warn("弹幕每日上限检查失败（放行） | {}", e.getMessage());
            return true;
        }
    }

    private boolean containsBlockWord(String content) {
        if (!StringUtils.hasText(blockWords)) return false;
        for (String w : blockWords.split(",")) {
            String word = w.trim();
            if (StringUtils.hasText(word) && content.toLowerCase(Locale.ROOT).contains(word.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private Boolean isLiked(Long danmakuId, String midHash) {
        try {
            Integer c = danmakuLikeMapper.existsLike(danmakuId, midHash);
            return c != null && c > 0;
        } catch (Exception e) {
            return false;
        }
    }

    private int normalizeMode(Integer mode) {
        if (mode == null) return 1;
        return (mode >= 1 && mode <= 5) ? mode : 1;
    }

    private int normalizeFontSize(Integer size) {
        if (size == null) return 25;
        if (size <= 18) return 18;
        if (size >= 36) return 36;
        return 25;
    }

    private int parseIntOr(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    private String escapeXml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }

    private String unescapeXml(String s) {
        if (s == null) return "";
        return s.replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&");
    }
}
