package com.weizi;

import com.weizi.common.domain.vo.list.ContentPlaybackOptionVO;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.MediaMetaService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户前台播放能力接口。
 * 路径在 /user/** 下，继承 SecurityConfig 的 permitAll 策略，允许未登录用户访问。
 */
@RestController
@RequestMapping("user/media")
public class UserMediaController {

    private final MediaMetaService mediaMetaService;

    public UserMediaController(MediaMetaService mediaMetaService) {
        this.mediaMetaService = mediaMetaService;
    }

    /**
     * 按 movieMd5 获取播放能力（字幕/音轨/可播放状态）。
     * 用户前台播放器直接传入影片 md5 即可，无需 contentId/episodeId。
     */
    @GetMapping("playback/options")
    public WeiZiResult getPlaybackOptions(@RequestParam("movieMd5") String movieMd5) {
        ContentPlaybackOptionVO vo = mediaMetaService.getPlaybackOptionsByMovieMd5(movieMd5);
        if (vo == null) {
            return WeiZiResult.error("未找到该影片的播放信息");
        }
        return WeiZiResult.success(vo);
    }
}
