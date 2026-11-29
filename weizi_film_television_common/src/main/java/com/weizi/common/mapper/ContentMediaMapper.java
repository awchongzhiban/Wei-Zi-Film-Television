package com.weizi.common.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.weizi.common.domain.po.ContentMediaPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ContentMediaMapper extends BaseMapper<ContentMediaPO> {

    List<String> selectMovieMd5ByOwner(@Param("ownerType") String ownerType, @Param("ownerId") Long ownerId);

    List<Long> selectOwnerIdsByMovieMd5(@Param("ownerType") String ownerType, @Param("movieMd5") String movieMd5);

    void deleteByOwner(@Param("ownerType") String ownerType, @Param("ownerId") Long ownerId);

    void batchInsert(@Param("list") List<ContentMediaPO> list);
}
