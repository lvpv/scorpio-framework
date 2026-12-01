package com.lvpb.scorpio.example.genericweb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 通用项目：只引 web 即可跑通规范 API。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
@AutoConfigureMockMvc
class GenericWebIT {

    @Autowired
    private MockMvc mockMvc;

    /** 成功响应带 code=200 与 X-Trace-Id */
    @Test
    void pingReturnsSuccessAndTrace() throws Exception {
        mockMvc.perform(get("/demo/ping"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Trace-Id"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value("pong"));
    }

    /** 业务异常 HTTP 200 + 11 位码 */
    @Test
    void bizErrorUsesBusinessCode() throws Exception {
        mockMvc.perform(get("/demo/biz-error"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(10000003001L));
    }

    /** 分页接口可用 */
    @Test
    void pageReturnsPageResult() throws Exception {
        mockMvc.perform(get("/demo/page").param("pageNum", "1").param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0]").value("item-1"));
    }

    /** 只引 web 时不把 datasource 带进 classpath */
    @Test
    void doesNotPullDatasourceModule() {
        assertThat(Thread.currentThread().getContextClassLoader()
                .getResource(
                        "com/lvpb/scorpio/framework/datasource/manager/DynamicDataSourceManager.class"))
                .isNull();
    }
}
