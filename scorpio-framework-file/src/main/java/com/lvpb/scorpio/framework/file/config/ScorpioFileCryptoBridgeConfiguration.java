package com.lvpb.scorpio.framework.file.config;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.crypto.persistence.VersionedPersistentCryptoService;
import com.lvpb.scorpio.framework.file.constant.FileConstants;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import com.lvpb.scorpio.framework.file.spi.StorageSecretDecryptor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.util.StringUtils;

/**
 * crypto 在场时注册存储密钥解密桥（类型仅出现在本条件配置内）。
 *
 * @author lvpb
 * @since 2026-12-18
 */
@AutoConfiguration(beforeName = "com.lvpb.scorpio.framework.file.config.ScorpioFileAutoConfiguration")
@ConditionalOnClass(VersionedPersistentCryptoService.class)
@ConditionalOnProperty(prefix = FileConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true",
        matchIfMissing = true)
public class ScorpioFileCryptoBridgeConfiguration {

    /**
     * @param crypto FPC1 服务
     * @return 解密桥
     */
    @Bean
    @ConditionalOnBean(VersionedPersistentCryptoService.class)
    @ConditionalOnMissingBean(StorageSecretDecryptor.class)
    public StorageSecretDecryptor storageSecretDecryptor(VersionedPersistentCryptoService crypto) {
        return cipher -> {
            String plain = crypto.decrypt(cipher);
            if (!StringUtils.hasText(plain)) {
                throw new FrameworkException(FileReason.FILE_SECRET_DECRYPT_FAILED, "存储密钥解密结果为空");
            }
            return plain;
        };
    }
}
