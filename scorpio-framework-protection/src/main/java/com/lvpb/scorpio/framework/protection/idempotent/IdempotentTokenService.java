package com.lvpb.scorpio.framework.protection.idempotent;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.protection.constant.ProtectionConstants;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.protection.config.ScorpioProtectionProperties;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RedissonClient;
import org.redisson.api.RScript;
import org.redisson.client.codec.StringCodec;


/**
 * 幂等 Token 门面（25 号 Q3——Lua 原子消费，状态机 fail-closed）
 *
 * <p><b>Token 生命周期</b>：{@code generate（UNUSED+TTL）→ consume（原子
 * UNUSED→CONSUMED+保留期）→ 保留期后消亡}。重复消费/过期/未知状态一律拒
 * （未知状态不能当成未消费——状态机契约红线刻进 javadoc）。</p>
 *
 * <p><b>不补偿契约</b>：消费成功后业务失败 Token 保持 CONSUMED——补偿会打开
 * 重放窗口（失败→恢复→同 Token 双击可用）；前端契约：失败重提=重新取 Token。</p>
 *
 * <p><b>fail-closed</b>：Redis 异常 → 503 拒绝（正确性件不放行）。</p>
 *
 * @author lvpb
 */
public class IdempotentTokenService {

    private final @Nullable RedissonClient redisson;
    private final ScorpioProtectionProperties properties;

    /**
     * 构造注入。
     *
     * @param redisson   Redisson 客户端（可空——缺席时 Token 域整体不可用，
     *                   generate/consume 拒绝）
     * @param properties 配置面
     */
    public IdempotentTokenService(@Nullable RedissonClient redisson,
                                  ScorpioProtectionProperties properties) {
        this.redisson = redisson;
        this.properties = properties;
    }

    /**
     * 生成 Token（EXISTS 防碰撞——碰撞即拒，不静默复用）。
     *
     * @return 32 位 url-safe Token
     */
    public String generate() {
        requireRedisson();
        String token = IdUtil.fastSimpleUUID();
        long expireMillis = properties.getIdempotent().getToken().getExpire().toMillis();
        Long success = script().eval(RScript.Mode.READ_WRITE, IdempotentTokenScripts.GENERATE,
                RScript.ReturnType.VALUE,
                java.util.Collections.singletonList((Object) tokenKey(token)),
                String.valueOf(expireMillis), String.valueOf(System.currentTimeMillis()));
        if (ObjectUtil.isNotNull(success) && success == 1L) {
            return token;
        }
        // 32 位 UUID 碰撞率天文数字级——理论不可达，防御性 fail-fast
        throw new IllegalStateException("幂等 Token 生成碰撞——请重试");
    }

    /**
     * 原子消费（消费失败=重复提交/过期/伪造——抛 TOKEN_INVALID 400）。
     *
     * @param token 请求头携带的 Token
     */
    public void consume(String token) {
        requireRedisson();
        validateFormat(token);
        Long success = script().eval(RScript.Mode.READ_WRITE, IdempotentTokenScripts.CONSUME,
                RScript.ReturnType.VALUE,
                java.util.Collections.singletonList((Object) tokenKey(token)),
                String.valueOf(properties.getIdempotent().getToken()
                        .getConsumedRetention().toMillis()),
                String.valueOf(System.currentTimeMillis()));
        if (ObjectUtil.isNull(success) || success != 1L) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM);
        }
    }

    /**
     * 展示性校验（<b>仅供预检</b>——消费判定必须走 {@link #consume}：
     * 校验与消费两步即竞态窗口）。
     *
     * @param token Token
     * @return true 有效（未过期）
     */
    public boolean isValid(String token) {
        requireRedisson();
        if (!isValidFormat(token)) {
            return false;
        }
        Long success = script().eval(RScript.Mode.READ_ONLY, IdempotentTokenScripts.VALIDATE,
                RScript.ReturnType.VALUE,
                java.util.Collections.singletonList((Object) tokenKey(token)), String.valueOf(System.currentTimeMillis()));
        return ObjectUtil.isNotNull(success) && success == 1L;
    }

    private String tokenKey(String token) {
        return ProtectionConstants.IDEMPOTENT_TOKEN_PREFIX + token;
    }

    private void validateFormat(String token) {
        if (!isValidFormat(token)) {
            // 格式非法（长度/字符集白名单——防 key 注入）直接拒，不触碰 Redis
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM);
        }
    }

    private boolean isValidFormat(@Nullable String token) {
        return StrUtil.isNotBlank(token)
                && ProtectionConstants.SAFE_TOKEN_PATTERN.matcher(token).matches();
    }

    private RScript script() {
        // StringCodec——脚本键与参数全 String 通道
        return redisson.getScript(StringCodec.INSTANCE);
    }

    private void requireRedisson() {
        if (ObjectUtil.isNull(redisson)) {
            throw new BusinessException(CoreExceptionCode.MIDDLEWARE_UNAVAILABLE);
        }
    }
}
