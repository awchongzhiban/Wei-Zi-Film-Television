import 'package:dio/dio.dart';

import '../models/media_track.dart';
import 'api_client.dart';

/// 播放选项（对应后端 ContentPlaybackOptionVO）
class PlaybackOptions {
  final int? contentId;
  final int? episodeId;
  final bool playable;
  final String reason;
  final List<String> movieMd5List;
  final List<MediaTrack> audioTracks;
  final List<MediaTrack> subtitleTracks;
  final String? contentType;
  final String? contentTitle;
  final bool isVipOnly;
  final int trialSeconds;
  final String? maxSourceResolution;

  PlaybackOptions({
    this.contentId,
    this.episodeId,
    this.playable = false,
    this.reason = '',
    this.movieMd5List = const [],
    this.audioTracks = const [],
    this.subtitleTracks = const [],
    this.contentType,
    this.contentTitle,
    this.isVipOnly = false,
    this.trialSeconds = 0,
    this.maxSourceResolution,
  });

  factory PlaybackOptions.fromJson(Map<String, dynamic> json) {
    List<MediaTrack> parseTracks(String key) {
      final raw = json[key];
      if (raw is! List) return const [];
      return raw
          .map((e) => MediaTrack.fromJson(e as Map<String, dynamic>))
          .toList();
    }

    final md5s = (json['movieMd5List'] as List<dynamic>?)
            ?.map((e) => e?.toString() ?? '')
            .where((e) => e.isNotEmpty)
            .toList() ??
        const [];

    return PlaybackOptions(
      contentId: json['contentId'] is int
          ? json['contentId'] as int
          : int.tryParse(json['contentId']?.toString() ?? ''),
      episodeId: json['episodeId'] is int
          ? json['episodeId'] as int
          : int.tryParse(json['episodeId']?.toString() ?? ''),
      playable: json['playable'] == true,
      reason: (json['reason'] ?? '').toString(),
      movieMd5List: md5s,
      audioTracks: parseTracks('audioTracks'),
      subtitleTracks: parseTracks('subtitleTracks'),
      contentType: json['contentType']?.toString(),
      contentTitle: json['contentTitle']?.toString(),
      isVipOnly: json['isVipOnly'] == true,
      trialSeconds: (json['trialSeconds'] is num)
          ? (json['trialSeconds'] as num).toInt()
          : int.tryParse(json['trialSeconds']?.toString() ?? '') ?? 0,
      maxSourceResolution: json['maxSourceResolution']?.toString(),
    );
  }
}

/// 媒体相关接口：播放选项 + 字幕下载
class MediaApi {
  MediaApi._();

  /// 获取播放选项（音轨 / 字幕轨 / 是否可播放等）
  ///
  /// 注意：要用 `/user/` 这个（免登录），
  /// `/admin/media-meta/playback/options` 需要后台鉴权，App 端用不了。
  static Future<ApiResult<PlaybackOptions>> playbackOptions(
      String movieMd5) async {
    final res = await ApiClient.get<Map<String, dynamic>>(
      '/user/media/playback/options',
      query: {'movieMd5': movieMd5},
    );
    if (!res.isSuccess || res.data == null) {
      return ApiResult(code: res.code, msg: res.msg);
    }
    return ApiResult(
        code: 200, msg: '', data: PlaybackOptions.fromJson(res.data!));
  }

  /// 下载字幕文本内容（VTT / SRT 原文）。
  ///
  /// 用 ResponseType.plain，因为接口返回的是裸文本而不是 JSON。
  static Future<ApiResult<String>> downloadSubtitleText(String url) async {
    if (url.isEmpty) {
      return ApiResult(code: -1, msg: '字幕地址为空');
    }
    final res = await ApiClient.getWith<String>(
      url,
      responseType: ResponseType.plain,
    );
    if (!res.isSuccess || res.data == null) {
      return ApiResult(code: res.code, msg: res.msg);
    }
    return ApiResult(code: 200, msg: '', data: res.data);
  }
}
