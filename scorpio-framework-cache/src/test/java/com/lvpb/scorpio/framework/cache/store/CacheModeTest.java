package com.lvpb.scorpio.framework.cache.store;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CacheModeTest {

    @Test
    void modesPresent() {
        assertThat(CacheMode.values()).contains(CacheMode.LOCAL, CacheMode.REDIS, CacheMode.MULTI);
    }
}
