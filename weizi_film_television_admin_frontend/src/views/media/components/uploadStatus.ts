export const UploadStatus = {
  PENDING: "PENDING",
  HASHING: "HASHING",
  VERIFYING: "VERIFYING",
  UPLOADING: "UPLOADING",
  SUCCESS: "SUCCESS",
  FAILED: "FAILED",
  CANCELED: "CANCELED",
  MISSING: "MISSING"
} as const;

export type UploadStatusKey = (typeof UploadStatus)[keyof typeof UploadStatus];

// prettier-ignore
export const UploadStatusLabel: Record<UploadStatusKey, string> = { PENDING: "待上传", HASHING: "计算MD5中", VERIFYING: "校验中", UPLOADING: "上传中", SUCCESS: "上传成功", FAILED: "上传失败", CANCELED: "已取消", MISSING: "文件不存在，请重新选择" };
