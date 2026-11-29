package com.weizi.common.mapper;

import com.weizi.common.domain.po.MediaLanguagePO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface MediaLanguageMapper extends BaseMapperX<MediaLanguagePO> {
    List<MediaLanguagePO> selectLanguageList(@Param("languageCode") String languageCode,
                                             @Param("languageName") String languageName,
                                             @Param("enabled") Boolean enabled);
}

