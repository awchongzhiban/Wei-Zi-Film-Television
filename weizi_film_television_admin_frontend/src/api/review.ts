import { http } from "@/utils/http";
import { baseAdminUrlApi } from "@/api/utils";

type WeiZiResult<T = any> = {
  code: number;
  msg?: string;
  data?: T;
};

export const submitReview = (data?: object) => {
  return http.request<WeiZiResult>("post", baseAdminUrlApi("review/submit"), {
    data
  });
};

export const submitReviewBatch = (data?: object) => {
  return http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("review/submit/batch"),
    {
      data
    }
  );
};

export const approveReview = (data?: object) => {
  return http.request<WeiZiResult>("post", baseAdminUrlApi("review/approve"), {
    data
  });
};

export const approveReviewBatch = (data?: object) => {
  return http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("review/approve/batch"),
    {
      data
    }
  );
};

export const rejectReview = (data?: object) => {
  return http.request<WeiZiResult>("post", baseAdminUrlApi("review/reject"), {
    data
  });
};

export const rejectReviewBatch = (data?: object) => {
  return http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("review/reject/batch"),
    {
      data
    }
  );
};

export const remindReview = (data?: object) => {
  return http.request<WeiZiResult>("post", baseAdminUrlApi("review/remind"), {
    data
  });
};

export const getPendingReviewList = (params?: object) => {
  return http.request<WeiZiResult>(
    "get",
    baseAdminUrlApi("review/pending/list"),
    {
      params
    }
  );
};

export const getReviewDetail = (params?: object) => {
  return http.request<WeiZiResult>("get", baseAdminUrlApi("review/detail"), {
    params
  });
};

/** 审核历史（含已通过/已驳回） */
export const getReviewHistoryList = (params?: object) => {
  return http.request<WeiZiResult>(
    "get",
    baseAdminUrlApi("review/history/list"),
    {
      params
    }
  );
};

/** 审核统计 */
export const getReviewStatistics = (params?: object) => {
  return http.request<WeiZiResult>("get", baseAdminUrlApi("review/statistics"), {
    params
  });
};

/** 常用驳回原因 */
export const getRejectReasons = () => {
  return http.request<WeiZiResult<string[]>>(
    "get",
    baseAdminUrlApi("review/reject-reasons")
  );
};
