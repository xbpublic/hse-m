# 17-Figma旧版图片素材复用预盘点与计划

更新时间：2026-05-18

## 文档状态

本文是“只读盘点 + 复用计划”的预盘点版本。

历史限制：

```text
本轮 Figma MCP 读取/写入工具入口曾不可用，无法直接读取 Page 1 中图片图层的真实 node id、image hash、导出设置和图层结构。
```

2026-05-18 重启 Codex 后 Figma MCP 已恢复可读写，已完成第一批节点核验和应用：

```text
1:640  舞蹈室图片，已应用到视觉精修稿 v2 的 03-01
1:1125 乒乓球室图片，已应用到视觉精修稿 v2 的 02-01、02-05
1:128  棋牌室图片，已应用到视觉精修稿 v2 的 02-04
```

仍需后续补齐：

```text
来源图层名称
导出文件路径
是否已导出到本地 assets/images/
是否需要同步到前端资源映射
```

## 目标

优先复用原 Figma `Page 1` 中已经较满意的场景图片，减少重新 AI 生成图片的工作量，并提高视觉精修稿的可信度和连续性。

适用 Figma 文件：

```text
silver-v1.1-260507
https://www.figma.com/design/3VOynOPgJr0dmShfPXex16/silver-v1.1-260507
```

目标 Figma 页面：

```text
微信小程序端-UEUI-260515-v4-视觉精修稿v1
```

## 重要原则

1. Page 1 中的舞蹈教室、保健室、科技体验室、乒乓球室、棋牌室画面原则上属于位图图片资源，不应放入矢量图标目录。
2. 位图图片资源应放入：

```text
D:/CODING/hse-m/miniapp-auth-test/assets/images/
```

3. 只有图标、线性符号、可缩放矢量形状才放入：

```text
D:/CODING/hse-m/miniapp-auth-test/assets/icons/
```

4. 不建议将照片或复杂插画强制转换为 SVG。这样会导致文件过大、性能较差、前端维护困难。
5. 图片进入前端后，页面核心信息不能依赖图片里的文字表达。
6. 这些图片在产品表达上应称为“示意图”或“场景图”，不能直接声明为真实场馆照片，除非确认来源就是实际场馆照片。

## 初步复用映射

| 编号 | Page 1 来源页面 | 已知图片内容 | 来源 node-id | 目标页面 | 目标用途 | 建议本地资源名 | 优先级 | 当前状态 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| IMG-OLD-001 | `课程预约-优化版` | 舞蹈教室图片 | `1:640` | `03-01 预约：课程类资源` | 课程封面图 | `img-03-01-dance-course.webp` | P0 | 已核验并应用到 Figma v2，待导出 |
| IMG-OLD-002 | `服务预约-保健理疗优化版` | 保健室图片 | `1:770` | `02-01 预约：场地/设施/活动` 或服务资源卡 | 服务/设施类封面图 | `img-02-01-health-service.webp` | P1 | 链接格式已确认，待节点内容核验 |
| IMG-OLD-003 | `活动预约-视觉与信息优化版` | 科技体验室图片 | `1:1003` | `02-01 预约：场地/设施/活动` 或活动资源卡 | 活动类封面图 | `img-02-01-tech-experience.webp` | P1 | 链接格式已确认，待节点内容核验 |
| IMG-OLD-004 | `场地预约-乒乓球版` | 乒乓球室图片 | `1:1125` | `02-01 预约：场地/设施/活动`、`02-05 访客预约：当天资源` | 场地类封面图 | `img-02-01-pingpong.webp` | P0 | 已核验并应用到 Figma v2，待导出 |
| IMG-OLD-005 | `预约详情-布局优化版` | 棋牌室画面 | `1:128` | `02-04 预约：棋牌室滑动结果`、`02-03 预约详情` | 棋牌室封面或详情图 | `img-02-04-chess.webp` | P0 | 已核验并应用到 Figma v2，待导出 |

## 已收到的 Figma selection link

以下链接由产品经理在 Figma 中右键图片并选择 `Copy link to selection / 复制所选内容链接` 后提供。链接格式可用，均包含 `node-id`。

