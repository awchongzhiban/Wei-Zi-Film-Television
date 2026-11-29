import { http } from "@/utils/http";
import { baseAdminUrlApi } from "@/api/utils";

type Result<T = any> = {
  code: number;
  data?: T;
  msg?: string;
};

export type TranscodeTask = {
  movieMd5: string;
  objectName: string;
  adminId: number;
  priority: number;
  status: string;
  progress: number;
  message: string;
  createTime: number;
  updateTime: number;
  processedSeconds?: number | null;
  totalSeconds?: number | null;
  etaSeconds?: number | null;
  isPlayer?: boolean;
};

export const getMyTranscodeTasks = () => {
  return http.request<Result<TranscodeTask[]>>(
    "get",
    baseAdminUrlApi("transcode/my/list")
  );
};

export const getAllTranscodeTasks = () => {
  return http.request<Result<TranscodeTask[]>>(
    "get",
    baseAdminUrlApi("transcode/all/list")
  );
};

export const updateTranscodePriority = (
  movieMd5: string,
  priority: number,
  preempt = true
) => {
  return http.request<Result>(
    "post",
    baseAdminUrlApi(`transcode/priority?preempt=${preempt}`),
    {
      data: { movieMd5, priority }
    }
  );
};

export const pauseTranscodeTask = (movieMd5: string) => {
  return http.request<Result>(
    "post",
    baseAdminUrlApi(`transcode/pause?movieMd5=${movieMd5}`)
  );
};

export const resumeTranscodeTask = (movieMd5: string) => {
  return http.request<Result>(
    "post",
    baseAdminUrlApi(`transcode/resume?movieMd5=${movieMd5}`)
  );
};
