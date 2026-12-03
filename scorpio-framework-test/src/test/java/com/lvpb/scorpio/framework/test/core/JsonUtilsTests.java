package com.lvpb.scorpio.framework.test.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lvpb.scorpio.framework.core.exception.ServerException;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * JsonUtils：中性数字序列化（不做 JS 安全改写）；失败走 ServerException。
 *
 * @author lvpb
 * @since 2026-11-27
 */
class JsonUtilsTests {

    /** Long 一律序列化为 JSON 数字（含雪花量级） */
    @Test
    void longAlwaysSerializesAsNumber() {
        assertThat(JsonUtils.toJson(Map.of("n", 42L))).contains("\"n\":42");
        assertThat(JsonUtils.toJson(Map.of("id", 1234567890123456789L)))
                .contains("\"id\":1234567890123456789");
    }

    /** 非法 JSON 抛 ServerException 而非 BusinessException */
    @Test
    void invalidJsonThrowsServerException() {
        assertThatThrownBy(() -> JsonUtils.fromJson("{", Map.class))
                .isInstanceOf(ServerException.class);
    }
}
