package com.weizi.common.service.impl;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.weizi.common.domain.dto.dataParam.UserLoginParam;
import com.weizi.common.domain.dto.dataParam.UserRegisterParam;
import com.weizi.common.domain.po.UserPO;
import com.weizi.common.domain.vo.LoginUserVO;
import com.weizi.common.mapper.UserMapper;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.UserService;
import com.weizi.common.utils.UserJwtUtils;
import com.weizi.common.utils.imageutils.ImageUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.HashMap;
import java.util.Map;

/**
 * 前台用户服务。
 * <p>
 * 密码使用 BCrypt 加盐哈希存储，永不明文落库；
 * 登录态采用「JWT 存凭证 + Redis 存用户信息」，支持踢下线、滑动续期。
 */
@Slf4j
@Service
public class UserServiceImpl implements UserService {

    private final UserMapper userMapper;
    private final UserJwtUtils userJwtUtils;
    private final ImageUtils imageUtils;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public UserServiceImpl(UserMapper userMapper, UserJwtUtils userJwtUtils, ImageUtils imageUtils) {
        this.userMapper = userMapper;
        this.userJwtUtils = userJwtUtils;
        this.imageUtils = imageUtils;
    }

    @Override
    public WeiZiResult register(UserRegisterParam param) {
        if (ObjectUtil.isNull(param)) {
            return WeiZiResult.error("参数不能为空");
        }
        String username = StrUtil.trimToNull(param.getUsername());
        String password = param.getPassword();
        if (username == null || StrUtil.isBlank(password)) {
            return WeiZiResult.error("用户名和密码不能为空");
        }
        if (password.length() < 6 || password.length() > 20) {
            return WeiZiResult.error("密码长度需6~20位");
        }

        // 用户名唯一性
        Long nameCount = userMapper.selectCount(new LambdaQueryWrapper<UserPO>()
                .eq(UserPO::getUsername, username));
        if (nameCount != null && nameCount > 0) {
            return WeiZiResult.error("该用户名已被注册");
        }

        // 手机号唯一性（选填）
        String phone = StrUtil.trimToNull(param.getPhone());
        if (phone != null) {
            Long phoneCount = userMapper.selectCount(new LambdaQueryWrapper<UserPO>()
                    .eq(UserPO::getPhone, phone));
            if (phoneCount != null && phoneCount > 0) {
                return WeiZiResult.error("该手机号已被注册");
            }
        }

        UserPO user = new UserPO();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(password));
        user.setNickname(StrUtil.isBlank(param.getNickname()) ? username : param.getNickname().trim());
        user.setPhone(phone);
        user.setIsVip(false);
        user.setStatus(1);
        userMapper.insert(user);

        log.info("用户注册成功 | userId={} | username={}", user.getUserId(), username);

