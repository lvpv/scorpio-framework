package com.lvpb.scorpio.example.generictrans;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.trans.core.TranslationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 通用 trans：DisplayNameProvider 批量回填 userName。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
class GenericTransIT {

    @Autowired
    private TranslationService translationService;

    /** userId 翻译为展示名 */
    @Test
    void displayNameProviderFillsUserName() {
        DemoOrderVo vo = new DemoOrderVo("u-1");
        translationService.translate(vo);
        assertThat(vo.getUserName()).isEqualTo("Alice");
    }
}
