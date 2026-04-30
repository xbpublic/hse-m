# 老干部小程序认证联调最小程序

这是一个最小可运行的微信小程序测试工程，用于验证：

- `wx.login()` 是否能拿到 `loginCode`
- 微信手机号授权是否能拿到 `phoneCode`
- 后端 `/api/auth/elder/wechat-login` 是否返回 `COMPLETE_PROFILE` 或 `LOGIN_SUCCESS`
- 后端 `/api/auth/elder/complete-profile` 是否能建档并自动登录
- `/api/auth/token/refresh` 和 `/api/auth/logout` 是否工作正常

## 使用方式

1. 打开微信开发者工具
2. 导入目录：`miniapp-auth-test`
3. 确认 AppID 为：`wx9ba0226420794f2e`
4. 真机或开发者工具中打开认证联调页
5. 按页面顺序点击：
   - 执行 `wx.login`
   - 执行手机号授权并请求后端
   - 若返回 `COMPLETE_PROFILE`，提交补录资料
   - 再测试刷新登录态与退出登录

## 当前默认后端域名

- `https://hselgb.hanhai.bj.cn`

如后续域名变化，修改：

- `pages/auth/index.js` 中的 `BASE_URL`
