package com.hugmom.back.scheduler;

import com.hugmom.back.entity.FamilyMember;
import com.hugmom.back.entity.SafetyMessage;
import com.hugmom.back.entity.User;
import com.hugmom.back.mapper.FamilyMemberMapper;
import com.hugmom.back.mapper.SafetyMessageMapper;
import com.hugmom.back.mapper.UserMapper;
import com.hugmom.back.service.WechatService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class SafetyMessageScheduler {

    @Autowired
    private SafetyMessageMapper safetyMessageMapper;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private FamilyMemberMapper familyMemberMapper;

    @Autowired
    private WechatService wechatService;

    @Value("${hugmom.safety.template-id:}")
    private String templateId;

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @Scheduled(fixedDelayString = "${hugmom.safety.scan-interval:30000}")
    public void processScheduledMessages() {
        try {
            List<SafetyMessage> pendingMessages = safetyMessageMapper.selectPendingMessagesToSend();
            if (pendingMessages == null || pendingMessages.isEmpty()) {
                return;
            }

            log.info("扫描到 {} 条待发送的定时消息", pendingMessages.size());

            for (SafetyMessage message : pendingMessages) {
                processSingleMessage(message);
            }
        } catch (Exception e) {
            log.error("处理定时消息时发生异常", e);
        }
    }

    private void processSingleMessage(SafetyMessage message) {
        try {
            User user = userMapper.selectByUserId(message.getUserId());
            if (user == null || user.getOpenid() == null || user.getOpenid().isEmpty()) {
                log.warn("用户不存在或未绑定微信，无法发送消息: userId={}", message.getUserId());
                safetyMessageMapper.updateStatus(message.getMessageId(), "failed");
                return;
            }

            FamilyMember member = familyMemberMapper.selectByMemberId(message.getMemberId());
            String memberName = (member != null) ? member.getName() : "亲人";

            Map<String, Map<String, String>> data = buildMessageData(message, memberName);

            boolean success = wechatService.sendSubscribeMessage(user.getOpenid(), templateId, data);

            if (success) {
                safetyMessageMapper.updateStatus(message.getMessageId(), "sent");
                log.info("定时消息发送成功: messageId={}", message.getMessageId());
            } else {
                safetyMessageMapper.updateStatus(message.getMessageId(), "failed");
                log.warn("定时消息发送失败: messageId={}", message.getMessageId());
            }
        } catch (Exception e) {
            log.error("处理定时消息失败: messageId={}", message.getMessageId(), e);
            try {
                safetyMessageMapper.updateStatus(message.getMessageId(), "failed");
            } catch (Exception ex) {
                log.error("更新消息状态失败: messageId={}", message.getMessageId(), ex);
            }
        }
    }

    private Map<String, Map<String, String>> buildMessageData(SafetyMessage message, String memberName) {
        Map<String, Map<String, String>> data = new HashMap<>();

        Map<String, String> thing1 = new HashMap<>();
        thing1.put("value", memberName + "的平安消息");
        data.put("thing1", thing1);

        Map<String, String> thing2 = new HashMap<>();
        thing2.put("value", message.getContent() != null ? message.getContent() : "平安");
        data.put("thing2", thing2);

        Map<String, String> time3 = new HashMap<>();
        String sendTimeStr = (message.getSendTime() != null) 
                ? message.getSendTime().format(FORMATTER) 
                : "刚刚";
        time3.put("value", sendTimeStr);
        data.put("time3", time3);

        return data;
    }
}
