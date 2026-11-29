package com.weizi.common.annotation.validation;

import javax.validation.ConstraintValidator;
import javax.validation.ConstraintValidatorContext;

import com.weizi.common.annotation.ValidFileType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Slf4j
public class FileTypeValidator implements ConstraintValidator<ValidFileType, String> {
    @Value("${app.allowed-file-types}")
    private List<String> allowedFileTypes;

    @Override
    public void initialize(ValidFileType constraintAnnotation) {
        // 这里因为是直接从配置文件获取到数据，所以不用初始化
    }

    @Override
    public boolean isValid(String fileType, ConstraintValidatorContext context) {
log.info("fileType:{}",fileType);
        log.info("allowedFileTypes:{}",allowedFileTypes);
        return allowedFileTypes.contains(fileType.toLowerCase());
    }
}

