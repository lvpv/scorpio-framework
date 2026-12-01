package com.lvpb.scorpio.example.genericsso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lvpb.scorpio.framework.sso.endpoint.SsoProtocolEndpoint;
import com.lvpb.scorpio.framework.sso.spi.SsoClientProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * 通用 sso：Server 装配 + /sso/auth 未登录走 notLoginView。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
@AutoConfigureMockMvc
class GenericSsoIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SsoProtocolEndpoint endpoint;

    @Autowired
    private SsoClientProvider clientProvider;

    /** SPI 与端点在位 */
    @Test
    void serverBeansPresent() {
        assertThat(endpoint).isNotNull();
        assertThat(clientProvider.loadClients()).isNotEmpty();
    }

    /** 未登录访问 /sso/auth 返回协议拒绝（非 500） */
    @Test
    void authWithoutLoginReturnsProtocolResponse() throws Exception {
        MvcResult result = mockMvc.perform(get("/sso/auth")
                        .param("redirect", "http://127.0.0.1:18092/cb")
                        .param("client", "demo-app"))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        assertThat(body).isNotBlank();
        // notLoginView → ActionResult UNAUTHORIZED 或 SaResult 形态
        assertThat(body).containsAnyOf("10000002001", "未登录", "code");
    }
}
