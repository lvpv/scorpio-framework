package com.lvpb.scorpio.framework.excel.config;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.core.env.Environment;

/**
 * 废弃键检查。不看 enabled，配置出现即启动失败。
 *
 * @author lvpb
 */
@AutoConfiguration
public class ScorpioExcelLegacyKeyConfiguration {

    /**
     * @param environment 环境
     */
    public ScorpioExcelLegacyKeyConfiguration(Environment environment) {
        ExcelProfileSupport.rejectLegacyKeys(environment);
    }
}
