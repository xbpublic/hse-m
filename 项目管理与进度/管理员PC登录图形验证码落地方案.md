# 管理员 PC 登录图形验证码落地方案

更新时间：2026-04-23

适用范围：

- 管理员 PC 端密码登录
- 后端统一认证模块
- 管理端前端登录页联调
- 测试与验收回归

不包含：

- 老干部端
- 小程序端
- 短信验证码登录改造
- 微信登录改造
- 第三方行为验证码接入

---

## 1. 背景与目标

当前统一认证模块已经具备以下能力：

1. 记录密码登录失败次数
2. 达到阈值后要求验证码
3. 达到更高阈值后暂时锁定

但当前缺口也很明显：

1. 只有“要求验证码”的判断，没有“验证码生成与校验”闭环
2. `POST /api/auth/password/login` 目前只有 `captchaCode`，没有 `captchaId`
3. 没有独立验证码接口
4. 没有图形验证码错误码体系
5. 没有验证码 Redis 设计与防重放方案
6. 没有对应的产品级测试用例

本方案目标是补齐“管理员 PC 端密码登录”的图形验证码闭环，使登录安全能力具备可联调、可测试、可维护、可上线的基本条件。

---

## 2. 本次已确认的产品口径

### 2.1 生效范围

- 仅针对管理员 PC 端密码登录生效
- 仅改造 `POST /api/auth/password/login`
- 不改造老干部端认证链路
- 不改造短信登录和微信登录链路

### 2.2 触发与锁定规则

- 连续失败 `3` 次后，登录必须提交图形验证码
- 连续失败 `5` 次后，账号进入暂时锁定
- 暂时锁定时长：本方案暂按当前代码默认值 `15 分钟` 落地

说明：

- 上述锁定时长目前作为本轮落地假设使用
- 若后续产品确认改为 `30 分钟`，只需要调整策略配置与测试文档，不影响整体方案结构

### 2.3 验证码形式

- 第一阶段采用图形验证码
- 不接第三方行为验证码
- 验证码仅在需要时展示
- 验证码刷新后，旧验证码立即失效

---

## 3. 当前代码现状与核心缺口

当前现状：

1. `POST /api/auth/precheck` 已能返回 `needCaptcha`
2. `POST /api/auth/password/login` 已能判断“当前是否必须输入验证码”
3. `auth_security_state` 已能记录失败次数、验证码标记和锁定时间

当前缺口：

1. 缺少验证码生成接口
2. 缺少验证码图片内容返回
3. 缺少验证码唯一标识 `captchaId`
4. 缺少验证码内容存储结构
5. 缺少验证码过期、单次使用、错误次数控制
6. 缺少验证码生成频控
7. 缺少验证码专用错误码
8. 缺少验证码联调与回归测试标准

结论：

- 当前代码属于“风控门槛半成品”
- 还不能算完整的产品级验证码能力

---

## 4. 落地原则

本轮方案遵循以下原则：

1. 最小改造范围
   只改管理员 PC 端密码登录，不扩大到其他端和其他登录方式。

2. 接口职责清晰
   `precheck` 继续负责“是否需要验证码”的提示。
   验证码生成由独立接口负责。
   登录接口只负责校验和登录。

3. Redis 承载短生命周期挑战数据
   验证码是高频、短时、可丢失、防重放的数据，适合放 Redis，不落 MySQL。

4. 服务拆分清晰
   不把所有逻辑继续堆到 `UnifiedAuthService`。
   单独抽出验证码服务，便于后续维护和扩展。

5. 统一错误码与统一响应结构
   不依赖 `message` 文案作为前端分支判断依据。

6. 对前端联调友好
   验证码图片直接通过统一 JSON 响应返回，不额外增加复杂文件下载接口。

---

## 5. 目标交互流程

### 5.1 未触发验证码时

1. 前端调用 `POST /api/auth/precheck`
2. 返回 `needCaptcha = false`
3. 前端仅展示账号密码输入框
4. 调用 `POST /api/auth/password/login`
5. 登录成功

