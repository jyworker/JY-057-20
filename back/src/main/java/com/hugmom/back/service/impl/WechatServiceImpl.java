package com.hugmom.back.service.impl;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.hugmom.back.common.BusinessException;
import com.hugmom.back.service.WechatService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 微信服务实现类
 * 
 * @author HugMom Team
 */
@Slf4j
@Service
public class WechatServiceImpl implements WechatService {

    @Value("${wechat.mini.appid}")
    private String appid;

    @Value("${wechat.mini.secret}")
    private String secret;

    @Value("${wechat.mini.enable:false}")
    private boolean wechatEnable;

    private String accessToken;
    private LocalDateTime tokenExpireTime;

    private final WebClient webClient = WebClient.builder()
            .baseUrl("https://api.weixin.qq.com")
            .build();

    @Override
    public String code2Session(String code) {
        try {
            // 调用微信 API
            String url = String.format(
                    "/sns/jscode2session?appid=%s&secret=%s&js_code=%s&grant_type=authorization_code",
                    appid, secret, code
            );

            String response = webClient.get()
                    .uri(url)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block();

            log.info("微信 code2session 响应: {}", response);

            JSONObject result = JSON.parseObject(response);

            // 检查是否有错误
            if (result.containsKey("errcode") && result.getInteger("errcode") != 0) {
                String errmsg = result.getString("errmsg");
                log.error("微信登录失败: errcode={}, errmsg={}", result.getInteger("errcode"), errmsg);
                throw new BusinessException("微信登录失败: " + errmsg);
            }

            // 返回 openid
            String openid = result.getString("openid");
            if (openid == null || openid.isEmpty()) {
                throw new BusinessException("获取 openid 失败");
            }

            log.info("微信登录成功: openid={}", openid);
            return openid;

        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("调用微信API异常", e);
            throw new BusinessException("微信登录服务异常，请稍后重试");
        }
    }

    @Override
    public boolean sendSubscribeMessage(String openid, String templateId, Map<String, Map<String, String>> data) {
        if (!wechatEnable) {
            log.info("微信推送未启用，模拟发送订阅消息: openid={}, templateId={}", openid, templateId);
            return true;
        }

        try {
            String token = getAccessToken();
            if (token == null) {
                log.error("获取 access_token 失败，无法发送订阅消息");
                return false;
            }

            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("touser", openid);
            requestBody.put("template_id", templateId);
            requestBody.put("data", data);

            String url = "/cgi-bin/message/subscribe/send?access_token=" + token;
            String response = webClient.post()
                    .uri(url)
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block();

            log.info("微信订阅消息发送响应: {}", response);

            JSONObject result = JSON.parseObject(response);
            Integer errcode = result.getInteger("errcode");
            if (errcode != null && errcode == 0) {
                log.info("微信订阅消息发送成功: openid={}", openid);
                return true;
            } else {
                String errmsg = result.getString("errmsg");
                log.error("微信订阅消息发送失败: errcode={}, errmsg={}", errcode, errmsg);
                return false;
            }
        } catch (Exception e) {
            log.error("发送微信订阅消息异常", e);
            return false;
        }
    }

    private synchronized String getAccessToken() {
        if (accessToken != null && tokenExpireTime != null && LocalDateTime.now().isBefore(tokenExpireTime)) {
            return accessToken;
        }

        try {
            String url = String.format(
                    "/cgi-bin/token?grant_type=client_credential&appid=%s&secret=%s",
                    appid, secret
            );

            String response = webClient.get()
                    .uri(url)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block();

            log.info("获取 access_token 响应: {}", response);

            JSONObject result = JSON.parseObject(response);
            Integer errcode = result.getInteger("errcode");
            if (errcode != null && errcode != 0) {
                log.error("获取 access_token 失败: errcode={}, errmsg={}", errcode, result.getString("errmsg"));
                return null;
            }

            accessToken = result.getString("access_token");
            Integer expiresIn = result.getInteger("expires_in");
            if (expiresIn != null) {
                tokenExpireTime = LocalDateTime.now().plusSeconds(expiresIn - 300);
            }

            log.info("获取 access_token 成功，有效期至: {}", tokenExpireTime);
            return accessToken;
        } catch (Exception e) {
            log.error("获取 access_token 异常", e);
            return null;
        }
    }
}
