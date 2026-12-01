package com.lvpb.scorpio.example.genericopen;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 通用 open：降级防线下 @OpenApi 通路可达。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
@AutoConfigureMockMvc
class GenericOpenIT {

    @Autowired
    private MockMvc mockMvc;

    /** 显式降级后开放 ping 返回 200 */
    @Test
    void openPingWithoutSignSucceeds() throws Exception {
        mockMvc.perform(get("/open/ping"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.ok").value(true))
                .andExpect(jsonPath("$.data.channel").value("open"));
    }
}