### 5.2 已触发验证码时

1. 前端调用 `POST /api/auth/precheck`
2. 返回 `needCaptcha = true`
3. 前端调用 `POST /api/auth/captcha`
4. 后端返回 `captchaId + captchaImageBase64 + expireInSeconds`
5. 前端展示图形验证码
6. 用户输入验证码
7. 前端调用 `POST /api/auth/password/login`，同时提交 `captchaId + captchaCode`
8. 后端先校验验证码，再校验密码
9. 登录成功后清空失败计数与验证码需求标记

### 5.3 用户刷新验证码时

1. 前端再次调用 `POST /api/auth/captcha`
2. 生成新的 `captchaId`
3. 旧验证码立即失效
4. 页面只保留最新验证码

### 5.4 验证码错误或过期时

1. 登录失败
2. 返回专用错误码
3. 前端提示用户重新输入或刷新验证码
4. 必要时前端自动重新拉取新验证码

---

## 6. 接口改造方案

## 6.1 保留接口：`POST /api/auth/precheck`

用途：

- 判断当前账号登录时是否需要验证码

本轮是否改接口结构：

- 不改原有路径
- 不改原有主要语义
- 可在返回中补充更明确的字段说明，但不是必须项

当前建议：

- 保持现有返回结构
- 前端仍然先调 `precheck`
- 但最终强校验必须以登录接口实际判断为准

说明：

- `precheck` 只是前置提示
- 不能因为前端没调 `precheck` 就跳过验证码安全校验

---

## 6.2 新增接口：`POST /api/auth/captcha`

用途：

- 生成管理员密码登录图形验证码挑战

是否需要登录：

- 不需要登录

是否需要幂等：

- 不需要

是否需要限流：

- 需要

请求体建议：

```json
{
  "scene": "PASSWORD_LOGIN",
  "identity": "admin",
  "deviceId": "pc-chrome-admin-001",
  "traceId": "trace-auth-captcha-001"
}
```

字段说明：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `scene` | `string` | 是 | 固定传 `PASSWORD_LOGIN` |
| `identity` | `string` | 是 | 登录账号，如 `admin` |
| `deviceId` | `string` | 否 | 设备标识，用于风控与限流 |
| `traceId` | `string` | 否 | 调试追踪标识 |

成功响应 `data` 建议：

```json
{
  "captchaId": "cpt_01HXYZABCDEF",
  "captchaImageBase64": "PHN2ZyB4bWxucz0iaHR0cDovL3d3dy53My5vcmcvMjAwMC9zdmciPjwvU3ZnPg==",
  "mimeType": "image/svg+xml",
  "expireInSeconds": 180,
  "required": true
}
```

字段说明：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `captchaId` | `string` | 本次验证码挑战唯一标识 |
| `captchaImageBase64` | `string` | 图形验证码内容，前端可直接拼接 data url 展示 |
| `mimeType` | `string` | 当前建议固定 `image/svg+xml` |
| `expireInSeconds` | `number` | 过期秒数，建议 `180` |
| `required` | `boolean` | 当前是否必须输入验证码，方便前端兼容处理 |

说明：

- 本接口不负责判断密码是否正确
- 本接口只生成一次登录挑战
- 本接口调用成功并不代表登录一定成功

---

## 6.3 改造接口：`POST /api/auth/password/login`

当前请求体：

```json
{
  "identity": "admin",
  "password": "Admin@123456",
  "captchaCode": "1234",
  "deviceId": "pc-chrome-admin-001",
  "traceId": "trace-auth-login-001"
}
```

目标请求体：

```json
{
  "identity": "admin",
  "password": "Admin@123456",
  "captchaId": "cpt_01HXYZABCDEF",
  "captchaCode": "A7K9",
  "deviceId": "pc-chrome-admin-001",
  "traceId": "trace-auth-login-001"
}
```

新增字段：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `captchaId` | `string` | 条件必填 | 触发验证码时必填 |
| `captchaCode` | `string` | 条件必填 | 触发验证码时必填 |

