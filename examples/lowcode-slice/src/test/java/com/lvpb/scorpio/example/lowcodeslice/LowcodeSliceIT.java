package com.lvpb.scorpio.example.lowcodeslice;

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
 * 低代码切片：平台接口复用同一 web 契约。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
@AutoConfigureMockMvc
class LowcodeSliceIT {

    @Autowired
    private MockMvc mockMvc;

    /** 平台列表接口走分页契约 */
    @Test
    void listAppsUsesPageContract() throws Exception {
        mockMvc.perform(get("/platform/apps"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.list[0].appKey").value("demo"));
    }

    /** 平台业务错误仍是 200 + 11 位码 */
    @Test
    void missingAppUsesSharedBusinessCode() throws Exception {
        mockMvc.perform(get("/platform/apps/missing"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(10000003001L));
    }

    /** 平台 SPI 解析租户后切到 tenant_demo */
    @Test
    void platformRoutesTenantViaSpiAndScope() throws Exception {
        mockMvc.perform(get("/platform/ds/route").header("X-Tenant-Key", "demo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.resolvedDs").value("tenant_demo"))
                .andExpect(jsonPath("$.data.activeDs").value("tenant_demo"))
                .andExpect(jsonPath("$.data.registered").isArray());
    }

    /** 无租户头时回落 master */
    @Test
    void platformFallsBackToMasterWithoutTenant() throws Exception {
        mockMvc.perform(get("/platform/ds/route"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activeDs").value("master"));
    }

    /** 切片复用 id 门面：取号 + 格式化样例 + ASSIGN_ID 桥 */
    @Test
    void platformIdProbeUsesFacadeAndAssignIdBridge() throws Exception {
        mockMvc.perform(get("/platform/id/probe").param("seq", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.nextId").isNotEmpty())
                .andExpect(jsonPath("$.data.formattedSample").value("PO000007"))
                .andExpect(jsonPath("$.data.assignIdBridge").value(true));
    }

    /** 切片：Dev Header 灌入租户上下文，隔离模式 FIELD */
    @Test
    void platformTenantProbeUsesDevHeader() throws Exception {
        mockMvc.perform(get("/platform/tenant/probe").header("X-Tenant-Id", "42"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.tenantId").value(42))
                .andExpect(jsonPath("$.data.isolationMode").value("FIELD"));
    }

    /** 切片：平台 SPI AuthProvider + AuthFacade 密码登录 */
    @Test
    void platformAuthLoginUsesFacade() throws Exception {
        mockMvc.perform(post("/platform/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"platform\",\"password\":\"platform123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.tokenValue").isNotEmpty())
                .andExpect(jsonPath("$.data.userId").value(100));
    }

    /** 切片：表单字段复用 TextEncryptor / 脱敏 / PasswordEncoder */
    @Test
    void platformCryptoProbeReusesFieldCrypto() throws Exception {
        mockMvc.perform(get("/platform/crypto/probe")
                        .param("plain", "id-card-secret")
                        .param("phone", "13900001111"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.cipherNonEmpty").value(true))
                .andExpect(jsonPath("$.data.roundTripOk").value(true))
                .andExpect(jsonPath("$.data.phoneMasked").value("139****1111"))
                .andExpect(jsonPath("$.data.passwordMatches").value(true))
                .andExpect(jsonPath("$.data.keyId").isNotEmpty());
    }

    /** 切片：平台字典 GLOBAL 缓存命中，不依赖用户表 */
    @Test
    void platformCacheProbeHitsGlobalLocal() throws Exception {
        mockMvc.perform(get("/platform/cache/probe").param("type", "sex"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.label").value("platform:sex"))
                .andExpect(jsonPath("$.data.cacheHit").value(true));
    }

    /** 切片：表单同 ID @Lock 串行 */
    @Test
    void platformProtectionProbeSerializesFormSubmit() throws Exception {
        mockMvc.perform(get("/platform/protection/probe").param("formId", "F-42"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.ok").value(2))
                .andExpect(jsonPath("$.data.serialized").value(true));
    }

    /** 切片：表单字段公式沙箱求值 */
    @Test
    void platformExpressionProbeEvaluatesFormFormula() throws Exception {
        mockMvc.perform(get("/platform/expression/probe").param("amount", "1500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.label").value("大单"));
    }

    /** 切片：平台 Filter 解析策略共读，无策略表 */
    @Test
    void platformPolicyProbeUsesDefaultResolved() throws Exception {
        mockMvc.perform(get("/platform/policy/probe"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.present").value(true))
                .andExpect(jsonPath("$.data.auth").value(true))
                .andExpect(jsonPath("$.data.authSource").value("DEFAULT"));
    }

    /** 切片：平台 SPI 登记表；未知表 null→DENY */
    @Test
    void platformDatapermissionProbeUsesSpiDenyDefault() throws Exception {
        mockMvc.perform(get("/platform/datapermission/probe"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.formRowConfigured").value(true))
                .andExpect(jsonPath("$.data.userIdColumn").value("create_by"))
                .andExpect(jsonPath("$.data.unknownDenied").value(true));
    }

    /** 切片：LOCAL EventBus 投递表单事件 */
    @Test
    void platformMqProbeDeliversLocalEvent() throws Exception {
        mockMvc.perform(get("/platform/mq/probe").param("formId", "FORM-9"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.delivered").value(true))
                .andExpect(jsonPath("$.data.lastFormId").value("FORM-9"));
    }

    /** 切片：@OperationLog SYNC 落内存 Store */
    @Test
    void platformLogProbeWritesOperation() throws Exception {
        mockMvc.perform(get("/platform/log/probe").param("formId", "FORM-LOG-9"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.ok").value(true))
                .andExpect(jsonPath("$.data.moduleCode").value("platform-form"))
                .andExpect(jsonPath("$.data.operationType").value("UPDATE"));
    }

    /** 切片：本地盘上传 + 内存五 Store */
    @Test
    void platformFileProbeUploadsLocalObject() throws Exception {
        mockMvc.perform(get("/platform/file/probe")
                        .param("name", "slice.txt")
                        .param("body", "hello-slice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.ok").value(true))
                .andExpect(jsonPath("$.data.originalName").value("slice.txt"))
                .andExpect(jsonPath("$.data.fileId").isNotEmpty());
    }

    /** 切片：同步注解导出 xlsx */
    @Test
    void platformExcelProbeExportsWorkbook() throws Exception {
        mockMvc.perform(get("/platform/excel/probe"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.ooXml").value(true))
                .andExpect(jsonPath("$.data.bytes").value(org.hamcrest.Matchers.greaterThan(0)));
    }

    /** 切片：手动触发 Quartz 处理器 */
    @Test
    void platformJobProbeTriggersHandler() throws Exception {
        mockMvc.perform(get("/platform/job/probe"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.ok").value(true));
    }

    /** 切片：DisplayNameProvider 回填展示名 */
    @Test
    void platformTransProbeFillsUserName() throws Exception {
        mockMvc.perform(get("/platform/trans/probe"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.ok").value(true))
                .andExpect(jsonPath("$.data.userName").value("SliceUser"));
    }

    /** 切片：OAuth2 client_credentials 换 token */
    @Test
    void oauthClientCredentialsIssuesToken() throws Exception {
        mockMvc.perform(post("/oauth2/token")
                        .contentType(org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED)
                        .param("grant_type", "client_credentials")
                        .param("client_id", "slice-client")
                        .param("client_secret", "slice-secret")
                        .param("scope", "openid"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access_token").isNotEmpty())
                .andExpect(jsonPath("$.client_id").value("slice-client"));
    }

    /** 切片：SSO Server /sso/auth 未登录返回协议 JSON（非 500） */
    @Test
    void ssoAuthWithoutLoginReturnsProtocolResponse() throws Exception {
        String body = mockMvc.perform(get("/sso/auth")
                        .param("redirect", "http://127.0.0.1:18081/cb")
                        .param("client", "slice-app"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        org.assertj.core.api.Assertions.assertThat(body)
                .containsAnyOf("10000002001", "未登录", "code");
    }

    /** 切片：@OpenApi 降级防线公开探针 */
    @Test
    void platformOpenProbeWithoutSignSucceeds() throws Exception {
        mockMvc.perform(get("/platform/open/probe"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.ok").value(true))
                .andExpect(jsonPath("$.data.channel").value("open"));
    }

    /** 切片：出站 SSRF 拒绝回环 */
    @Test
    void platformOutboundProbeBlocksLoopback() throws Exception {
        mockMvc.perform(get("/platform/outbound/probe"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.ok").value(true))
                .andExpect(jsonPath("$.data.blocked").value(true));
    }

    /** 切片：Netty 实时通道已启动 */
    @Test
    void platformWebsocketProbeServerRunning() throws Exception {
        mockMvc.perform(get("/platform/websocket/probe"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.ok").value(true))
                .andExpect(jsonPath("$.data.running").value(true));
    }

    /** 切片：插件描述协议可读 */
    @Test
    void platformPluginProbeReadsDescriptor() throws Exception {
        mockMvc.perform(get("/platform/plugin/probe"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.ok").value(true))
                .andExpect(jsonPath("$.data.pluginId").value("slice-plugin"));
    }
}
