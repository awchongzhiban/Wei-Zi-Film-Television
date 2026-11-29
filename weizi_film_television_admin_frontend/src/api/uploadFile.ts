import { http } from "@/utils/http";
import { baseAdminUrlApi } from "@/api/utils";

type Result<T = any> = {
  code: number;
  data?: T;
  msg?: string;
  message?: string;
};

export type VerifyFileInfoParam = {
  fileName: string;
  fileType: string;
  fileSize: number;
  movieMd5: string;
  movieShardTotal: number;
  audioTrackKeyword?: string;
  subtitleLanguageId?: number;
  /** 媒体库类型：MOVIE / TV */
  mediaType?: "MOVIE" | "TV";
  /** 相对媒体根目录路径；不传时后端默认 movieMd5.fileType */
  relativePath?: string;
  /** 季号，电影可为空 */
  seasonNo?: number;
  /** 集号，电影可为空 */
  episodeNo?: number;
  /** Jellyfin ItemId，可为空 */
  jellyfinItemId?: string;
};

export type VerifyFileInfoResult = {
  isExist: boolean;
  isUpload: boolean;
  movieId: number;
  movieIndex: number;
};

type UploadFailReason =
  | "BIZ_FAIL"
  | "HTTP_FAIL"
  | "NETWORK_FAIL"
  | "ABORTED"
  | "UNKNOWN";

export type UploadRequestResult<T = any> = {
  ok: boolean;
  code: number;
  data?: T;
  message: string;
  retriable: boolean;
  reason?: UploadFailReason;
  httpStatus?: number;
};

function normalizeUploadError(error: any): UploadRequestResult {
  const status = error?.response?.status;
  const msg =
    error?.response?.data?.msg ||
    error?.response?.data?.message ||
    error?.message ||
    "upload failed";

  if (error?.name === "CanceledError" || error?.code === "ERR_CANCELED") {
    return {
      ok: false,
      code: -2,
      message: "upload canceled",
      retriable: true,
      reason: "ABORTED"
    };
  }

  if (typeof status === "number") {
    return {
      ok: false,
      code: error?.response?.data?.code ?? status,
      message: msg,
      retriable: status >= 500 || status === 429,
      reason: "HTTP_FAIL",
      httpStatus: status
    };
  }

  if (error?.code === "ERR_NETWORK") {
    return {
      ok: false,
      code: -1,
      message: "network error",
      retriable: true,
      reason: "NETWORK_FAIL"
    };
  }

  return {
    ok: false,
    code: -3,
    message: msg,
    retriable: true,
    reason: "UNKNOWN"
  };
}

/** 上传前校验文件信息并获取movieId/movieIndex */
export const verifyFileNameAndTypeAndGetFileId = (
  data: VerifyFileInfoParam
) => {
  return http.request<Result<VerifyFileInfoResult>>(
    "post",
    baseAdminUrlApi("upload/uploadMovie/verifyFileNameAndTypeAndGetFileId"),
    { data },
    { timeout: 60000 }
  );
};

/** 分片上传（断点续传）：失败也返回结构化结果 */
export const breakpointUpload = async (
  data: FormData
): Promise<UploadRequestResult> => {
  try {
    const res = await http.request<Result>(
      "post",
      baseAdminUrlApi("upload/uploadMovie/breakpointUpload"),
      { data },
      { timeout: 0 }
    );

    if (Number(res?.code) === 200) {
      return {
        ok: true,
        code: res.code,
        data: res.data,
        message: res.msg || res.message || "ok",
        retriable: false
      };
    }

    return {
      ok: false,
      code: res?.code ?? -4,
      data: res?.data,
      message: res?.msg || res?.message || "biz failed",
      retriable: false,
      reason: "BIZ_FAIL"
    };
  } catch (error) {
    return normalizeUploadError(error);
  }
};

/** 删除已上传（或部分上传）的电影文件 */
export const removeFile = (data: FormData) => {
  return http.request<Result>(
    "post",
    baseAdminUrlApi("upload/removeMovieFile"),
    {
      data
    },
    { timeout: 60000 }
  );
};

export type TranscodeProgressResult = {
  movieMd5: string;
  status: "NONE" | "QUEUED" | "RUNNING" | "RETRY" | "DONE" | "FAILED";
  progress: number;
  message: string;
  updateTime?: number;
};

export const getTranscodeProgress = (movieMd5: string) => {
  return http.request<Result<TranscodeProgressResult>>(
    "get",
    baseAdminUrlApi("movie/transcode/progress"),
    {
      params: { movieMd5 }
    }
  );
};
