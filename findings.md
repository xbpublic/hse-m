# Findings

## 2026-05-19 活动与预约模块实现

- Figma 中可用的三张新稿在 `Pages` 页面：排课工作台、课程表管理、新增长期课程；场次详情本轮可作为抽屉状态在排课工作台中实现，不强依赖单独 Figma Frame。
- 产品方向已确认：不做拖拽排课；排课工作台以查看与点击空时段创建为核心；课程表模板只定义时间结构；长期课程使用模板时段生成场次。
- 工作区存在既有未提交改动，尤其包含活动、场地、认证、前端布局等文件，必须在读清楚现状后进行局部改动。
- 页面验证发现 `/venues?page=1&size=300` 会触发后端分页上限 200 的校验错误，导致排课工作台无法默认选中场地；已改为 `size=200` 并保留基础数据请求局部容错。
- 按钮验证发现“替换场次”前端原先提交 `CREATE_NEW`，与后端 DTO 枚举不一致；已改为 `CANCEL_OLD_AND_CREATE_NEW`，并增加替换原因必填校验。

## 2026-05-09 微信预约订阅提醒

- 项目已启用 Spring Scheduling，现有 `ActivityBookingReconcileService` 可作为定时任务风格参考。
- 微信 openid/unionid 已通过 `user_auth_binding` 的 `WECHAT` 绑定保存，可复用为订阅消息接收人定位，不需要新建身份链路。
- 小程序联调工程位于 `miniapp-auth-test/`，当前只有 `pages/auth/index` 一个页面，预约验收和码复制都集中在该页。
- 用户端活动预约接口已在 `/api/user/activity-bookings`，确认成功状态为 `BOOKED`，可作为订阅提醒筛选条件。
- 后端 `WechatAuthService` 已有 access_token 缓存逻辑，订阅消息发送应复用它，不重复实现 token 获取与 Redis 缓存。
- 微信服务端订阅消息接口需要 `touser/template_id/page/data/miniprogram_state/lang` 等字段；`data` 中的 keyword key 必须与微信后台模板一致。

## 2026-04-09 文件访问策略试点

- 后端明确的文件相关字段主要有：`UserAccount.idCardFrontUrl`、`UserAccount.idCardBackUrl`、`Banner.imageUrl`、`CertificateApplication.materials`。
- `UserPortalController` 普通资料接口会返回身份证图片字段；`ElderUserAdminController` 列表接口默认掩码，受控查看接口返回真实值。
- `Banner` 当前按普通字符串 URL 处理，初始化数据直接写了外部完整 URL。
- 前端缺少统一文件 URL 解析层：`ElderUserReviewView.vue` 直接消费身份证图片 URL，`BannerView.vue` 直接维护图片地址文本。
- 当前项目已完成统一来源解析、操作审计和基础环境分层，适合把“文件访问策略环境化”作为下一条工程主线。
- 用户已确认：身份证等政府证件当前不确定是否接入系统，因此本轮按“预留字段、非正式上线能力”处理。
- 已新增 `app.file.public-base-url` / `public-mode` 配置入口，并补前端 `VITE_FILE_PUBLIC_BASE_URL`。
- 已新增前端公开资源地址工具，Banner 管理页改为标准化预览 + 地址校验，不再只是纯文本输入。
- 已在后端 Banner 接口增加公开资源地址合法性校验，阻断本地路径、localhost、127.0.0.1、data/javascript/file 等明显非法值。
- 用户侧 `/api/user/profile` 现已不再直接返回身份证图片地址，改为保留上传状态布尔字段；审核侧继续通过受控接口查看原值。
- 浏览器级验证已确认：Banner 管理页可显示标准化预览，非法本地地址会在前端被提示拦截；老干部审核详情页已改为“未预留 / 已预留，需受控查看”的状态化表达。
- `CertificateApplication.materials` 的所有当前使用点都表现为普通字符串录入、展示和导出，已定性为“材料说明文本字段”。

## 2026-05-08 PC 场地管理页联调

- 设施资源接口已切换新版 DTO 与分页口径：楼栋 `/api/admin/buildings`、场地 `/api/venues`、设备目录 `/api/admin/equipment-catalog` 均返回 `records/total/page/pageSize`，并兼容旧 `size` 参数。
- 新增楼栋、场地、设备目录接口已支持 `X-Request-Id` 幂等创建；前端当前未传该请求头。
- 场地请求体正式字段包括 `buildingId/floorNo/floorLabel/roomNo/roomCode/doorplateNo/name/type/capacity/location/areaSquareMeters/openTime/closeTime/status/supportsRecurring/minBookingMinutes/maxBookingMinutes/managerUserId/description`。
- 后端 `VenueRequest.floorNo` 最小值是 `0`，前端当前楼层输入允许 `-5`，存在联调校验不一致。
- 当前 `VenueListView.vue` 一次性拉取固定数量记录，未消费 `total/pageSize`，楼栋、场地、设备目录在数据超过固定上限时统计和列表会失真。
- 已将 `VenueListView.vue` 改为消费新版分页：楼栋、场地、设备目录分别维护 `page/pageSize/total`，并提供 keyword/status/building/category 等查询条件。
- 已给新增楼栋、房间场地、设备目录请求补 `X-Request-Id`，与后端设施资源幂等创建口径对齐。
- 已把房间楼层输入最小值改为 `0`、最大值改为 `200`，并补楼栋/房间/设备状态编辑入口。