```text
舞蹈室图片：
https://www.figma.com/design/3VOynOPgJr0dmShfPXex16/silver-v1.1-260507?node-id=1-640&t=mmJBKZIaotjtYYXp-4

保健室图片：
https://www.figma.com/design/3VOynOPgJr0dmShfPXex16/silver-v1.1-260507?node-id=1-770&t=mmJBKZIaotjtYYXp-4

科技体验室图片：
https://www.figma.com/design/3VOynOPgJr0dmShfPXex16/silver-v1.1-260507?node-id=1-1003&t=mmJBKZIaotjtYYXp-4

乒乓球室图片：
https://www.figma.com/design/3VOynOPgJr0dmShfPXex16/silver-v1.1-260507?node-id=1-1125&t=mmJBKZIaotjtYYXp-4

棋牌室图片：
https://www.figma.com/design/3VOynOPgJr0dmShfPXex16/silver-v1.1-260507?node-id=1-128&t=mmJBKZIaotjtYYXp-4
```

node-id 转换说明：

```text
Figma 链接中的 node-id=1-640 对应节点 ID 1:640。
Figma 链接中的 node-id=1-770 对应节点 ID 1:770。
Figma 链接中的 node-id=1-1003 对应节点 ID 1:1003。
Figma 链接中的 node-id=1-1125 对应节点 ID 1:1125。
Figma 链接中的 node-id=1-128 对应节点 ID 1:128。
```

## 待核验清单

Figma 可读取后，需要逐项核验：

| 核验项 | 说明 |
| --- | --- |
| 是否为独立图片图层 | 如果是独立图片图层，优先直接复制到视觉精修稿 v1 |
| 是否为 image fill | 如果是矩形/Frame 的 image fill，可导出为 WebP/PNG |
| 是否嵌在复杂 Frame 中 | 如果不是独立图片，可能需要裁切导出 |
| 分辨率是否足够 | 至少应满足小程序卡片图清晰显示 |
| 是否含文字 | 含有真实文字、假中文、门牌、logo 时需谨慎 |
| 是否有可识别人脸 | 如有可识别人脸，需确认授权或替换 |
| 是否适合老干部活动中心语境 | 不能出现医疗承诺、商业宣传、过度娱乐化表达 |
| 是否能用于前端长期资产 | 如果只是 Figma 临时图，应记录来源和替换计划 |

## 建议导出规格

| 用途 | 建议尺寸 | 格式 | 说明 |
| --- | --- | --- | --- |
| 课程/场地/活动资源封面 | `640×360` | WebP | 用于资源卡和详情页 |
| 首页或中心介绍主图 | `804×360` | WebP | 用于大图区域 |
| 详情页补充图 | `640×360` 或按实际裁切 | WebP | 避免过大 |

导出后建议路径：

```text
D:/CODING/hse-m/miniapp-auth-test/assets/images/img-03-01-dance-course.webp
D:/CODING/hse-m/miniapp-auth-test/assets/images/img-02-01-health-service.webp
D:/CODING/hse-m/miniapp-auth-test/assets/images/img-02-01-tech-experience.webp
D:/CODING/hse-m/miniapp-auth-test/assets/images/img-02-01-pingpong.webp
D:/CODING/hse-m/miniapp-auth-test/assets/images/img-02-04-chess.webp
```

当前项目下尚未发现 `assets/` 目录。真正导出前需要确认是否：

```text
新建 miniapp-auth-test/assets/images/
```

或沿用小程序已有的图片资源目录。

2026-05-18 已新建并确认使用：

```text
D:/CODING/hse-m/miniapp-auth-test/assets/images/
```

## 应用到视觉精修稿 v1 的建议

### 03-01 预约：课程类资源

优先替换：

```text
EXPORT/img-03-01-dance-course
```

来源：

```text
Page 1 / 课程预约-优化版 / 舞蹈教室图片
```

说明：

- 课程页是当前较满意页面之一，替换为旧版舞蹈教室图后更贴近真实课程语境。
- 图片替换不应改变课程页面的信息结构。

### 02-01 预约：场地/设施/活动

优先替换：

```text
EXPORT/img-02-01-pingpong
```

来源：

```text
Page 1 / 场地预约-乒乓球版 / 乒乓球室图片
```

说明：

- `02-01` 是场地/设施/活动综合预约入口，当前如果主资源仍为乒乓球，则优先使用乒乓球室图。
- 服务类、活动类图片可作为后续资源切换状态或资源卡补充图，不一定一次全部放入同一页面。

### 02-04 预约：棋牌室滑动结果

优先替换：

```text
EXPORT/img-02-04-chess
```

来源：

```text
Page 1 / 预约详情-布局优化版 / 棋牌室画面
```

说明：

- 如果 `预约详情-布局优化版` 中的棋牌室画面清晰且无授权风险，可复用到棋牌室预约页。
- 也可同时用于预约详情页中的资源缩略图。

