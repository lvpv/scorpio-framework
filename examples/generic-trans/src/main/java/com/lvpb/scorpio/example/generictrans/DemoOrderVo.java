package com.lvpb.scorpio.example.generictrans;

import com.lvpb.scorpio.framework.trans.annotation.Translate;
import com.lvpb.scorpio.framework.trans.annotation.TranslateField;
import com.lvpb.scorpio.framework.trans.constant.TransConstants;

/**
 * 展示 VO：userId → userName。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Translate
public class DemoOrderVo {

    @TranslateField(type = TransConstants.TYPE_USER)
    private String userId;

    private String userName;

    public DemoOrderVo() {
    }

    public DemoOrderVo(String userId) {
        this.userId = userId;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getUserName() {
        return userName;
    }

    public void setUserName(String userName) {
        this.userName = userName;
    }
}
