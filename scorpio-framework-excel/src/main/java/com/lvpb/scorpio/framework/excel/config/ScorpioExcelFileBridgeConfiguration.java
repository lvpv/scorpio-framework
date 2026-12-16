package com.lvpb.scorpio.framework.excel.config;

import com.lvpb.scorpio.framework.excel.constant.ExcelConstants;
import com.lvpb.scorpio.framework.excel.spi.ExcelFileChannel;
import com.lvpb.scorpio.framework.excel.spi.FileServiceExcelChannel;
import com.lvpb.scorpio.framework.file.service.FileService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * file 在场时的 ExcelFileChannel 桥。task 档要求 file profile 为 library 或 ops。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@AutoConfiguration(afterName = "com.lvpb.scorpio.framework.file.config.ScorpioFileAutoConfiguration",
        beforeName = "com.lvpb.scorpio.framework.excel.config.ScorpioExcelAutoConfiguration")
@ConditionalOnClass(name = "com.lvpb.scorpio.framework.file.service.FileService")
@ConditionalOnProperty(prefix = ExcelConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true",
        matchIfMissing = true)
public class ScorpioExcelFileBridgeConfiguration {

    /**
     * @param fileService 文件门面
     * @param environment 环境（读 excel / file profile）
     * @return 通道桥
     */
    @Bean
    @ConditionalOnBean(FileService.class)
    @ConditionalOnMissingBean(ExcelFileChannel.class)
    public ExcelFileChannel fileServiceExcelChannel(FileService fileService, Environment environment) {
        if (ExcelProfileSupport.isTask(environment.getProperty(ExcelConstants.CONFIG_PREFIX + ".profile"))) {
            ExcelProfileSupport.requireTaskFileProfile(environment.getProperty("scorpio.file.profile"));
        }
        return new FileServiceExcelChannel(fileService);
    }
}
