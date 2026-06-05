# 对话记录

## 日期
2026-06-05

## 任务
修复 SafetyServiceImpl.sendSafetyMessage 将定时消息标记为 pending 后无调度器执行实际发送的问题，需引入 Spring Scheduler 实现周期扫描任务，处理到期消息的状态流转和微信推送通知逻辑。

---

## 问题分析

在 [SafetyServiceImpl.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-057/JY-057-20/back/src/main/java/com/hugmom/back/service/impl/SafetyServiceImpl.java) 中，`sendSafetyMessage` 方法将定时消息的状态设置为 `pending` 后，没有调度器来处理这些待发送的消息，导致消息永远停留在待发送状态。

---

## 解决方案

### 1. 启用 Spring Scheduling

在 [BackApplication.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-057/JY-057-20/back/src/main/java/com/hugmom/back/BackApplication.java) 上添加 `@EnableScheduling` 注解，启用 Spring 定时任务调度功能。

### 2. 数据访问层增强

在 [SafetyMessageMapper.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-057/JY-057-20/back/src/main/java/com/hugmom/back/mapper/SafetyMessageMapper.java) 中添加 `selectPendingMessagesToSend()` 方法，用于查询到期的待发送定时消息。

在 [SafetyMessageMapper.xml](file:///home/jiangyong/ws/bytedance/solo0601/JY-057/JY-057-20/back/src/main/resources/mapper/SafetyMessageMapper.xml) 中添加对应的 SQL 查询：
- 查询状态为 `pending`
- 是定时消息 (`is_scheduled = 1`)
- 定时时间已到 (`scheduled_time <= NOW()`)
- 按定时时间升序排列
- 限制 100 条

### 3. 微信推送功能

在 [WechatService.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-057/JY-057-20/back/src/main/java/com/hugmom/back/service/WechatService.java) 接口中添加 `sendSubscribeMessage()` 方法。

在 [WechatServiceImpl.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-057/JY-057-20/back/src/main/java/com/hugmom/back/service/impl/WechatServiceImpl.java) 中实现：
- `sendSubscribeMessage()`: 发送微信订阅消息
- `getAccessToken()`: 获取并缓存微信 access_token（带过期时间）

### 4. 定时任务调度器

创建 [SafetyMessageScheduler.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-057/JY-057-20/back/src/main/java/com/hugmom/back/scheduler/SafetyMessageScheduler.java) 类，实现：
- `processScheduledMessages()`: 周期扫描待发送的定时消息（默认每 30 秒扫描一次）
- `processSingleMessage()`: 处理单条消息的发送逻辑
- `buildMessageData()`: 构建微信订阅消息数据

### 5. 配置更新

在 [application.yml](file:///home/jiangyong/ws/bytedance/solo0601/JY-057/JY-057-20/back/src/main/resources/application.yml) 中添加：
- `hugmom.safety.scan-interval`: 定时消息扫描间隔（毫秒），默认 30 秒
- `hugmom.safety.template-id`: 微信订阅消息模板 ID

---

## 修改的文件列表

1. [BackApplication.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-057/JY-057-20/back/src/main/java/com/hugmom/back/BackApplication.java) - 添加 @EnableScheduling
2. [SafetyMessageMapper.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-057/JY-057-20/back/src/main/java/com/hugmom/back/mapper/SafetyMessageMapper.java) - 添加查询方法
3. [SafetyMessageMapper.xml](file:///home/jiangyong/ws/bytedance/solo0601/JY-057/JY-057-20/back/src/main/resources/mapper/SafetyMessageMapper.xml) - 添加 SQL
4. [WechatService.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-057/JY-057-20/back/src/main/java/com/hugmom/back/service/WechatService.java) - 添加接口方法
5. [WechatServiceImpl.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-057/JY-057-20/back/src/main/java/com/hugmom/back/service/impl/WechatServiceImpl.java) - 实现推送逻辑
6. [SafetyMessageScheduler.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-057/JY-057-20/back/src/main/java/com/hugmom/back/scheduler/SafetyMessageScheduler.java) - 新建定时任务类
7. [application.yml](file:///home/jiangyong/ws/bytedance/solo0601/JY-057/JY-057-20/back/src/main/resources/application.yml) - 添加配置
8. [SafetyServiceImpl.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-057/JY-057-20/back/src/main/java/com/hugmom/back/service/impl/SafetyServiceImpl.java) - 移除 TODO 注释

---

## 工作流程

1. 用户创建定时消息 → 消息状态设为 `pending` 存入数据库
2. `SafetyMessageScheduler` 每 30 秒扫描一次数据库
3. 找到已到期的 `pending` 消息
4. 查询用户的微信 openid，组装消息内容
5. 调用微信订阅消息 API 发送推送
6. 根据发送结果更新消息状态为 `sent` 或 `failed`

---

## 验证结果

代码已通过 Maven 编译验证，BUILD SUCCESS。
