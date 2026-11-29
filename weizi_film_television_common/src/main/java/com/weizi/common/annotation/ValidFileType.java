package com.weizi.common.annotation;

import com.weizi.common.annotation.validation.FileTypeValidator;

import javax.validation.Constraint;
import javax.validation.Payload;
import java.lang.annotation.*;

import static java.lang.annotation.ElementType.*;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

@Target({ METHOD, FIELD, ANNOTATION_TYPE, CONSTRUCTOR, PARAMETER, TYPE_USE })
@Retention(RUNTIME)
@Documented
@Constraint(validatedBy = FileTypeValidator.class)
public @interface ValidFileType {
    String message() default "视频文件类型不符合规定";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}

