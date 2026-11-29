import request from "@/utils/request";

/**
 * 演职员 / 人物接口（用户端公开接口，无需登录）。
 */

/** 人物信息 */
export interface ActorInfo {
  actorId: number;
  name: string;
  nameEn?: string;
  nameAlias?: string;
  gender?: string;
  birthday?: string;
  birthplace?: string;
  biography?: string;
  avatarUrl?: string;
  contentCount?: number;
  /** 在某一内容下的身份：DIRECTOR/ACTOR/WRITER/PRODUCER */
  roleType?: string;
  /** 在该内容中饰演的角色名 */
  characterName?: string;
}

/** 人物作品条目 */
export interface ActorWork {
  contentId: number;
  title: string;
  contentType: string;
  releaseYear?: number;
  mainPosterUrl?: string;
  roleType?: string;
  characterName?: string;
}

/** 人物列表查询参数 */
export interface ActorQuery {
  name?: string;
  /** 身份筛选：DIRECTOR / ACTOR / WRITER / PRODUCER */
  roleType?: string;
  /** contentCount=按作品数(热门) / name=按姓名 / 空=后台权重 */
  orderBy?: string;
  pageNum?: number;
  pageSize?: number;
}

/** 人物列表（分页） */
export function getActorPage(params: ActorQuery) {
  return request({
    url: "/metadata/actor/page",
    method: "get",
    params
  });
}

/** 人物详情 */
export function getActorDetail(actorId: number) {
  return request({
    url: "/metadata/actor/detail",
    method: "get",
    params: { actorId }
  });
}

/** 人物作品列表，roleType 可过滤身份（DIRECTOR/ACTOR/WRITER/PRODUCER） */
export function getActorWorks(actorId: number, roleType?: string) {
  return request({
    url: "/metadata/actor/contents",
    method: "get",
    params: { actorId, roleType }
  });
}

/**
 * 某内容的演职员表。
 * contentId 与 movieMd5 二选一；影片详情页传 movieMd5 即可。
 */
export function getContentActors(params: {
  contentId?: number;
  movieMd5?: string;
}) {
  return request({
    url: "/metadata/content/actors",
    method: "get",
    params
  });
}