登录接口处理顺序建议：

1. 查询账号绑定关系
2. 校验账号状态是否可登录
3. 读取安全状态 `failCount / captchaRequired / lockUntil`
4. 若已锁定，直接返回锁定错误
5. 判断当前是否必须验证码
6. 若必须验证码，则先校验 `captchaId + captchaCode`
7. 验证码通过后再校验密码
8. 密码成功后重置安全状态
9. 签发登录态并返回 token

特别说明：

- 绝不能只因为 `precheck` 没调或前端漏传就绕过验证码要求
- 验证码校验必须以内层登录逻辑为最终标准

---

## 7. 为什么必须引入 `captchaId`

如果继续只保留 `captchaCode`，将存在以下问题：

1. 无法区分用户提交的是哪一次验证码
2. 无法支持刷新验证码后旧验证码失效
3. 无法支持多个页签并发登录场景
4. 无法把验证码与账号、设备、IP 绑定
5. 无法实现单次使用
6. 无法防止验证码重放

因此本轮必须新增：

- `captchaId`
- Redis 验证码挑战对象

这是产品级落地的必要条件，不是可选优化项。

---

## 8. Redis 设计方案

## 8.1 设计目标

验证码数据应满足：

1. 短生命周期
2. 高并发读写
3. 单次使用
4. 可快速过期
5. 不需要长期保存

因此建议全部放 Redis，不落库。

---

## 8.2 验证码挑战 Key

Key：

```text
auth:captcha:challenge:{captchaId}
```

Value 建议结构：

```json
{
  "scene": "PASSWORD_LOGIN",
  "identityDigest": "sha256(identity)",
  "deviceId": "pc-chrome-admin-001",
  "ip": "127.0.0.1",
  "answerDigest": "sha256(answer + salt)",
  "issuedAt": "2026-04-23T16:30:00+08:00",
  "expireAt": "2026-04-23T16:33:00+08:00",
  "attemptCount": 0,
  "maxAttempts": 5
}
```

说明：

- 不明文存验证码答案
- `identity` 建议摘要化后再存
- `attemptCount` 用于控制错误输入次数
- `maxAttempts` 建议 `5`

TTL：

- 建议 `180` 秒

删除时机：

1. 验证成功后立即删除
2. 达到最大错误次数后立即删除
3. 用户刷新验证码时，旧验证码立即删除
4. 自然超时后 Redis 自动过期

---

## 8.3 活跃验证码映射 Key

Key：

```text
auth:captcha:active:PASSWORD_LOGIN:{identityDigest}:{deviceId}
```

Value：

```text
{captchaId}
```

用途：

1. 同一账号 + 同一设备只保留一个有效验证码
2. 用户刷新验证码时能精准废弃旧挑战
3. 防止短时间内积累多个有效验证码

TTL：

- 与验证码挑战保持一致

---

## 8.4 验证码请求限流 Key

Key 建议：

```text
auth:captcha:rate:ip:{ip}
auth:captcha:rate:identity:{identityDigest}
auth:captcha:rate:device:{deviceId}
```

用途：

1. 控制图形验证码生成频率
2. 防止接口被刷
3. 防止单账号被恶意消耗资源

建议策略：

- 单 IP 每分钟最多 `10` 次
- 单账号每分钟最多 `5` 次
- 单设备每分钟最多 `5` 次

说明：

- 该数值可先作为默认值落地
- 后续可抽配置项

---

## 9. 验证码内容生成方案

## 9.1 形式选择

本轮建议使用：

- `SVG` 图形验证码

不建议第一阶段使用：

- Java2D PNG 输出
- 第三方行为验证码
- 极验、阿里云等外部依赖

原因：

1. SVG 依赖更少
2. 生成逻辑更轻
3. 本地和测试环境更稳定
4. 便于通过统一 JSON 返回
5. 方便联调与自动化测试

---

## 9.2 内容规则

建议规则：

