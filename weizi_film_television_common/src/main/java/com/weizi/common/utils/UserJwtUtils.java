package com.weizi.common.utils;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.weizi.common.constants.CacheConstants;
import com.weizi.common.domain.vo.LoginUserVO;
import com.weizi.common.utils.redis.RedisCacheUtil;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 前台用户 Token 工具（与后台管理员 {@link JwtUtils} 完全独立）。
 * <p>
 * 设计要点：
 * 1. JWT 中只放随机 token 引用，真实用户信息存 Redis——便于实现踢下线、续期、查看在线用户；
 * 2. 前台用户有效期 7 天（远长于后台的 30 分钟），符合影视站的登录习惯；
 * 3. 请求头固定为 {@code Weizi-User-Authorization}，与后台 {@code Weizi-Authorization} 区分，
 *    避免前台用户凭 token 访问后台接口。
 */
@Slf4j
@Component
public class UserJwtUtils {

    /** 与管理员 token 使用不同密钥，防止跨体系伪造 */
    private final String secret = "weizivisionuserclientsecretkey";

    /** 前台登录有效期（天） */
    private static final int EXPIRE_DAYS = 7;

    /** 续期阈值：剩余时间不足 1 天时自动续期 */
    private static final long RENEW_THRESHOLD_MILLIS = 24 * 60 * 60 * 1000L;

    public static final String USER_TOKEN_HEADER = "Weizi-User-Authorization";

    @Autowired
    private RedisCacheUtil redisCacheUtil;

    /** 创建 token，并将用户信息写入 Redis */
    public String createToken(LoginUserVO loginUser) {
        String token = UUID.randomUUID().toString().replaceAll("-", "");
        loginUser.setToken(token);
        long now = System.currentTimeMillis();
        loginUser.setLoginTime(now);
        loginUser.setExpireTime(now + EXPIRE_DAYS * 24 * 60 * 60 * 1000L);

        redisCacheUtil.setCacheObject(CacheConstants.LOGIN_USER_KEY + token, loginUser,
                EXPIRE_DAYS, TimeUnit.DAYS);
        return buildJwt(token);
    }

    private String buildJwt(String token) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("token", token);
        return Jwts.builder()
                .setClaims(claims)
                .signWith(SignatureAlgorithm.HS512, secret)
                .compact();
    }

    /** 解析 token 拿到随机凭证（解析失败返回 null） */
    public String getTokenFromJwt(String jwt) {
        if (StrUtil.isBlank(jwt)) {
            return null;
        }
        try {
            Claims claims = Jwts.parser()
                    .setSigningKey(secret)
                    .parseClaimsJws(jwt)
                    .getBody();
            return claims.get("token", String.class);
        } catch (Exception e) {
            return null;
        }
    }

    /** 从请求头提取 JWT（支持 Bearer 前缀，兼容前端两种写法） */
    public String getJwtFromRequest(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String header = request.getHeader(USER_TOKEN_HEADER);
        if (StrUtil.isBlank(header)) {
            return null;
        }
        header = header.trim();
        if (header.toLowerCase().startsWith("bearer ")) {
            header = header.substring(7).trim();
        }
        return header.isEmpty() ? null : header;
    }

    /** 获取当前登录用户（未登录返回 null，不抛异常） */
    public LoginUserVO getLoginUser(HttpServletRequest request) {
        String jwt = getJwtFromRequest(request);
        String token = getTokenFromJwt(jwt);
        if (StrUtil.isBlank(token)) {
            return null;
        }
        return getLoginUserByToken(token);
    }

    /** 按凭证从 Redis 取用户信息，并做滑动续期 */
    public LoginUserVO getLoginUserByToken(String token) {
        if (StrUtil.isBlank(token)) {
            return null;
        }
        LoginUserVO loginUser = redisCacheUtil.getCacheObject(CacheConstants.LOGIN_USER_KEY + token);
        if (ObjectUtil.isNull(loginUser)) {
            return null;
        }
        // 滑动续期：临近过期时延长，避免用户看到一半被登出
        Long expireTime = loginUser.getExpireTime();
        if (expireTime != null && expireTime - System.currentTimeMillis() < RENEW_THRESHOLD_MILLIS) {
            long now = System.currentTimeMillis();
            loginUser.setExpireTime(now + EXPIRE_DAYS * 24 * 60 * 60 * 1000L);
            redisCacheUtil.setCacheObject(CacheConstants.LOGIN_USER_KEY + token, loginUser,
                    EXPIRE_DAYS, TimeUnit.DAYS);
        }
        return loginUser;
    }

    /** 刷新登录态（改资料后同步 Redis，避免读到旧值） */
    public void refreshLoginUser(String token, LoginUserVO loginUser) {
        if (StrUtil.isBlank(token) || ObjectUtil.isNull(loginUser)) {
            return;
        }
        redisCacheUtil.setCacheObject(CacheConstants.LOGIN_USER_KEY + token, loginUser,
                EXPIRE_DAYS, TimeUnit.DAYS);
    }

    /** 登出：删除 Redis 中的登录态 */
    public void logout(String token) {
        if (StrUtil.isNotBlank(token)) {
            redisCacheUtil.deleteObject(CacheConstants.LOGIN_USER_KEY + token);
        }
    }

    public long getExpireDays() {
        return EXPIRE_DAYS;
    }
}
