# 04-Figma与前端交付规范

更新时间：2026-05-15

## 基本关系

| 交付物 | 定位 | 当前基线 |
| --- | --- | --- |
| HTML 低保真原型 | 页面逻辑基线 | `index-260515-v4.html` |
| Figma 设计稿 | 视觉与组件基线 | `silver-v1.1-260507` 中新增小程序设计页 |
| Markdown 协作文档 | 编号、状态、规则基线 | 本目录 |
| 微信小程序前端 | 开发实现基线 | `miniapp-auth-test/pages` |
| 后端接口 | 数据与状态基线 | `backend` 相关接口文档 |

## Figma 文件使用方式

建议继续使用已有项目：

```text
silver-v1.1-260507
```

原因：

- 可沿用前期积累的素材、配色、组件和设计上下文。
- 可保留项目历史，方便对比旧方案和新方案。
- 可降低重新建文件后资产散落的风险。

但必须在该文件中新增独立页面，避免污染旧原型：

```text
微信小程序端-UEUI-260515-v4
```

建议 Figma 页面结构：

```text
silver-v1.1-260507
  旧设计页面
  组件与素材
  微信小程序端-UEUI-260515-v4
    00 入口
    01 首页
    02 单次预约
    03 课程
    04 我的
    05 注册认证
    06 扫码
    弹窗与状态
```

## Figma Frame 命名

页面 Frame：

```text
02-01 预约-场地设施活动
```

状态 Frame：

```text
02-01 预约-场地设施活动 / 已满态
02-01 预约-场地设施活动 / 提交失败
```

弹窗 Frame：

```text
D-02-01-02 预约提交确认
```

组件：

```text
ResourceHeroCard / 可预约
ResourceHeroCard / 已满
TimeSlotButton / 已选
TimeSlotButton / 不可选
```

## 前端交付方式

前端开发不应直接照搬 Figma 生成的代码，而应按小程序工程结构实现：

```text
miniapp-auth-test/
  pages/
    entry/
    home/
    visitor/
    reserve/
    course/
    profile/
    register/
    scan/
```

可复用组件建议：

```text
miniapp-auth-test/
  components/
    app-header/
    resource-card/
    date-selector/
    time-slot-grid/
    quota-badge/
    status-tag/
    confirm-dialog/
    empty-state/
```

样式令牌建议：

```text
miniapp-auth-test/
  styles/
    tokens.wxss
    components.wxss
```

## 同步规则

| 变更类型 | 先改哪里 | 再同步哪里 |
| --- | --- | --- |
| 页面新增、删除、跳转变化 | HTML 低保真原型 | 页面编号文档、Figma、前端路由 |
| 页面布局变化 | HTML 或 Figma，视变更阶段而定 | 另一方和前端实现 |
| 配色、字体、圆角变化 | Figma 令牌 | `tokens.wxss` 和资源规范 |
| 图标、图片变化 | Figma 资源 | `assets` 目录和导出清单 |
| 业务状态变化 | 状态清单 | Figma 状态、前端接口、后端接口 |
| 接口字段变化 | 接口文档 | 页面状态和前端实现 |

## 交付检查

每个页面进入前端实现前，至少需要具备：

- 页面编号。
- Figma Frame 链接。
- 正常态设计。
- 关键异常态或空态设计。
- 涉及弹窗的弹窗 Frame。
- 需要导出的 SVG/PNG 清单。
- 前端页面路径建议。
- 后端接口或数据字段说明。
