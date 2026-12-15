package com.lvpb.scorpio.framework.auth.spi.path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 可变白名单用 PathPattern 匹配路径变量，并按 HTTP 方法区分。
 */
class LiveExcludePathsTest {

    @AfterEach
    void reset() {
        LiveExcludePaths.clear();
    }

    @Test
    void variablePatternMatchesConcretePathWithoutCrossingMethod() {
        LiveExcludePaths.add("GET", "/items/{id}");
        LiveExcludePaths.add("*", "/ping");
        assertThat(LiveExcludePaths.matches("GET", "/items/42")).isTrue();
        assertThat(LiveExcludePaths.matches("POST", "/items/42")).isFalse();
        assertThat(LiveExcludePaths.matches("GET", "/ping")).isTrue();
        assertThat(LiveExcludePaths.matches("POST", "/ping")).isTrue();
        assertThat(LiveExcludePaths.matches("GET", "/other")).isFalse();
        assertThat(LiveExcludePaths.patterns()).contains("/items/{id}", "/ping");
    }

    @Test
    void doubleStarIsNotAccepted() {
        LiveExcludePaths.add("*", "/**");
        assertThat(LiveExcludePaths.matches("GET", "/anything")).isFalse();
        assertThat(LiveExcludePaths.patterns()).isEmpty();
    }
}