- 长度：`4` 位
- 字符集：数字 + 大写字母
- 排除易混淆字符：`0 O I 1 L`
- 大小写不敏感
- 加入轻度干扰线与噪点
- 每次随机旋转角度和位置

说明：

- 第一阶段不追求极强对抗能力
- 重点是先补齐完整闭环与基础防刷能力

---

## 10. 错误码设计

当前通用错误码体系不足以支撑图形验证码场景，本轮需新增认证错误码。

建议新增：

| 错误码 | HTTP 状态码 | 标准提示 | 说明 |
| --- | --- | --- | --- |
| `AUTH_CAPTCHA_REQUIRED` | `400` | 请输入验证码后再登录 | 达到验证码阈值但未提交验证码 |
| `AUTH_CAPTCHA_INVALID` | `400` | 图形验证码错误 | 验证码不匹配 |
| `AUTH_CAPTCHA_EXPIRED` | `400` | 图形验证码已过期，请刷新后重试 | 挑战已过期 |
| `AUTH_CAPTCHA_NOT_FOUND` | `400` | 图形验证码不存在或已失效 | `captchaId` 不存在或已删除 |
| `AUTH_CAPTCHA_USED` | `400` | 图形验证码已失效，请刷新后重试 | 已使用或被刷新覆盖 |
| `AUTH_CAPTCHA_REQUEST_TOO_FREQUENT` | `429` | 获取验证码过于频繁，请稍后再试 | 验证码生成频控 |
| `AUTH_ACCOUNT_LOCKED` | `423` 或 `400` | 账号已锁定，请稍后再试 | 达到锁定阈值 |

建议说明：

1. 当前项目已使用统一响应结构和错误码体系
2. 不应继续用通用 `BAD_REQUEST` 承担验证码业务错误
3. 前端必须根据 `code` 判断，而不是只看 `message`

关于 `AUTH_ACCOUNT_LOCKED` 的 HTTP 状态码建议：

- 若项目希望更细粒度，可用 `423 Locked`
- 若希望尽量减少状态码种类，也可继续使用 `400`

本轮更推荐：

- `AUTH_ACCOUNT_LOCKED` 使用 `423`

如果你希望全项目维持保守风格，也可以统一收敛为 `400 + 业务码`。

---

## 11. 后端代码改造范围

## 11.1 控制器层

文件：

- `backend/src/main/java/com/olderadmin/controller/UnifiedAuthController.java`

需要改造：

1. 新增 `POST /api/auth/captcha`
2. 扩展 `PasswordLoginRequest`
   增加 `captchaId`
3. 保持 `precheck` 路径不变

---

## 11.2 服务层

建议新增独立服务：

- `LoginCaptchaService`

职责建议：

1. 生成图形验证码
2. 生成 `captchaId`
3. 写入 Redis 挑战对象
4. 校验验证码
5. 处理验证码过期、重放、单次使用
6. 处理验证码限流
7. 销毁旧验证码

原因：

- 避免把验证码逻辑继续堆进 `UnifiedAuthService`
- 保持认证主链路职责清晰

`UnifiedAuthService` 只负责：

1. 判断当前是否需要验证码
2. 在需要时调用 `LoginCaptchaService.verify(...)`
3. 成功后继续密码校验

---

## 11.3 安全配置

文件：

- `backend/src/main/java/com/olderadmin/config/SecurityConfig.java`

需要改造：

1. 将 `POST /api/auth/captcha` 加入匿名访问白名单
2. 保持现有 `/api/auth/precheck`、`/api/auth/password/**` 匿名可访问

---

## 11.4 错误码与异常

文件：

- `backend/src/main/java/com/olderadmin/common/code/ErrorCodes.java`
- `backend/src/main/java/com/olderadmin/exception/BizException.java`
- `backend/src/main/java/com/olderadmin/exception/GlobalExceptionHandler.java`

需要改造：

1. 补充 `AUTH_CAPTCHA_*`
2. 补充 `AUTH_ACCOUNT_LOCKED`
3. 登录链路抛出专用业务码

