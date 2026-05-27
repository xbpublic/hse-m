# Figma 素材导出与小程序落地规范

本文用于约束后续 Figma 设计稿导出 SVG/PNG，以及在微信小程序中落地 UI 的方式。

## 核心原则

- 页面布局不要导出成整张 SVG/PNG，应使用 `WXML + WXSS` 还原。
- 按钮、卡片、导航栏、状态标签等 UI 结构，应使用小程序代码实现。
- 只有图标、头像、二维码、课程封面、插画等视觉资产，才导出为本地资源。
- Figma MCP 返回的 `https://www.figma.com/api/mcp/asset/...` 是临时静态素材地址，只适合开发预览，不适合正式上线。
- 正式项目应将素材下载并放入小程序本地 `assets/` 目录。

## 不要这样做

不要选中整个页面 Frame 后导出为 SVG，例如：

```text
首页.svg
课程预约.svg
我的档案.svg
```

这种方式会让页面变成一张死图，无法交互、无法动态更新文字和数据，也不利于适配不同屏幕。

也不要把普通按钮整体导出成 SVG。按钮应拆成：

```text
按钮容器：view/button
按钮背景：WXSS background
圆角阴影：WXSS border-radius / box-shadow
按钮文字：text
按钮图标：SVG/PNG
点击事件：bindtap / JS
```

## 应该导出的内容

适合导出 SVG：

- 底部导航图标
- 返回、菜单、更多、关闭等系统图标
- 铃铛、定位、时间、客服、首页等功能图标
- 会员钻石图标
- 课程类型图标，如乒乓球、绘画、日历等

适合导出 PNG/JPG：

- 用户头像
- 二维码
- 课程封面图
- 活动宣传图
- 复杂插画或含照片的视觉图

不应导出为图片的内容：

- 页面整体
- 普通按钮
- 卡片背景
- 页面背景
- 导航栏
- 普通标题和正文
- 列表布局
- 间距和分隔结构

## 推荐目录结构

小程序中建议使用以下资源目录：

```text
miniapp-auth-test/
  assets/
    icons/
      nav/
        scan.svg
        book.svg
        profile.svg
      common/
        bell.svg
        diamond.svg
      activity/
        pingpong.svg
        palette.svg
      system/
        menu.svg
        more.svg
        capsule-circle.svg
    images/
      avatar/
        zhang-sanfeng.png
      qr/
        checkin.png
    covers/
      course/
        tai-chi.png
        smartphone.png
```

## Figma 图层命名规范

导出文件默认使用 Figma 图层名。为了导出后自动形成清晰目录，图层命名建议使用 `/`：

```text
icons/nav/scan
icons/nav/book
icons/nav/profile
icons/common/bell
icons/common/diamond
icons/activity/pingpong
icons/activity/palette
images/avatar/zhang-sanfeng
images/qr/checkin
covers/course/tai-chi
```

避免使用无语义名称：

```text
Container
Icon
Vector
Button - BOOK (Active)
AB6AXuCsHHg7YslpQc5...
```

## Figma 导出步骤

1. 展开页面图层，选中具体图标或图片，不要选中整个页面 Frame。
2. 如果一个图标由多个 Vector 组成，先组合成一个 Group 或 Frame。
3. 给该组命名，例如 `icons/common/bell`。
4. 右侧面板找到 `Export`，点击 `+`。
5. 图标选择 `SVG`，图片选择 `PNG/JPG`。
6. 多个素材设置好 Export 后，使用 `File > Export` 批量导出。
7. 将导出的文件放入小程序 `assets/` 目录。
8. 在 JS/WXML 中引用本地路径。

示例：

```js
assets: {
  diamond: '/assets/icons/common/diamond.svg',
  bell: '/assets/icons/common/bell.svg',
  avatar: '/assets/images/avatar/zhang-sanfeng.png',
  qr: '/assets/images/qr/checkin.png'
}
```

```xml
<image class="diamond" src="{{assets.diamond}}" mode="aspectFit" />
```

## SVG 导出建议

- SVG 主要用于图标。
- 图标导出倍率保持 `1x`。
- 图标中尽量不要包含文字。
- 如果确实包含文字，建议转轮廓，避免字体缺失。
- 简单图标优先 SVG，复杂视觉优先 PNG。
- 若 SVG 在真机显示异常，可转为 PNG 兜底。

## PNG/JPG 导出建议

- 头像、二维码、封面图优先 PNG/JPG。
- 二维码建议使用 PNG，保证识别稳定。
- 普通图片可导出 `2x`。
- 需要高清显示的图片可导出 `3x`。
- 大图不宜全部放入小程序主包，后续正式项目可考虑 CDN 或分包。

## 权限说明

- 普通 SVG/PNG 导出通常不要求 Figma Professional。
- 一般有查看权限即可导出，但文件所有者或团队管理员可能限制复制、分享和导出。
- Slice 工具通常需要编辑权限。
- Dev Mode 更适合开发检查和交付，通常需要付费计划中的 Full seat 或 Dev seat。

## 推荐工作流

```text
Figma 页面：用于设计和视觉验收
Figma 开发素材页：集中整理需要导出的图标和图片
SVG/PNG：导出后放入小程序 assets 目录
WXML/WXSS：负责页面布局、按钮、卡片和文字
JS：负责数据、事件和交互逻辑
```

一句话要求：**页面和组件用代码搭建，图标和图片才作为素材导出。**
