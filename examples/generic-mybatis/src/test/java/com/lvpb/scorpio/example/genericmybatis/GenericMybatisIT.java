package com.lvpb.scorpio.example.genericmybatis;

import static org.assertj.core.api.Assertions.assertThat;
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
 * 通用 mybatis：审计填充 + 分页可用，框架 jar 无业务表。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
@AutoConfigureMockMvc
class GenericMybatisIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DemoOrderMapper orderMapper;

    /** 插入后审计时间已填，分页可查 */
    @Test
    void createFillsAuditAndPageWorks() throws Exception {
        mockMvc.perform(post("/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"t1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").isNotEmpty());

        DemoOrder saved = orderMapper.selectList(null).getFirst();
        assertThat(saved.getCreateTime()).isNotNull();
        assertThat(saved.getUpdateTime()).isNotNull();
        assertThat(saved.getDelFlag()).isEqualTo(0L);

        mockMvc.perform(get("/orders").param("pageNum", "1").param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].title").value("t1"));
    }

    /** 单库通用项目 classpath 不含 datasource 模块 */
    @Test
    void doesNotPullDatasourceModule() {
        assertThat(Thread.currentThread().getContextClassLoader()
                .getResource(
                        "com/lvpb/scorpio/framework/datasource/manager/DynamicDataSourceManager.class"))
                .isNull();
    }
}
