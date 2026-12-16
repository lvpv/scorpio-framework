package com.lvpb.scorpio.framework.oauth.grant;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lvpb.scorpio.framework.oauth.constant.OauthGrantTypes;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

class SocialGrantHandlerContractTest {

    @Test
    void doesNotLinkSocialTypesOnFields() {
        for (Field field : SocialGrantHandler.class.getDeclaredFields()) {
            String typeName = field.getType().getName();
            assertTrue(
                    !typeName.startsWith("com.lvpb.scorpio.framework.social"),
                    () -> "字段仍链接 social: " + field.getName() + " -> " + typeName);
        }
        assertTrue(OauthGrantTypes.SOCIAL.equals("social"));
    }
}
