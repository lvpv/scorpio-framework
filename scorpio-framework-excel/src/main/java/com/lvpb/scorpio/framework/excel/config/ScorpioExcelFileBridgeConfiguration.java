package com.lvpb.scorpio.framework.excel.config;

import com.lvpb.scorpio.framework.excel.spi.ExcelFileChannel;
import com.lvpb.scorpio.framework.excel.spi.FileServiceExcelChannel;
import com.lvpb.scorpio.framework.file.service.FileService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * file 在场时的 ExcelFileChannel 桥（独立 AutoConfiguration——避免主装配类反射加载 FileService）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@AutoConfiguration(afterName = "com.lvpb.scorpio.framework.file.config.ScorpioFileAutoConfiguration",
        beforeName = "com.lvpb.scorpio.framework.excel.config.ScorpioExcelAutoConfiguration")
@ConditionalOnClass(name = "com.lvpb.scorpio.framework.file.service.FileService")
@ConditionalOnProperty(prefix = "scorpio.excel", name = "enabled", havingValue = "true",
        matchIfMissing = true)
public class ScorpioExcelFileBridgeConfiguration {

    /**
     * @param fileService 文件门面
     * @return 通道桥
     */
    @Bean
    @ConditionalOnBean(FileService.class)
    @ConditionalOnMissingBean(ExcelFileChannel.class)
    public ExcelFileChannel fileServiceExcelChannel(FileService fileService) {
        return new FileServiceExcelChannel(fileService);
    }
}
