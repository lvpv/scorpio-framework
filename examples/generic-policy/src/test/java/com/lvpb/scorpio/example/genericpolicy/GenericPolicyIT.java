package com.lvpb.scorpio.example.genericpolicy;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 通用 policy：无 DB 默认解析可被业务共读。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
@AutoConfigureMockMvc
class GenericPolicyIT {

    /** MockMvc */
    @Autowired
    private MockMvc mockMvc;

    /** 默认 auth=true 写入请求上下文 */
    @Test
    void resolvedPolicyUsesDefaultsWithoutStore() throws Exception {
        mockMvc.perform(get("/policy/resolved"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.present").value(true))
                .andExpect(jsonPath("$.data.auth").value(true))
                .andExpect(jsonPath("$.data.authSource").value("DEFAULT"));
    }
}
