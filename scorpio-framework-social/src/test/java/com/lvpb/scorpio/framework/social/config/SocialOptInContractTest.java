package com.lvpb.scorpio.framework.social.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.social.client.DingTalkSocialClient;
import com.lvpb.scorpio.framework.social.client.GiteeSocialClient;
import com.lvpb.scorpio.framework.social.constant.SocialPlatform;
import com.lvpb.scorpio.framework.social.model.SocialBoundUser;
import com.lvpb.scorpio.framework.social.model.SocialProfile;
import com.lvpb.scorpio.framework.social.spi.SocialAccountStore;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class SocialOptInContractTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    ConfigurationPropertiesAutoConfiguration.class,
                    ScorpioSocialAutoConfiguration.class));

    @Test
    void disabledByDefault() {
        runner.run(ctx -> assertThat(ctx).doesNotHaveBean(ScorpioSocialProperties.class));
    }

    @Test
    void enabledLoadsPropertiesAndBuiltinClients() {
        runner.withUserConfiguration(StubAccountStoreConfig.class)
                .withPropertyValues("scorpio.social.enabled=true")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(ScorpioSocialProperties.class);
                    assertThat(ctx).hasSingleBean(DingTalkSocialClient.class);
                    assertThat(ctx).hasSingleBean(GiteeSocialClient.class);
                    assertThat(ctx).hasSingleBean(PropertiesSocialPlatformConfigSource.class);
                });
    }

    @Configuration
    static class StubAccountStoreConfig {
        @Bean
        SocialAccountStore socialAccountStore() {
            return new SocialAccountStore() {
                @Override
                public @Nullable SocialBoundUser findBound(
                        @NonNull SocialPlatform platform, @NonNull String openId) {
                    return null;
                }

                @Override
                public @NonNull SocialBoundUser bind(
                        @NonNull Long userId, @NonNull SocialProfile profile) {
                    return new SocialBoundUser(userId, "u", profile.platform(), profile.openId());
                }

                @Override
                public void unbind(
                        @NonNull Long userId,
                        @NonNull SocialPlatform platform,
                        @NonNull String openId) {
                }
            };
        }
    }
}
