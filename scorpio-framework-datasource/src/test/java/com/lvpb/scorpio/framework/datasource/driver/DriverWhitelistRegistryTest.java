package com.lvpb.scorpio.framework.datasource.driver;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import org.junit.jupiter.api.Test;

class DriverWhitelistRegistryTest {

    @Test
    void emptyAllowsAnything() {
        DriverWhitelistRegistry registry = new DriverWhitelistRegistry();
        assertThatCode(() -> registry.check("jdbc:mysql://x", "com.mysql.cj.jdbc.Driver"))
                .doesNotThrowAnyException();
    }

    @Test
    void nonEmptyRejectsMiss() {
        DriverWhitelistRegistry registry = new DriverWhitelistRegistry();
        registry.register("mysql", "com.mysql.cj.jdbc.Driver", "jdbc:mysql:");
        assertThatThrownBy(() -> registry.check("jdbc:oracle:thin:@x", "oracle.jdbc.OracleDriver"))
                .isInstanceOf(FrameworkException.class);
    }

    @Test
    void nonEmptyAllowsHit() {
        DriverWhitelistRegistry registry = new DriverWhitelistRegistry();
        registry.register("mysql", "com.mysql.cj.jdbc.Driver", "jdbc:mysql:");
        assertThatCode(() -> registry.check("jdbc:mysql://127.0.0.1/db", "com.mysql.cj.jdbc.Driver"))
                .doesNotThrowAnyException();
    }
}
