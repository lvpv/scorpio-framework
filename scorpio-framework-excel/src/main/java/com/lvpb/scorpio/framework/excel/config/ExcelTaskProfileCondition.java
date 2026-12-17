package com.lvpb.scorpio.framework.excel.config;

import com.lvpb.scorpio.framework.excel.constant.ExcelConstants;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * {@code scorpio.excel.profile=task}（忽略大小写）。缺省与空白都不是 task。
 *
 * @author lvpb
 * @since 2026-12-16
 */
public final class ExcelTaskProfileCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        String profile = context.getEnvironment().getProperty(ExcelConstants.CONFIG_PREFIX + ".profile");
        return ExcelProfileSupport.isTask(profile);
    }
}
