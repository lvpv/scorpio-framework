package com.lvpb.scorpio.framework.crypto.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CryptoStringsTest {

    @Test
    void hideMasksRange() {
        assertThat(CryptoStrings.hide("13812345678", 3, 7)).isEqualTo("138****5678");
    }

    @Test
    void repeatAndBlank() {
        assertThat(CryptoStrings.repeat('*', 4)).isEqualTo("****");
        assertThat(CryptoStrings.isBlank("  ")).isTrue();
        assertThat(CryptoStrings.blankToDefault(null, "x")).isEqualTo("x");
    }
}
