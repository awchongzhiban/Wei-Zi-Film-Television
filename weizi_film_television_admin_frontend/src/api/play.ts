import { http } from "@/utils/http";

type WeiZiResult<T = any> = {
  code: number;
  msg?: string;
  data?: T;
};

export const issuePlaySession = (data?: object) => {
  return http.request<WeiZiResult>("post", "/api/user/play/session/issue", {
    data
  });
};

export const checkPlaySession = (params?: object) => {
  return http.request<WeiZiResult>("get", "/api/user/play/session/check", {
    params
  });
};
