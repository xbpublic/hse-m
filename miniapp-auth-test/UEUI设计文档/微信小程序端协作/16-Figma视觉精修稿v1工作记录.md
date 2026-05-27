# 16-Figma视觉精修稿v1工作记录

更新时间：2026-05-16

## Figma 页面

```text
文件：silver-v1.1-260507
页面：微信小程序端-UEUI-260515-v4-视觉精修稿v1
来源页面：微信小程序端-UEUI-260515-v4-中保真设计稿v2
```

Figma 文件链接：

```text
https://www.figma.com/design/3VOynOPgJr0dmShfPXex16/silver-v1.1-260507
```

## 本次操作结果

本次已通过 Figma MCP `use_figma` 完成第一轮视觉精修准备动作。

| 项目 | 数量/结果 |
| --- | --- |
| 从中保真 v2 复制顶层对象 | 39 个 |
| 新增视觉精修辅助板 | 3 个 |
| 当前顶层对象合计 | 42 个 |
| 中文字体统一 | 611 个文本节点，均为 `Noto Sans SC` |
| 替换文字型图标 | 26 个 |
| 标记图片资源区 | 9 个 |
| 新增 SVG 图标候选资源 | 18 个 |
| `EXPORT/` 图层 | 26 个 |
| `COMP/` 图层 | 8 个 |
| `FLOW/` 图层 | 约 60 个 |
| Prototype reactions | 49 条 |

## 新增辅助板

### 视觉精修说明与设计令牌

用途：

- 说明视觉精修稿 v1 的来源、目的和落地原则。
- 展示核心颜色令牌。
- 明确字体、按钮高度、点击区等适老化约束。

### EXPORT/图标资源板-SVG

用途：

- 放置第一批统一 SVG 图标候选。
- 图层以 `EXPORT/ic-*` 命名。
- 图标风格暂按单色线性图标统一，后续可替换为 Material Symbols Outlined 或项目自定义 SVG。

当前包含：

```text
ic-home
ic-calendar
ic-scan
ic-user
ic-qrcode
ic-location
ic-clock
ic-capacity
ic-course
ic-activity
ic-venue
ic-service
ic-notice
ic-success
ic-warning
ic-error
ic-chevron-right
ic-close
```

### COMP/组件规范样例

用途：

- 展示主按钮、次按钮、名额标签、日期按钮、时段按钮、资源卡等组件样式。
- 明确这些控件不导出为图片，由微信小程序前端组件实现。

## 图片资源区处理

本次未直接生成真实 AI 图片，而是先把原来的“后续替换为真实图片/插画”占位区改成可识别的轻量示意图片区，并标记为 `EXPORT/img-*`。

已标记图片区：

```text
EXPORT/img-00-01-welcome
EXPORT/img-01-01-activity-thumb
EXPORT/img-01-02-center-intro
EXPORT/img-02-01-pingpong
EXPORT/img-02-04-chess
EXPORT/img-02-01-pingpong
EXPORT/img-03-01-dance-course
EXPORT/img-05-01-register
EXPORT/img-05-03-visitor-member
```

说明：

- `02-01` 和 `02-05` 当前都使用乒乓球资源示意，因此会出现同一语义图片资源在不同页面复用。
- 后续若正式生成 AI 图片，应同步更新 `15-AI生成图片记录.md`。
- 后续若获得真实场馆照片，可按同名资源替换，页面编号和前端映射不变。

## 图标处理

本次把部分原先用文字表达的图标替换为矢量图标，包括：

```text
QR
⌗
＋
人
‹
```

处理原则：

- 底部导航、返回、扫码、预约、我的、二维码等常见入口不再依赖文字符号表达。
- 图标仍保留为 Figma 可编辑矢量节点。
- 最终前端应使用 `assets/icons/ic-*.svg`，不要使用 Figma 页面截图。

## Prototype 状态

本次重新写入视觉精修稿 v1 内部的 Prototype 主流程连接。

写入结果：

```text
成功写入 reactions：49 条
```

说明：

- 视觉精修稿 v1 的主要页面、弹窗演示和状态页已具备基本点击评审能力。
- Figma MCP 对部分“跳转到当前页自身”的底部 Tab 连接会判定为无效，例如首页 Tab 点击首页、我的页 Tab 点击我的。这类自跳转不是必要交互，因此不作为问题处理。
- 弹窗仍采用顶层演示 Frame 表达，不使用 Figma 原生 Overlay。

## 当前定位

视觉精修稿 v1 是“美工前置整理稿”，不是最终美工稿。

它完成了：

- 页面从中保真 v2 复制成独立版本。
- 图标风格开始统一。
- 图片区从纯占位改为可识别示意图。
- 导出资源图层开始按 `EXPORT/` 标记。
- 组件样式开始按 `COMP/` 标记。
- Prototype 主流程重新写入到 v1 内部。

它还没有完成：

- 正式 AI 图片生成与替换。
- 空态插画正式生成。
- 所有页面的图标逐一精修。
- 组件真正抽象为 Figma Component/Variants。
- 前端实际资源文件导出到 `assets/` 目录。

## 下一步建议

1. 产品侧先快速浏览 `视觉精修稿v1`，确认没有页面、按钮、导航、流程信息丢失。
2. 继续对 `02-01 预约`、`03-01 课程`、`05-02 注册`、`04-01 我的` 做页面级视觉细节修正。
3. 生成或替换第一批 AI 图片，并同步填写 `15-AI生成图片记录.md`。
4. 将图标板中的 SVG 图标导出到小程序 `assets/icons/`。
5. 按 `14-视觉精修验收清单.md` 做第一轮验收。
