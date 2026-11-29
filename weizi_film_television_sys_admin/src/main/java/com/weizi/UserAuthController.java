package com.weizi;

import com.weizi.common.domain.dto.dataParam.ChangePasswordParam;
import com.weizi.common.domain.dto.dataParam.UpdateProfileParam;
import com.weizi.common.domain.dto.dataParam.UserLoginParam;
import com.weizi.common.domain.dto.dataParam.UserRegisterParam;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.UserService;
import lombok.extern.slf4j.Slf4j;
import com.weizi.common.utils.imageutils.ImageUtils;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 前台用户认证接口（/user/auth）。
 * <p>
 * 该路径在 SecurityConfig 中 permitAll，无需登录即可访问注册与登录；
 * 其余接口通过 {@code Weizi-User-Authorization} 头识别用户身份。
 */
@Slf4j
@RestController
@RequestMapping("user/auth")
@Validated
public class UserAuthController {

    private final UserService userService;
    private final ImageUtils imageUtils;

    public UserAuthController(UserService userService, ImageUtils imageUtils) {
        this.userService = userService;
        this.imageUtils = imageUtils;
    }

    /** 注册（注册成功后自动登录，返回 token） */
    @PostMapping("register")
    public WeiZiResult register(@RequestBody @Validated UserRegisterParam param) {
        return userService.register(param);
    }

    /** 登录 */
    @PostMapping("login")
    public WeiZiResult login(@RequestBody @Validated UserLoginParam param) {
        return userService.login(param);
    }

    /** 登出 */
    @PostMapping("logout")
    public WeiZiResult logout() {
        return userService.logout();
    }

    /** 获取当前登录用户信息 */
    @GetMapping("profile")
    public WeiZiResult profile() {
        return userService.profile();
    }

    /** 修改昵称 / 头像 */
    @PostMapping("profile")
    public WeiZiResult updateProfile(@RequestBody UpdateProfileParam param) {
        if (param == null) {
            return WeiZiResult.error("参数不能为空");
        }
        return userService.updateProfile(param.getNickname(), param.getAvatar());
    }

    /**
     * 上传用户头像（multipart）。
     *
     * <p>家庭自用场景下让用户手填图片 URL 不现实，因此提供真正的上传。
     * 这里复用已经跑通的演员头像上传通道（同一个 MinIO 桶与 URL 拼装逻辑），
     * 既避免新增存储配置，也保证前台能直接访问（走 public-url 预签名）。
     */
    @PostMapping("avatar")
    public WeiZiResult uploadAvatar(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return WeiZiResult.error("请选择要上传的图片");
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            return WeiZiResult.error("仅支持图片文件");
        }
        // 头像不需要大图，5MB 足够，也避免拖慢上传
        if (file.getSize() > 5L * 1024 * 1024) {
            return WeiZiResult.error("图片大小不能超过 5MB");
        }

        String objectName = imageUtils.uploadActorAvatar(file);
        if (objectName == null) {
            return WeiZiResult.error("头像上传失败，请稍后重试");
        }
        String url = imageUtils.getActorAvatarUrl(objectName);
        if (url == null) {
            return WeiZiResult.error("头像读取失败，请检查 MinIO 配置");
        }

        // 写回用户资料并刷新登录态缓存，否则右上角头像要等下次登录才变
        WeiZiResult result = userService.updateProfile(null, objectName);
        if (result == null || !result.isSuccess()) {
            // 图片已上传成功但资料没写回，此时返回 URL 会让用户误以为已保存
            return WeiZiResult.error("头像保存失败，请重试");
        }
        return WeiZiResult.success("头像已更新", url);
    }

    /**
     * 修改密码。
     *
     * <p>Service 层已实现完整的校验（原密码正确性、长度、不能与原密码相同）
     * 以及"改密后踢掉登录态强制重登"，这里只补一个 HTTP 入口并做二次确认校验。
     */
    @PostMapping("password")
    public WeiZiResult changePassword(@RequestBody @Validated ChangePasswordParam param) {
        if (param == null) {
            return WeiZiResult.error("参数不能为空");
        }
        if (!param.getNewPassword().equals(param.getConfirmPassword())) {
            return WeiZiResult.error("两次输入的新密码不一致");
        }
        return userService.changePassword(param.getOldPassword(), param.getNewPassword());
    }

    /** 登录名是否已存在（注册页实时校验用） */
    @GetMapping("check-username")
    public WeiZiResult checkUsername(@org.springframework.web.bind.annotation.RequestParam("username") String username) {
        boolean exists = userService.usernameExists(username);
        return WeiZiResult.success(exists);
    }
}
