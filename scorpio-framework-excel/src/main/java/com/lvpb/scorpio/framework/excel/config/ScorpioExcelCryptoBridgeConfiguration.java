package com.lvpb.scorpio.framework.excel.config;

import com.lvpb.scorpio.framework.crypto.desensitize.DesensitizeService;
import com.lvpb.scorpio.framework.excel.constant.ExcelConstants;
import com.lvpb.scorpio.framework.excel.spi.ExcelMasker;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * crypto 在场时注册脱敏桥（类型仅出现在本条件配置内）。
 *
 * @author lvpb
 * @since 2026-12-16
 */
@AutoConfiguration(beforeName = "com.lvpb.scorpio.framework.excel.config.ScorpioExcelAutoConfiguration")
@ConditionalOnClass(DesensitizeService.class)
@ConditionalOnProperty(prefix = ExcelConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true",
        matchIfMissing = true)
public class ScorpioExcelCryptoBridgeConfiguration {

    /**
     * @param desensitizeService crypto 脱敏门面
     * @return 脱敏桥
     */
    @Bean
    @ConditionalOnBean(DesensitizeService.class)
    @ConditionalOnMissingBean(ExcelMasker.class)
    public ExcelMasker excelMasker(DesensitizeService desensitizeService) {
        return desensitizeService::desensitize;
    }
}
