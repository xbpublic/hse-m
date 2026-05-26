# Progress

## 2026-05-19

- 启动活动与预约模块从 Figma 原型到前后端实现的工作。
- 已确认用户要求：实现三个界面 UI、完整后端逻辑、完整测试验证，并将后端改动写入既有文档。
- 已切换根目录 `task_plan.md` 为本轮活动与预约实现计划。
- 当前工作区已有大量未提交改动，后续只做增量修改，不回滚用户已有内容。
- 已完成新版 `/activity-schedules` 三个界面：排课工作台、课程表管理、新增长期课程；场次详情作为排课工作台抽屉实现。
- 已完成后端课程表模板管理、长期课程按模板时段生成、冲突检查和周课表字段增强，并写入既有接口与存储文档。
- 已补充验证中发现的前端稳定性修复：场地列表请求页大小从 300 调整为后端允许的 200；替换场次按钮改用后端合法枚举 `CANCEL_OLD_AND_CREATE_NEW` 并要求填写原因。
- 已完成真实接口链验证：课程表模板增查改删、短期活动创建、周课表查询、场次详情/名单、改期、替换、取消、长期课程冲突检查和草稿生成均通过。
- 已完成 Chrome Headless 页面验证：工作台默认选中场地和课程表，空时段格子可见，点击空时段可打开“创建短期活动”弹窗。
- 已将活动与预约后端新增/修改内容同步到接口台账、预约编排设计和 4.3 人工测试手册，并补充小程序侧应调用接口、字段解释、幂等与课程表模板边界。

## 2026-05-09

- 启动微信预约订阅提醒实现。
- 已读取现有计划文件、微信认证服务、活动预约服务、用户端活动接口、调度服务和小程序联调页面。
- 已确认实现路径：新增订阅授权状态表、发送日志表、后端定时发送服务、小程序授权按钮和状态回传。
- 已将根目录任务计划切换为本次订阅提醒任务，并记录关键发现。
- 已新增后端订阅提醒模块：`WechatSubscriptionAuthorization`、`WechatSubscriptionSendLog`、对应 repository、`WechatActivityReminderService`、用户端订阅接口。
- 已扩展 `WechatAuthService`，复用现有 access_token 缓存并增加微信订阅消息发送封装。
- 已新增管理端验收接口：查询订阅消息发送日志，以及手动触发 TODAY/TOMORROW 指定日期提醒批次。
- 已在 `miniapp-auth-test` 首页加入“微信活动提醒”状态展示和 `wx.requestSubscribeMessage` 授权入口，并把授权结果回传后端。
- 已新增 `WechatActivityReminderServiceTest`，覆盖同一用户同一批次只发送一次、未授权用户跳过并落日志。
- 验证结果：`mvn -DskipTests compile` 通过；`mvn -Dtest=WechatActivityReminderServiceTest test` 通过；`node --check miniapp-auth-test/pages/auth/index.js` 通过。

## 2026-04-09

- 启动“文件访问策略整改”作为流程升级试点。
- 已读取 `software-dev-skills-workflow.md` 并评估当前研发流程规范性与稳定性。
- 已确认本地可用于试点的关键 skills：`planning-with-files-zh`、`security-threat-model`、`playwright`、`webapp-testing`、`skill-creator`。
- 已完成第一轮仓库扫描，识别出敏感文件、公开文件和待定字段三类对象。
- 已完成关键上下文校验：身份证等政府证件当前仅预留，不作为正式接入能力。
- 已完成第一轮实现：Banner 公开资源治理、文件地址环境化入口、身份证预留字段降暴露。
- 已完成验证：`mvn test`、`npm run build`，以及基于 Playwright CLI 的 Banner 管理页和老干部审核页浏览器级检查。
- 下一步：评估是否继续把 `materials` 字段收口为纯文本说明口径，并决定 Banner 是否进一步升级为标准资源引用值。

## 2026-05-08

- 启动 PC 管理端场地管理页联调适配。
- 已读取核心模块接口台账、设施资源相关 Controller/DTO、`VenueListView.vue` 与前端 HTTP 封装。
- 当前判断：后端设施资源接口基本已落地，新改动优先集中在前端页面契约对齐。
- 已完成 `frontend/src/views/VenueListView.vue` 改造：分页查询、筛选条件、状态展示/编辑、楼栋下拉选项、创建幂等请求头和场地字段校验口径均已对齐新版设施资源接口。
- 已运行 `npm run build`，前端构建通过；仅保留 Vite chunk size warning。
- 过程中一次 `rg` 行号查询因 PowerShell 引号解析失败，已换成单引号查询完成确认，不影响代码。
- 尝试启动前端 Vite dev server 时，沙箱内 `npm run dev` 触发 esbuild `spawn EPERM`；随后按规则申请沙箱外启动，但自动审批服务返回 502，未继续绕行。