目标：

- 所有验证码场景返回稳定错误码
- 前端、测试、日志都能按错误码定位

---

## 12. 前端联调影响

虽然本轮先只做后端接口，但必须提前明确前端行为，否则后端做完也难联调。

管理员 PC 登录页后续需支持：

1. 首屏先调 `precheck`
2. 若 `needCaptcha = true`，则调 `POST /api/auth/captcha`
3. 展示图形验证码图片
4. 登录时提交 `captchaId + captchaCode`
5. 验证码错误或过期时允许刷新
6. 登录成功后清空页面中的验证码状态

建议前端规则：

1. 验证码错误后自动刷新一次新验证码
2. 验证码过期后自动提示“请重新获取验证码”
3. 避免页面缓存旧 `captchaId`

---

## 13. 测试方案

## 13.1 正向用例

1. 未触发验证码时，管理员密码登录成功
2. 连续失败达到 3 次后，`precheck.needCaptcha = true`
3. 触发验证码后，获取验证码成功
4. 正确验证码 + 正确密码，登录成功
5. 登录成功后，安全状态被重置

## 13.2 异常用例

1. 触发验证码后未传 `captchaId`
2. 触发验证码后未传 `captchaCode`
3. `captchaId` 不存在
4. 验证码错误
5. 验证码过期
6. 验证码被刷新覆盖
7. 已成功使用的验证码重复提交
8. 同一验证码换账号提交
9. 同一验证码换设备提交

## 13.3 锁定用例

1. 连续失败达到 5 次后账号锁定
2. 锁定期间登录返回锁定错误
3. 锁定到期后可重新登录

## 13.4 频控用例

1. 同 IP 高频刷新验证码
2. 同账号高频刷新验证码
3. 同设备高频刷新验证码

## 13.5 回归用例

1. 不影响退出登录黑名单逻辑
2. 不影响刷新 Token
3. 不影响设施资源模块现有鉴权
4. 不影响短信验证码登录

---

## 14. 实施顺序

建议按以下顺序推进：

1. 先定接口契约
   明确 `POST /api/auth/captcha` 和 `POST /api/auth/password/login` 的目标入参出参。

2. 再定错误码文档
   先补 `AUTH_CAPTCHA_*` 和 `AUTH_ACCOUNT_LOCKED`。

3. 再做后端服务改造
   先实现生成、校验、过期、单次使用、频控。

4. 再补集成测试
   特别覆盖阈值、过期、锁定、重复使用。

5. 最后同步测试手册与接口台账
   方便后续前端联调和人工验收。

---

## 15. 本轮交付物清单

本轮方案落地后，后续代码阶段应至少产出以下内容：

1. 新增验证码接口代码
2. 登录接口入参扩展代码
3. Redis 验证码挑战实现
4. 统一错误码补充
5. 集成测试
6. 接口文档同步
7. 测试手册同步

---

## 16. 风险与注意事项

1. `precheck` 只做前置提示，不能当最终安全校验
2. 验证码必须和 `identity + deviceId` 绑定，避免串用
3. 验证码必须单次使用，避免重放
4. 刷新后旧验证码必须失效
5. 错误码必须稳定，不能只靠 message
6. 本轮只做管理员 PC，不要把小程序一起拉进来

---

## 17. 结论

本方案不是“给登录接口多加一个字段”这么简单，而是为管理员 PC 端密码登录补齐一整套图形验证码挑战机制。

本轮建议的最终落地方向是：

1. 保留 `precheck`
2. 新增 `POST /api/auth/captcha`
3. 登录接口新增 `captchaId`
4. 验证码数据进 Redis，不落 MySQL
5. 引入专用 `AUTH_CAPTCHA_*` 错误码
6. 只覆盖管理员 PC 端
7. 失败 3 次要求验证码，失败 5 次锁定 15 分钟

后续编码阶段，应严格按本方案推进，避免再次出现“前端要求验证码、后端却没有完整验证码闭环”的半成品状态。
