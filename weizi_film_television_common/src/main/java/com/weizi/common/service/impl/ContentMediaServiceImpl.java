package com.weizi.common.service.impl;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.weizi.common.domain.po.ContentMediaPO;
import com.weizi.common.mapper.ContentMediaMapper;
import com.weizi.common.service.ContentMediaService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class ContentMediaServiceImpl implements ContentMediaService {

    private final ContentMediaMapper contentMediaMapper;

    public ContentMediaServiceImpl(ContentMediaMapper contentMediaMapper) {
        this.contentMediaMapper = contentMediaMapper;
    }

    @Override
    public List<String> listMovieMd5(Long ownerId, String ownerType) {
        if (ownerId == null || StrUtil.isBlank(ownerType)) {
            return new ArrayList<>();
        }
        return contentMediaMapper.selectMovieMd5ByOwner(ownerType, ownerId);
    }

    @Override
    public List<Long> listOwnerIdsByMovieMd5(String ownerType, String movieMd5) {
        if (StrUtil.isBlank(ownerType) || StrUtil.isBlank(movieMd5)) {
            return new ArrayList<>();
        }
        return contentMediaMapper.selectOwnerIdsByMovieMd5(ownerType, movieMd5);
    }

    @Override
    public void syncMovieMd5(Long ownerId, String ownerType, List<String> movieMd5List) {
        if (ownerId == null || StrUtil.isBlank(ownerType)) {
            return;
        }
        contentMediaMapper.deleteByOwner(ownerType, ownerId);
        if (ObjectUtil.isEmpty(movieMd5List)) {
            return;
        }
        Set<String> seen = new LinkedHashSet<>();
        List<ContentMediaPO> rows = new ArrayList<>();
        int order = 0;
        for (String md5 : movieMd5List) {
            if (StrUtil.isBlank(md5)) {
                continue;
            }
            String trimmed = md5.trim();
            if (!seen.add(trimmed)) {
                continue;
            }
            ContentMediaPO po = new ContentMediaPO();
            po.setOwnerType(ownerType);
            po.setOwnerId(ownerId);
            po.setMovieMd5(trimmed);
            po.setAssetRole(ContentMediaPO.ROLE_VIDEO);
            po.setSortOrder(order++);
            po.setStatus(ContentMediaPO.STATUS_ENABLED);
            rows.add(po);
        }
        if (!rows.isEmpty()) {
            contentMediaMapper.batchInsert(rows);
        }
    }

    @Override
    public void deleteByOwner(Long ownerId, String ownerType) {
        if (ownerId == null || StrUtil.isBlank(ownerType)) {
            return;
        }
        contentMediaMapper.deleteByOwner(ownerType, ownerId);
    }
}
