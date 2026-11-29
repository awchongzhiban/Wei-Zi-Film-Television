/// 影片（列表项）
class Movie {
  final int? movieId;
  final String movieName;
  final String movieMd5;
  final String? mainPoster;
  final bool isVip;
  final double ratingScore;
  final int ratingCount;
  final List<int> genreIdList;

  Movie({
    this.movieId,
    required this.movieName,
    required this.movieMd5,
    this.mainPoster,
    this.isVip = false,
    this.ratingScore = 0,
    this.ratingCount = 0,
    this.genreIdList = const [],
  });

  /// 后端字段可能是 String/int/double，这里统一安全转换
  static double _toDouble(dynamic v) {
    if (v == null) return 0;
    if (v is num) return v.toDouble();
    return double.tryParse(v.toString()) ?? 0;
  }

  static int _toInt(dynamic v) {
    if (v == null) return 0;
    if (v is num) return v.toInt();
    return int.tryParse(v.toString()) ?? 0;
  }

  factory Movie.fromJson(Map<String, dynamic> json) {
    return Movie(
      movieId: json['movieId'] is int
          ? json['movieId'] as int
          : int.tryParse(json['movieId']?.toString() ?? ''),
      movieName: (json['movieName'] ?? '').toString(),
      movieMd5: (json['movieMd5'] ?? '').toString(),
      mainPoster: json['mainPoster']?.toString(),
      isVip: json['isVip'] == true || json['isVip'] == 1,
      ratingScore: _toDouble(json['ratingScore']),
      ratingCount: _toInt(json['ratingCount']),
      genreIdList: (json['genreIdList'] as List<dynamic>?)
              ?.map((e) => _toInt(e))
              .where((e) => e > 0)
              .toList() ??
          const [],
    );
  }
}

/// 影片详情
class MovieDetail {
  final int? movieId;
  final String movieName;
  final String movieMd5;
  final String? mainPoster;
  final bool isVip;
  final List<String> genreNames;
  final String description;
  final List<String> images;
  final String? fileType;
  final double ratingScore;
  final int ratingCount;

  MovieDetail({
    this.movieId,
    required this.movieName,
    required this.movieMd5,
    this.mainPoster,
    this.isVip = false,
    this.genreNames = const [],
    this.description = '',
    this.images = const [],
    this.fileType,
    this.ratingScore = 0,
    this.ratingCount = 0,
  });

  factory MovieDetail.fromJson(Map<String, dynamic> json) {
    return MovieDetail(
      movieId: json['movieId'] is int
          ? json['movieId'] as int
          : int.tryParse(json['movieId']?.toString() ?? ''),
      movieName: (json['movieName'] ?? '').toString(),
      movieMd5: (json['movieMd5'] ?? '').toString(),
      mainPoster: json['mainPoster']?.toString(),
      isVip: json['isVip'] == true || json['isVip'] == 1,
      genreNames: (json['genreNameList'] as List<dynamic>?)
              ?.map((e) => e?.toString() ?? '')
              .where((e) => e.isNotEmpty)
              .toList() ??
          const [],
      description: (json['description'] ?? '').toString(),
      images: (json['images'] as List<dynamic>?)
              ?.map((e) => e?.toString() ?? '')
              .where((e) => e.isNotEmpty)
              .toList() ??
          const [],
      fileType: json['fileType']?.toString(),
      ratingScore: Movie._toDouble(json['ratingScore']),
      ratingCount: Movie._toInt(json['ratingCount']),
    );
  }
}

/// 演职员
class ActorCast {
  final String name;
  final String? roleName;
  final String? avatar;
  final String? roleType; // ACTOR / DIRECTOR

  ActorCast({
    required this.name,
    this.roleName,
    this.avatar,
    this.roleType,
  });

  factory ActorCast.fromJson(Map<String, dynamic> json) {
    return ActorCast(
      name: (json['name'] ?? '').toString(),
      roleName: json['roleName']?.toString(),
      avatar: json['avatar']?.toString(),
      roleType: json['roleType']?.toString(),
    );
  }
}

/// 观看记录（继续观看 / 观看历史）
class WatchItem {
  final int? movieId;
  final String movieName;
  final String movieMd5;
  final String? mainPoster;
  final bool isVip;
  final int progressSeconds;
  final int durationSeconds;
  final int percent;
  final String? lastWatchTime;

  WatchItem({
    this.movieId,
    required this.movieName,
    required this.movieMd5,
    this.mainPoster,
    this.isVip = false,
    this.progressSeconds = 0,
    this.durationSeconds = 0,
    this.percent = 0,
    this.lastWatchTime,
  });

  factory WatchItem.fromJson(Map<String, dynamic> json) {
    final p = Movie._toInt(json['percent']);
    final prog = Movie._toInt(json['progressSeconds']);
    final dur = Movie._toInt(json['durationSeconds']);
    return WatchItem(
      movieId: json['movieId'] is int
          ? json['movieId'] as int
          : int.tryParse(json['movieId']?.toString() ?? ''),
      movieName: (json['movieName'] ?? '').toString(),
      movieMd5: (json['movieMd5'] ?? '').toString(),
      mainPoster: json['mainPoster']?.toString(),
      isVip: json['isVip'] == true || json['isVip'] == 1,
      progressSeconds: prog,
      durationSeconds: dur,
      // 后端可能不返回 percent，这里自己算，避免显示 0
      percent: p > 0
          ? p
          : (dur > 0 ? (prog * 100 ~/ dur).clamp(0, 100) : 0),
      lastWatchTime: json['lastWatchTime']?.toString(),
    );
  }
}

/// 影片类型（筛选用）
class Genre {
  final int genreId;
  final String genreName;
  final int movieCount;

  Genre({
    required this.genreId,
    required this.genreName,
    this.movieCount = 0,
  });

  factory Genre.fromJson(Map<String, dynamic> json) {
    return Genre(
      genreId: Movie._toInt(json['genreId']),
      genreName: (json['genreName'] ?? '').toString(),
      movieCount: Movie._toInt(json['movieCount']),
    );
  }
}
