package com.lvpb.scorpio.example.generictenant;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 通用 tenant：Dev Header 注入租户后 FIELD 行级隔离可用。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
@AutoConfigureMockMvc
class GenericTenantIT {

    /** MockMvc */
    @Autowired
    private MockMvc mockMvc;

    /** 租户 7 写入后仅本租户可见；租户 8 列表为空 */
    @Test
    void fieldIsolationByDevHeader() throws Exception {
        mockMvc.perform(post("/tickets")
                        .header("X-Tenant-Id", "7")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"t7\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/tickets").header("X-Tenant-Id", "7")
                        .param("pageNum", "1").param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].title").value("t7"))
                .andExpect(jsonPath("$.data.list[0].tenantId").value(7));

        mockMvc.perform(get("/tickets").header("X-Tenant-Id", "8")
                        .param("pageNum", "1").param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }
}
