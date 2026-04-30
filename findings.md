# Findings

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
