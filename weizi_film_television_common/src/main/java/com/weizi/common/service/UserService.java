package com.weizi.common.service;

import com.weizi.common.domain.dto.dataParam.UserLoginParam;
import com.weizi.common.domain.dto.dataParam.UserRegisterParam;
import com.weizi.common.domain.vo.LoginUserVO;
import com.weizi.common.response.WeiZiResult;

public interface UserService {

    /** 注册 */
    WeiZiResult register(UserRegisterParam param);

    /** 登录，成功返回 token */
    WeiZiResult login(UserLoginParam param);

    /** 登出 */
    WeiZiResult logout();

    /** 获取当前登录用户信息 */
    WeiZiResult profile();

    /** 修改昵称/头像 */
    WeiZiResult updateProfile(String nickname, String avatar);

    /** 修改密码 */
    WeiZiResult changePassword(String oldPassword, String newPassword);

    /** 登录名是否已存在（注册页实时校验） */
    boolean usernameExists(String username);

    /**
     * 获取当前登录用户 ID（未登录返回 null）。
     * 供业务层（收藏/历史/评论/评分/弹幕）调用。
     */
    Long currentUserId();

    /** 获取当前登录用户（未登录返回 null） */
    LoginUserVO currentUser();
}
