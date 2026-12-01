package com.lvpb.scorpio.framework.oauth.grant;

import cn.hutool.core.util.ObjectUtil;
import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.oauth2.SaOAuth2Manager;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.oauth2.data.model.ClientTokenModel;
import cn.dev33.satoken.oauth2.data.model.loader.SaClientModel;
import cn.dev33.satoken.oauth2.granttype.handler.SaOAuth2GrantTypeHandlerInterface;
import com.lvpb.scorpio.framework.auth.constant.AuthConstants;
import org.jspecify.annotations.NonNull;

import java.util.List;

/**
 * 凭证式 Grant 处理器（RFC 6749 client_credentials——2026-11-01 实测补全）
 *
 * <p><b>缺口背景</b>（1.46 字节码/源码实证）：官方 SaOAuth2Strategy 构造器仅内置
 * authorization_code/password/refresh_token 三 handler——client_credentials 无内置
 * （官方将其归类为自定义 grant 示范），不做则 {@code grant_type=client_credentials}
 * 恒抛 30126 无效 grant_type（example-auth-oauth 实测踩坑）。</p>
 *
 * <p><b>实现</b>：走官方 {@code generateClientToken(clientId, scopes)} 全链
 * （DataLoader 取 client model——经 scorpio Bridge 双路线 → convert → workClientTokenByScope
 * → dao.saveClientToken），产物 ClientTokenModel 适配为 AccessTokenModel 响应体
 * （接口契约——token 值/租期/scope/clientId/subjectId 语义保留）。</p>
 *
 * <p><b>机器主体</b>：loginId = client 的 subjectId（SaClientModel.subjectId——
 * scorpio ClientConfig.subjectId 转译源，18 号 Q-O06 三层身份）。</p>
 *
 * @author lvpb
 */
public class ClientCredentialsGrantHandler implements SaOAuth2GrantTypeHandlerInterface {

    @Override
    public String getHandlerGrantType() {
        return AuthConstants.GRANT_TYPE_CLIENT_CREDENTIALS;
    }

    /**
     * client_credentials 换 client-token。
     *
     * @param req      请求参数（client_secret 校验由官方 token 链前置完成）
     * @param clientId 客户端 ID
     * @param scopes   请求范围（越界由官方契约校验拦截 30112）
     * @return 适配后的 token 响应体
     */
    @Override
    public AccessTokenModel getAccessToken(@NonNull SaRequest req, @NonNull String clientId,
                                           @NonNull List<String> scopes) {
        ClientTokenModel clientToken = SaOAuth2Manager.getDataGenerate()
                .generateClientToken(clientId, scopes);
        // 契约适配：ClientTokenModel → AccessTokenModel（接口返回类型——字段语义映射）
        AccessTokenModel model = new AccessTokenModel();
        model.accessToken = clientToken.clientToken;
        model.clientId = clientId;
        model.scopes = clientToken.scopes;
        model.expiresTime = clientToken.expiresTime;
        // extraData 必须初始化（官方 resolver 构建返回值时 putAll(extraData)——
        // 2026-11-01 实测 NPE 修复：手动 new 的 AccessTokenModel extraData 默认 null）
        model.extraData = new java.util.LinkedHashMap<>();
        if (ObjectUtil.isNotNull(clientToken.extraData)) {
            model.extraData.putAll(clientToken.extraData);
        }
        // 机器主体（subjectId——client_credentials 的 loginId 语义）
        SaClientModel clientModel = SaOAuth2Manager.getDataLoader().getClientModel(clientId);
        model.loginId = ObjectUtil.isNotNull(clientModel) ? clientModel.getSubjectId() : null;
        model.grantType = AuthConstants.GRANT_TYPE_CLIENT_CREDENTIALS;
        return model;
    }
}