        // 注册后自动登录，减少一次输入密码的操作
        LoginUserVO loginUser = buildLoginUser(user);
        String token = userJwtUtils.createToken(loginUser);
        return WeiZiResult.success("注册成功", buildResult(loginUser, token));
    }

    @Override
    public WeiZiResult login(UserLoginParam param) {
        if (ObjectUtil.isNull(param)) {
            return WeiZiResult.error("参数不能为空");
        }
        String account = StrUtil.trimToNull(param.getAccount());
        if (account == null || StrUtil.isBlank(param.getPassword())) {
            return WeiZiResult.error("请输入账号和密码");
        }

        // 支持用户名或手机号登录
        UserPO user = userMapper.selectOne(new LambdaQueryWrapper<UserPO>()
                .eq(UserPO::getUsername, account)
                .or()
                .eq(UserPO::getPhone, account));

        // 用户不存在与密码错误返回同一提示，避免账号枚举
        if (ObjectUtil.isNull(user)) {
            return WeiZiResult.error("账号或密码错误");
        }
        if (ObjectUtil.isNotNull(user.getStatus()) && user.getStatus() == 0) {
            return WeiZiResult.error("账号已被禁用，请联系客服");
        }
        if (!passwordEncoder.matches(param.getPassword(), user.getPassword())) {
            return WeiZiResult.error("账号或密码错误");
        }

        LoginUserVO loginUser = buildLoginUser(user);
        String token = userJwtUtils.createToken(loginUser);
        log.info("用户登录成功 | userId={} | username={}", user.getUserId(), user.getUsername());
        return WeiZiResult.success("登录成功", buildResult(loginUser, token));
    }

    @Override
    public WeiZiResult logout() {
        HttpServletRequest request = currentRequest();
        if (request != null) {
            String jwt = userJwtUtils.getJwtFromRequest(request);
            String tokenKey = userJwtUtils.getTokenFromJwt(jwt);
            userJwtUtils.logout(tokenKey);
        }
        return WeiZiResult.success("已退出登录");
    }

    @Override
    public WeiZiResult profile() {
        LoginUserVO loginUser = currentUser();
        if (ObjectUtil.isNull(loginUser)) {
            return WeiZiResult.error("未登录");
        }
        return WeiZiResult.success(loginUser);
    }

    @Override
    public WeiZiResult updateProfile(String nickname, String avatar) {
        LoginUserVO loginUser = currentUser();
        if (ObjectUtil.isNull(loginUser)) {
            return WeiZiResult.error("请先登录");
        }
        UserPO user = new UserPO();
        user.setUserId(loginUser.getUserId());
        if (StrUtil.isNotBlank(nickname)) {
            String trimmed = nickname.trim();
            if (trimmed.length() > 20) {
                return WeiZiResult.error("昵称不能超过20个字符");
            }
            user.setNickname(trimmed);
            loginUser.setNickname(trimmed);
        }
        if (StrUtil.isNotBlank(avatar)) {
            // 入库存 objectName（签名 URL 会过期），返回给前端时再转成可访问 URL
            String stored = avatar.trim();
            user.setAvatar(stored);
            loginUser.setAvatar(resolveAvatarUrl(stored));
        }
        userMapper.updateById(user);

        // 同步刷新 Redis 中的登录态，否则下次请求读到的还是旧昵称
        refreshCache(loginUser, userJwtUtils.getTokenFromJwt(
                userJwtUtils.getJwtFromRequest(currentRequest())));
        return WeiZiResult.success("已更新", loginUser);
    }

    @Override
    public WeiZiResult changePassword(String oldPassword, String newPassword) {
        LoginUserVO loginUser = currentUser();
        if (ObjectUtil.isNull(loginUser)) {
            return WeiZiResult.error("请先登录");
        }
        if (StrUtil.isBlank(oldPassword) || StrUtil.isBlank(newPassword)) {
            return WeiZiResult.error("原密码和新密码不能为空");
        }
        if (newPassword.length() < 6 || newPassword.length() > 20) {
            return WeiZiResult.error("新密码长度需6~20位");
        }
        if (newPassword.equals(oldPassword)) {
            return WeiZiResult.error("新密码不能与原密码相同");
        }

        UserPO db = userMapper.selectById(loginUser.getUserId());
        if (ObjectUtil.isNull(db) || !passwordEncoder.matches(oldPassword, db.getPassword())) {
            return WeiZiResult.error("原密码错误");
        }

        UserPO update = new UserPO();
        update.setUserId(db.getUserId());
        update.setPassword(passwordEncoder.encode(newPassword));
        userMapper.updateById(update);

        // 改密后强制重新登录（踢掉当前之外的所有登录态）
        userJwtUtils.logout(loginUser.getToken());
        return WeiZiResult.success("密码已修改，请重新登录");
    }

    @Override
    public boolean usernameExists(String username) {
        String name = StrUtil.trimToNull(username);
        if (name == null) {
            return false;
        }
        Long count = userMapper.selectCount(new LambdaQueryWrapper<UserPO>()
                .eq(UserPO::getUsername, name));
        return count != null && count > 0;
    }

    @Override
    public Long currentUserId() {
        LoginUserVO user = currentUser();
        return ObjectUtil.isNull(user) ? null : user.getUserId();
    }

    @Override
    public LoginUserVO currentUser() {
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return null;
        }
        return userJwtUtils.getLoginUser(request);
    }

    // ==================== 内部方法 ====================

    private LoginUserVO buildLoginUser(UserPO user) {
        LoginUserVO vo = new LoginUserVO();
        vo.setUserId(user.getUserId());
        vo.setUsername(user.getUsername());
        vo.setNickname(StrUtil.isNotBlank(user.getNickname()) ? user.getNickname() : user.getUsername());
        vo.setAvatar(resolveAvatarUrl(user.getAvatar()));
        vo.setIsVip(Boolean.TRUE.equals(user.getIsVip()));
        return vo;
    }

    /**
     * 把库中存的头像 objectName 转成浏览器可直接访问的 URL。
     *
     * <p>数据库里<b>必须</b>存 objectName 而不是 URL：MinIO 的直链是带签名的
     * （X-Amz-Expires，默认 1 小时），把签名 URL 落库的话，过一会儿头像就全变裂图了。
     * 因此统一"存路径、取时签名"，与影片海报的做法保持一致。
     *
     * <p>同时兼容历史数据里已经存了完整 URL 的情况（resolveObjectName 会自动剥离域名与查询串）。
     */
    private String resolveAvatarUrl(String stored) {
        if (StrUtil.isBlank(stored)) {
            return null;
        }
        try {
            return imageUtils.getActorAvatarUrl(stored);
        } catch (Exception e) {
            // 头像只是展示项，签名失败不应影响登录/拉取资料等主流程
            log.warn("头像 URL 生成失败, stored={}", stored, e);
            return null;
        }
    }

    private Map<String, Object> buildResult(LoginUserVO loginUser, String token) {
        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        data.put("expireDays", userJwtUtils.getExpireDays());
        data.put("userId", loginUser.getUserId());
        data.put("username", loginUser.getUsername());
        data.put("nickname", loginUser.getNickname());
        data.put("avatar", loginUser.getAvatar());
        data.put("isVip", loginUser.getIsVip());
        return data;
    }

    /** 刷新 Redis 缓存中的用户信息（改资料后避免读到旧值） */
    private void refreshCache(LoginUserVO loginUser, String tokenKey) {
        if (ObjectUtil.isNull(loginUser) || StrUtil.isBlank(tokenKey)) {
            return;
        }
        try {
            userJwtUtils.refreshLoginUser(tokenKey, loginUser);
        } catch (Exception e) {
            log.debug("刷新用户登录缓存失败（可忽略） | {}", e.getMessage());
        }
    }

    private HttpServletRequest currentRequest() {
        try {
            ServletRequestAttributes attrs =
                    (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            return attrs == null ? null : attrs.getRequest();
        } catch (Exception e) {
            return null;
        }
    }
}
