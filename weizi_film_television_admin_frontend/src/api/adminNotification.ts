import { http } from "@/utils/http";
import { baseAdminUrlApi } from "@/api/utils";

type Result<T = any> = {
  code: number;
  data?: T;
  msg?: string;
};

export type AdminNotification = {
  notificationId: number;
  title: string;
  content?: string;
  level?: string;
  eventType?: string;
  audienceScope?: string;
  targetPath?: string;
  targetQuery?: string;
  relatedType?: string;
  relatedId?: string;
  isRead?: boolean;
  readTime?: string;
  createTime?: string;
};

export const getAdminNotifications = (params?: {
  onlyUnread?: boolean;
  limit?: number;
}) => {
  return http.request<Result<AdminNotification[]>>(
    "get",
    baseAdminUrlApi("notification/list"),
    { params }
  );
};

export const markAdminNotificationRead = (notificationId: number) => {
  return http.request<Result>(
    "post",
    baseAdminUrlApi("notification/markRead"),
    { params: { notificationId } }
  );
};

export const markAllAdminNotificationRead = () => {
  return http.request<Result>(
    "post",
    baseAdminUrlApi("notification/markAllRead")
  );
};
