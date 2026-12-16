package com.lvpb.scorpio.framework.dynamic.sql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.dynamic.exception.DynamicReason;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SafeIdentifierTest {

    @Test
    void acceptsSimpleAndSchemaQualified() {
        assertThat(SafeIdentifier.of("user_form").quoted()).isEqualTo("\"user_form\"");
        assertThat(SafeIdentifier.of("app.user_form").quoted()).isEqualTo("\"app\".\"user_form\"");
    }

    @Test
    void rejectsInjectionShapes() {
        assertThatThrownBy(() -> SafeIdentifier.of("user;drop"))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(DynamicReason.IDENTIFIER_INVALID);
        assertThatThrownBy(() -> SafeIdentifier.of("a b"))
                .isInstanceOf(FrameworkException.class);
        assertThatThrownBy(() -> SafeIdentifier.of("\"x\""))
                .isInstanceOf(FrameworkException.class);
    }

    @Test
    void whitelistEnforced() {
        SafeIdentifier id = SafeIdentifier.of("user_form");
        id.requireAllowed(Set.of("user_form", "order_form"));
        assertThatThrownBy(() -> id.requireAllowed(Set.of("other")))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(DynamicReason.IDENTIFIER_NOT_ALLOWED);
    }
}
