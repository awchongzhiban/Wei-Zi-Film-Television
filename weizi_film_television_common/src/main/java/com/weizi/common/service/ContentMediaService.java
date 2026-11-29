package com.weizi.common.service;

import java.util.List;

/**
 * 内容媒体资源（视频/预告）与 内容/剧集 的绑定关系管理。
 */
public interface ContentMediaService {

    List<String> listMovieMd5(Long ownerId, String ownerType);

    List<Long> listOwnerIdsByMovieMd5(String ownerType, String movieMd5);

    /**
     * 用传入的 movieMd5 列表全量覆盖某个 owner 的 VIDEO 绑定（按列表顺序作为 sort_order）。
     * 传入 null 表示不改动既有绑定；传入空列表表示清空绑定。
     */
    void syncMovieMd5(Long ownerId, String ownerType, List<String> movieMd5List);

    void deleteByOwner(Long ownerId, String ownerType);
}
