package com.lvpb.scorpio.framework.dynamic.sql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.dynamic.exception.DynamicReason;
import org.junit.jupiter.api.Test;

class UpdateDeleteSpecTest {

    @Test
    void updateRequiresWhere() {
        assertThatThrownBy(() -> UpdateSpec.table("t").set("title", "x").compile())
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(DynamicReason.QUERY_UNSUPPORTED);
    }

    @Test
    void updateCompiles() {
        UpdateSpec.Compiled compiled = UpdateSpec.table("user_form")
                .set("title", "n")
                .eq("id", 1L)
                .eq("tenant_id", 2L)
                .compile();
        assertThat(compiled.sql()).isEqualTo(
                "UPDATE \"user_form\" SET \"title\" = ? WHERE \"id\" = ? AND \"tenant_id\" = ?");
        assertThat(compiled.params()).containsExactly("n", 1L, 2L);
    }

    @Test
    void deleteCompiles() {
        DeleteSpec.Compiled compiled = DeleteSpec.from("user_form")
                .eq("id", 9L)
                .compile();
        assertThat(compiled.sql()).isEqualTo("DELETE FROM \"user_form\" WHERE \"id\" = ?");
        assertThat(compiled.params()).containsExactly(9L);
    }

    @Test
    void mysqlBackticks() {
        UpdateSpec.Compiled update = UpdateSpec.table("user_form")
                .mysql()
                .set("title", "n")
                .eq("id", 1L)
                .compile();
        assertThat(update.sql()).isEqualTo("UPDATE `user_form` SET `title` = ? WHERE `id` = ?");

        DeleteSpec.Compiled delete = DeleteSpec.from("user_form").mysql().eq("id", 9L).compile();
        assertThat(delete.sql()).isEqualTo("DELETE FROM `user_form` WHERE `id` = ?");
    }
}
