import { defineStore } from "pinia";
import { store } from "@/store";
import type { ListItem, TabItem } from "@/layout/components/notice/data";
import {
  NoticeItemType,
  NoticeLevel,
  NoticeTabKey
} from "@/layout/components/notice/data";
import {
  getAdminNotifications,
  markAdminNotificationRead,
  markAllAdminNotificationRead,
  type AdminNotification
} from "@/api/adminNotification";
import { getToken } from "@/utils/auth";

type UploadNoticePayload = {
  id: string;
  title: string;
  progress: number;
  statusText: string;
  detail?: string;
  targetPath?: string;
  targetQuery?: string;
};

type UploadNoticeWithUpdate = ListItem & {
  updatedAt: number;
  noticeId: string;
};

type AdminNoticeWithUpdate = ListItem & {
  updatedAt: number;
  notificationId: string;
};

function nowText() {
  return new Date().toLocaleString();
}

function mapUploadLevel(statusText: string): NoticeLevel {
  if (statusText.includes("成功")) return NoticeLevel.SUCCESS;
  if (statusText.includes("失败")) return NoticeLevel.DANGER;
  if (statusText.includes("取消")) return NoticeLevel.WARNING;
  if (statusText.includes("上传中")) return NoticeLevel.PRIMARY;
  return NoticeLevel.INFO;
}

function mapAdminLevel(level?: string): NoticeLevel {
  const value = (level || "INFO").toUpperCase();
  if (value === "SUCCESS") return NoticeLevel.SUCCESS;
  if (value === "WARNING") return NoticeLevel.WARNING;
  if (value === "ERROR" || value === "DANGER") return NoticeLevel.DANGER;
  return NoticeLevel.INFO;
}

function toListItemFromAdminNotice(
  item: AdminNotification
): AdminNoticeWithUpdate {
  const read = !!item.isRead;
  return {
    id: String(item.notificationId),
    notificationId: String(item.notificationId),
    avatar: "",
    title: item.title,
    datetime: item.createTime || nowText(),
    type: NoticeItemType.ADMIN,
    description: item.content || "",
    status: mapAdminLevel(item.level),
    extra: read ? "已读" : "未读",
    isRead: read,
    targetPath: item.targetPath,
    targetQuery: item.targetQuery,
    updatedAt: Date.now()
  };
}

const MAX_WS_RETRY_COUNT = 8;

