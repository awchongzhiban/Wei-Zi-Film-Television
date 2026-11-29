export enum NoticeTabKey {
  UPLOAD = "UPLOAD",
  ADMIN = "ADMIN"
}

export enum NoticeItemType {
  UPLOAD = "UPLOAD",
  SYSTEM = "SYSTEM",
  ADMIN = "ADMIN"
}

export enum NoticeLevel {
  PRIMARY = "primary",
  SUCCESS = "success",
  WARNING = "warning",
  INFO = "info",
  DANGER = "danger"
}

export interface ListItem {
  id?: string;
  avatar: string;
  title: string;
  datetime: string;
  type: NoticeItemType;
  description: string;
  isRead?: boolean;
  targetPath?: string;
  targetQuery?: string;
  status?: NoticeLevel;
  extra?: string;
}

export interface TabItem {
  key: NoticeTabKey;
  name: string;
  list: ListItem[];
}