### 服务/设施类资源

候选图片：

```text
img-02-01-health-service.webp
```

来源：

```text
Page 1 / 服务预约-保健理疗优化版 / 保健室图片
```

说明：

- 若图片呈现为医疗诊疗场景，需要谨慎，避免让小程序看起来提供医疗服务承诺。
- 更适合表达为“健康服务设施”“保健理疗室示意”，不宜写成具体医疗诊断。

### 活动类资源

候选图片：

```text
img-02-01-tech-experience.webp
```

来源：

```text
Page 1 / 活动预约-视觉与信息优化版 / 科技体验室图片
```

说明：

- 可用于活动类资源示意。
- 若 `02-01` 后续设计资源切换卡片，需要考虑活动类资源图片是否进入顶部资源卡。

## 与产品逻辑修改的边界

本次复用计划只处理图片素材，不处理以下产品逻辑改动：

```text
02-01 是否保留课程报名直达
02-01/02-04/02-05 课程入口是否一致
02-01 日期选择从 4 天恢复到 7 天
02-01 时段选择样式是否同步回 HTML/线框/中保真
03-01 课程信息补全
03-01 名额文案改为“还可报名 8 人，共招 20 人”
```

这些属于下一阶段产品逻辑和页面布局修改，需在图片复用核验完成并经确认后再做。

## 推荐执行顺序

1. 只读核验 Page 1 中 5 个来源页面的图片图层。
2. 补全本文的来源 node id、图层名称、导出可行性。
3. 产品经理确认复用映射。
4. 复制图片到 `视觉精修稿v1` 对应 `EXPORT/img-*` 图层。
5. 导出图片到本地 `assets/images/` 或既有资源目录。
6. 更新 `13-视觉精修导出资源清单.md`。
7. 更新 `15-AI生成图片记录.md`，将对应 AI 待生成项改为“旧 Figma 图片复用”。
8. 再进入课程信息补全、7 天日期、课程入口一致性等产品逻辑修改。

## 产品经理手工修改 Figma 后的同步机制

为了让我准确、完整地知道你手工修改了什么，建议采用“改动记录 + Figma 链接 + 截图/版本说明”的方式。

### 最推荐方式

每次你手工修改后，提供以下信息：

```text
Figma 页面名称：
修改的 Frame 名称：
修改的图层或区域：
改了什么：
为什么改：
是否希望同步到 HTML/文档/前端：
Figma 复制链接：
```

示例：

```text
Figma 页面名称：微信小程序端-UEUI-260515-v4-视觉精修稿v1
修改的 Frame 名称：03-01 预约：课程类资源
修改区域：课程信息卡片
改了什么：增加老师简介、课时、报名条件、费用说明
为什么改：课程页信息不足，用户无法判断是否报名
是否同步到 HTML/文档/前端：是
Figma 复制链接：https://www.figma.com/design/...
```

### 辅助方式

如果你不熟悉复制图层链接，可以使用以下方式之一：

1. 修改后告诉我 Figma 页面名和 Frame 名，我在 Figma 可读时读取该 Frame。
2. 修改前后各截一张图发给我，我对比差异。
3. 在 Figma 中把手工修改的图层命名加上前缀：

```text
PM-CHANGE/
```

例如：

```text
PM-CHANGE/课程信息卡片-260517
PM-CHANGE/日期选择7天-260517
PM-CHANGE/课程入口待确认-260517
```

4. 在 Figma 旁边放一个小文字说明块，标题为：

```text
PM修改说明-260517
```

里面用短句写清楚改动。

### 我后续如何识别

当 Figma 可读取时，我可以按以下线索检查：

```text
页面名称
Frame 名称
PM-CHANGE/ 图层前缀
PM修改说明 文本块
你提供的 Figma 链接
你提供的截图
```

然后我可以把你的手工修改同步到：

```text
低保真 HTML 后续版本
UE/UI 协作文档
导出资源清单
前端组件映射
后端接口字段说明
```

## 待确认问题

1. 是否允许后续新建：

```text
D:/CODING/hse-m/miniapp-auth-test/assets/images/
```

2. Page 1 中这些图片是否都可以作为项目素材继续使用。
3. 服务预约中的“保健理疗”图片是否需要弱化医疗感。
4. 科技体验室图片是否作为活动类资源封面，还是作为中心介绍/特色活动图片。
5. 棋牌室画面是只用于 `02-04`，还是也用于 `02-03` 预约详情。