export const useNoticeStore = defineStore({
  id: "weizi-notice",
  state: () => ({
    uploadNoticeMap: {} as Record<string, UploadNoticeWithUpdate>,
    adminNoticeMap: {} as Record<string, AdminNoticeWithUpdate>,
    noticeWsConnected: false,
    ws: null as WebSocket | null,
    reconnectTimer: null as ReturnType<typeof setTimeout> | null,
    wsRetryCount: 0
  }),
  getters: {
    uploadNoticeList(state): ListItem[] {
      return Object.values(state.uploadNoticeMap)
        .sort((a, b) => b.updatedAt - a.updatedAt)
        .map(({ updatedAt: _t, noticeId: _id, ...rest }) => rest);
    },
    adminNoticeList(state): ListItem[] {
      return Object.values(state.adminNoticeMap)
        .sort((a, b) => b.updatedAt - a.updatedAt)
        .map(({ updatedAt: _t, notificationId: _id, ...rest }) => rest);
    },
    adminUnreadCount(state): number {
      return Object.values(state.adminNoticeMap).filter(i => !i.isRead).length;
    },
    tabs(): TabItem[] {
      return [
        {
          key: NoticeTabKey.ADMIN,
          name: "管理员通知",
          list: this.adminNoticeList
        },
        {
          key: NoticeTabKey.UPLOAD,
          name: "上传任务",
          list: this.uploadNoticeList
        }
      ];
    },
    total(): number {
      return this.adminUnreadCount;
    }
  },
  actions: {
    upsertAdminNotice(item: AdminNotification) {
      const mapped = toListItemFromAdminNotice(item);
      this.adminNoticeMap[mapped.notificationId] = mapped;
    },
    async loadAdminNotices(onlyUnread = false, limit = 50) {
      const res = await getAdminNotifications({ onlyUnread, limit });
      if (res.code !== 200 || !res.data) {
        return;
      }
      const nextMap: Record<string, AdminNoticeWithUpdate> = {};
      res.data.forEach(item => {
        const mapped = toListItemFromAdminNotice(item);
        nextMap[mapped.notificationId] = mapped;
      });
      this.adminNoticeMap = nextMap;
    },
    async markAdminRead(id?: string) {
      if (!id) return;
      const numericId = Number(id);
      if (!Number.isFinite(numericId)) return;
      const res = await markAdminNotificationRead(numericId);
      if (res.code === 200 && this.adminNoticeMap[id]) {
        this.adminNoticeMap[id].isRead = true;
        this.adminNoticeMap[id].extra = "已读";
        this.adminNoticeMap[id].updatedAt = Date.now();
      }
    },
    async markAllAdminRead() {
      const res = await markAllAdminNotificationRead();
      if (res.code !== 200) {
        return;
      }
      Object.keys(this.adminNoticeMap).forEach(id => {
        this.adminNoticeMap[id].isRead = true;
        this.adminNoticeMap[id].extra = "已读";
        this.adminNoticeMap[id].updatedAt = Date.now();
      });
    },
    connectAdminNoticeWs() {
      this.disconnectAdminNoticeWs();
      const token = getToken()?.token;
      if (!token) {
        return;
      }
      const protocol = window.location.protocol === "https:" ? "wss" : "ws";
      // 走 /api 代理路径，与 REST 接口一致。多数部署仅代理 /api（含 WebSocket 升级头），
      // 直接访问 /admin/notification/ws 会落到前端静态服务而非后端，导致握手失败。
      const wsUrl = `${protocol}://${window.location.host}/api/admin/notification/ws?token=${encodeURIComponent(token)}`;
      const ws = new WebSocket(wsUrl);
      this.ws = ws;

      ws.onopen = () => {
        this.noticeWsConnected = true;
        this.wsRetryCount = 0;
      };
      ws.onmessage = event => {
        try {
          const payload = JSON.parse(event.data || "{}");
          if (payload.type === "adminNotification" && payload.data) {
            this.upsertAdminNotice(payload.data as AdminNotification);
          }
        } catch {
          // ignore invalid ws message
        }
      };
      ws.onclose = () => {
        this.noticeWsConnected = false;
        this.ws = null;
        if (!getToken()?.token) {
          return;
        }
        if (this.wsRetryCount >= MAX_WS_RETRY_COUNT) {
          return;
        }
        this.wsRetryCount += 1;
        const delay = Math.min(2000 * this.wsRetryCount, 15000);
        this.reconnectTimer = setTimeout(() => {
          this.connectAdminNoticeWs();
        }, delay);
      };
      ws.onerror = () => {
        this.noticeWsConnected = false;
      };
    },
    disconnectAdminNoticeWs() {
      if (this.reconnectTimer) {
        clearTimeout(this.reconnectTimer);
        this.reconnectTimer = null;
      }
      if (this.ws) {
        this.ws.close();
        this.ws = null;
      }
      this.noticeWsConnected = false;
      this.wsRetryCount = 0;
    },
    upsertUploadNotice(payload: UploadNoticePayload) {
      this.uploadNoticeMap[payload.id] = {
        noticeId: payload.id,
        avatar: "",
        title: payload.title,
        datetime: nowText(),
        type: NoticeItemType.UPLOAD,
        description: payload.detail || `当前进度 ${payload.progress}%`,
        status: mapUploadLevel(payload.statusText),
        extra: payload.statusText,
        targetPath: payload.targetPath || "/media/upload-task",
        targetQuery: payload.targetQuery,
        updatedAt: Date.now()
      };
    },
    removeUploadNotice(id: string) {
      const { [id]: _removed, ...rest } = this.uploadNoticeMap;
      this.uploadNoticeMap = rest;
    }
  }
});

export function useNoticeStoreHook() {
  return useNoticeStore(store);
}
