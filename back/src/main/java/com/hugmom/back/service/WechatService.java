package com.hugmom.back.service;

import java.util.Map;

/**
 * 微信服务接口
 * 
 * @author HugMom Team
 */
public interface WechatService {

    /**
     * 使用微信登录code换取openid
     * 
     * @param code 微信登录code
     * @return openid
     */
    String code2Session(String code);

    /**
     * 发送微信订阅消息
     * 
     * @param openid 用户openid
     * @param templateId 模板ID
     * @param data 消息数据
     * @return 是否发送成功
     */
    boolean sendSubscribeMessage(String openid, String templateId, Map<String, Map<String, String>> data);
}
