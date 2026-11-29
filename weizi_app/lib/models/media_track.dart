/// 媒体轨道（音轨 / 字幕轨），对应后端 ContentMediaTrackVO。
class MediaTrack {
  final int? trackId;
  final int? contentId;
  final int? episodeId;
  final String? movieMd5;
  final String trackType; // AUDIO / SUBTITLE
  final String sourceType; // INTERNAL / EXTERNAL
  final int trackIndex;
  final String? languageCode;
  final String? languageName;
  final String? trackLabel;
  final String? displayName;
  final bool isDefault;
  final String? fileName;
  final String? fileUrl;
  final String? status;

  MediaTrack({
    this.trackId,
    this.contentId,
    this.episodeId,
    this.movieMd5,
    required this.trackType,
    this.sourceType = 'INTERNAL',
    this.trackIndex = 0,
    this.languageCode,
    this.languageName,
    this.trackLabel,
    this.displayName,
    this.isDefault = false,
    this.fileName,
    this.fileUrl,
    this.status,
  });

  bool get isSubtitle => trackType.toUpperCase() == 'SUBTITLE';
  bool get isAudio => trackType.toUpperCase() == 'AUDIO';

  /// 展示名称：优先用后端算好的 displayName，逐级回退，最后给个不为空的兜底
  String get label {
    final d = displayName?.trim();
    if (d != null && d.isNotEmpty) return d;
    final c = trackLabel?.trim();
    if (c != null && c.isNotEmpty) return c;
    final l = languageName?.trim();
    if (l != null && l.isNotEmpty) return l;
    final f = fileName?.trim();
    if (f != null && f.isNotEmpty) return f;
    return isSubtitle ? '字幕 $trackIndex' : '音轨 $trackIndex';
  }

  static int? _toInt(dynamic v) {
    if (v == null) return null;
    if (v is num) return v.toInt();
    return int.tryParse(v.toString());
  }

  factory MediaTrack.fromJson(Map<String, dynamic> json) {
    return MediaTrack(
      trackId: _toInt(json['trackId']),
      contentId: _toInt(json['contentId']),
      episodeId: _toInt(json['episodeId']),
      movieMd5: json['movieMd5']?.toString(),
      trackType: (json['trackType'] ?? '').toString(),
      sourceType: (json['sourceType'] ?? 'INTERNAL').toString(),
      trackIndex: _toInt(json['trackIndex']) ?? 0,
      languageCode: json['languageCode']?.toString(),
      languageName: json['languageName']?.toString(),
      trackLabel: json['trackLabel']?.toString(),
      displayName: json['displayName']?.toString(),
      isDefault: json['isDefault'] == true || json['isDefault'] == 1,
      fileName: json['fileName']?.toString(),
      fileUrl: json['fileUrl']?.toString(),
      status: json['status']?.toString(),
    );
  }

  /// 解析出可直接下载字幕内容的 URL。
  ///
  /// 这里刻意【不相信】后端返回的 fileUrl，原因有两个坑：
  ///
  /// 1. INTERNAL 轨道的 fileUrl 形如 `/api/admin/media-meta/subtitle/vtt/45`，
  ///    带了一个 `/api` 前缀；但后端并没有配置 servlet.context-path，
  ///    直接用这个路径会 404（除非前面有 Nginx 把 /api 剥掉）。
  /// 2. 外挂字幕补录的轨道 trackId 可能为 null，只有 MinIO 绝对 URL。
  ///
  /// 因此按以下优先级处理：
  /// - 有 trackId 且是 INTERNAL → 用 trackId 自己拼（最稳）
  /// - fileUrl 本身是 http(s) 绝对地址 → 直接用
  /// - 其余 → baseUrl + fileUrl
  String resolveDownloadUrl(String baseUrl) {
    final id = trackId;
    if (id != null && sourceType.toUpperCase() == 'INTERNAL') {
      return '$baseUrl/admin/media-meta/subtitle/vtt/$id';
    }

    final url = fileUrl;
    if (url == null || url.isEmpty) {
      return '';
    }
    if (url.startsWith('http://') || url.startsWith('https://')) {
      return url;
    }
    // 相对路径：拼上 baseUrl。同时去掉多余的 /api 前缀（后端没有 context-path）
    var path = url;
    if (path.startsWith('/api/')) {
      path = path.substring(4);
    }
    if (!path.startsWith('/')) path = '/$path';
    return '$baseUrl$path';
  }
}

/// 用户自定义（本地导入）的字幕记录。
///
/// 存的是 App 私有目录里的【副本路径】，而不是用户选中的原始路径——
/// 原因见 custom_subtitle_store.dart 的说明。
class CustomSubtitle {
  /// App 私有目录中的副本路径（稳定、可读）
  final String savedPath;

  /// 用户原始文件名（仅用于展示）
  final String displayName;

  /// 关联的影片 md5
  final String movieMd5;

  /// 导入时间
  final DateTime importedAt;

  CustomSubtitle({
    required this.savedPath,
    required this.displayName,
    required this.movieMd5,
    required this.importedAt,
  });

  Map<String, dynamic> toJson() => {
        'savedPath': savedPath,
        'displayName': displayName,
        'movieMd5': movieMd5,
        'importedAt': importedAt.millisecondsSinceEpoch,
      };

  static CustomSubtitle? fromJson(Map<String, dynamic>? json) {
    if (json == null) return null;
    final path = json['savedPath']?.toString();
    final md5 = json['movieMd5']?.toString();
    if (path == null || path.isEmpty || md5 == null) return null;

    final ts = json['importedAt'];
    DateTime when;
    if (ts is num) {
      when = DateTime.fromMillisecondsSinceEpoch(ts.toInt());
    } else {
      when = DateTime.now();
    }

    return CustomSubtitle(
      savedPath: path,
      displayName: (json['displayName'] ?? '自定义字幕').toString(),
      movieMd5: md5,
      importedAt: when,
    );
  }
}
