package com.lvpb.scorpio.framework.excel.config;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.excel.constant.ExcelConstants;
import com.lvpb.scorpio.framework.excel.exception.ExcelReason;
import com.lvpb.scorpio.framework.excel.spi.ExcelMasker;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;

/**
 * crypto 在 classpath 且存在 DesensitizeService 时注册脱敏桥。本类不 import crypto 类型。
 *
 * @author lvpb
 */
@AutoConfiguration(beforeName = "com.lvpb.scorpio.framework.excel.config.ScorpioExcelAutoConfiguration")
@ConditionalOnClass(name = "com.lvpb.scorpio.framework.crypto.desensitize.DesensitizeService")
@ConditionalOnProperty(prefix = ExcelConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true",
        matchIfMissing = true)
public class ScorpioExcelCryptoBridgeConfiguration {

    private static final String DESENSITIZE_SERVICE = "com.lvpb.scorpio.framework.crypto.desensitize.DesensitizeService";

    /**
     * @param applicationContext 上下文
     * @return 脱敏桥
     */
    @Bean
    @ConditionalOnBean(type = DESENSITIZE_SERVICE)
    @ConditionalOnMissingBean(ExcelMasker.class)
    public ExcelMasker excelMasker(ApplicationContext applicationContext) {
        try {
            Class<?> type = Class.forName(DESENSITIZE_SERVICE);
            return new ReflectiveExcelMasker(applicationContext.getBean(type));
        } catch (ClassNotFoundException ex) {
            throw new FrameworkException(ExcelReason.EXCEL_MASK_REQUIRED, "DesensitizeService 不在 classpath", ex);
        }
    }
}
