# 参考图资产与小程序本地化落地规范

更新时间：2026-05-14

本文档按 `关于资源、预约等定义的说明--260514.md` 修订。本轮不连接 Figma，参考图只作为视觉模板，最终落地以小程序本地资源、WXML、WXSS 和 JS 数据为准。

## 1. 核心原则

- 参考图不能作为整页图片上线。
- 页面结构必须代码化。
- 资源、预约、日期、时段、可预约状态必须由真实数据驱动。
- 预约页是一个统一页面，不按场地、设施、课程、活动拆成四套独立页面资产。
- 图标、头像、资源封面、二维码占位图可以进入 assets。
- 按钮、卡片、输入框、底部导航、时间段卡片、状态标签、图表必须用代码实现。

## 2. 概念对资产的影响

资源包括：

- 场地
- 设施
- 课程
- 活动

服务类资源归入活动，因此不单独建立复杂的服务页面资产体系，可以准备服务类图标，但在资源类型和预约页中按活动或服务标签展示。

设施依附场地，因此设施类资源资产要能表达“设施 + 所在场地”，例如乒乓球案在多功能活动室，按摩椅在保健室。

## 3. 推荐目录结构

```text
miniapp-auth-test/
  assets/
    icons/
      nav/
        scan.svg
        reservation.svg
        me.svg
      common/
        back.svg
        more.svg
        home.svg
        support.svg
        arrow-right.svg
        check.svg
        close.svg
        bell.svg
        calendar.svg
        clock.svg
        location.svg
        edit.svg
        cancel.svg
      resource-type/
        venue.svg
        facility.svg
        course.svg
        activity.svg
      resource/
        dance-room.svg
        chess-room.svg
        chorus-room.svg
        multifunction-room.svg
        health-room.svg
        art-room.svg
        calligraphy-room.svg
        technology-room.svg
        lecture-hall.svg
        table-tennis.svg
        billiards.svg
        massage-chair.svg
        cognitive-test.svg
      my/
        activity.svg
        archive.svg
        team.svg
        settings.svg
    images/
      avatar/
      empty/
      banner/
    covers/
      resources/
    qr/
      placeholder.png
  components/
    identity-card/
    notice-ticker/
    booking-card/
    resource-carousel/
    reservation-panel/
    reservation-slot-card/
    function-row/
    status-tag/
    qr-card/
    empty-state/
```

## 4. 参考图用途

| 参考图 | 用途 |
| --- | --- |
| `011-注册入口模板.png` | 注册入口、中心介绍、资源浏览 |
| `010-注册信息填写模板图.png` | 正式会员注册表单 |
| `001-首页模板.png` | 首页身份卡、通知区、已预约卡、底部三入口 |
| `002-已经预约活动模板图.png` | 预约详情与修改/取消/返回 |
| `003-场地预约模板图.png` | 统一预约页中的场地资源视觉参考 |
| `004-服务或设施预约模板图.png` | 统一预约页中的设施或服务资源视觉参考 |
| `005-课程预约模板图.png` | 统一预约页中的课程资源视觉参考 |
| `006-活动预约模板图.png` | 统一预约页中的活动资源视觉参考 |
| `007-我的--总体模板.png` | 我的总览 |
| `008-我的活动模板.png` | 我的活动图表与历史记录 |
| `009-我的档案模板.png` | 我的档案、健康与生活记录 |

## 5. 应进入 assets 的内容

### 5.1 SVG 图标

适合 SVG：

- 底部导航：扫一扫、预约、我的
- 通用操作：返回、更多、首页、客服、箭头、确认、关闭、编辑、取消
- 信息图标：位置、日期、时间、预约单号、通知
- 资源类型：场地、设施、课程、活动
- 具体资源：舞蹈室、棋牌室、合唱室、多功能活动室、保健室、美术创作室、书画创作室、科技文化体验室、乒乓球、台球、按摩椅、认知测训等
- 我的模块：我的活动、我的档案、我的团队、我的设置

### 5.2 图片

适合 PNG/JPG/WebP：

- 用户头像默认图
- 资源封面图
- 活动或课程封面图
- 空状态插图
- 二维码占位图

图片注意：

- 普通图片导出 2x
- 高清封面导出 3x
- 大量资源封面后续应考虑 CDN
- 小程序主包不要塞入过多大图

## 6. 必须代码化的内容

以下内容不能作为图片直接导入：

- 注册入口页面
- 注册表单
- 首页身份卡背景
- 首页通知条
- 已预约资源卡
- 底部 `扫一扫 / 预约 / 我的` 导航
- 统一预约页资源卡横向滑动
- 日期选择条
- 时段卡片
- 可预约、已满、已选、不可开放状态
- 预约详情信息卡
- 修改、取消、返回按钮
- 我的页面功能行
- 我的活动图表
- 我的档案图表

## 7. 统一预约页组件化建议

统一预约页建议拆成：

```text
resource-carousel      顶部资源横向滑动
resource-card          单个资源卡
reservation-panel      中部预约信息区
date-strip             日期选择条
slot-card              时段卡片
reservation-actions    底部确认/返回
```

`slot-card` 必须支持状态：

- `AVAILABLE`
- `SELECTED`
- `FULL`
- `CLOSED`
- `BOOKED`

状态样式应由 class 控制，不要用状态图片。

## 8. 资源封面与图标命名

命名使用小写英文和短横线。

示例：

```text
icons/resource-type/venue.svg
icons/resource-type/facility.svg
icons/resource-type/course.svg
icons/resource-type/activity.svg
icons/resource/chess-room.svg
icons/resource/table-tennis.svg
icons/resource/massage-chair.svg
covers/resources/chess-room.png
covers/resources/dance-course.png
covers/resources/technology-event.png
```

不要使用：

```text
图标1.svg
未命名.png
Vector 12.svg
Frame Copy.png
```

## 9. 页面落地规则

### 9.1 注册入口

代码实现：

- 会员入口卡片
- 中心介绍横向资源图标
- 正式会员注册弹窗或跳转

资产使用：

- 会员类型图标
- 资源类型图标

### 9.2 首页

代码实现：

- 深蓝身份卡
- 通知滚动文字
- 已预约资源卡
- 底部三入口

资产使用：

- 头像
- 二维码或二维码占位
- 资源图标
- 底部导航图标

### 9.3 统一预约页

代码实现：

- 资源卡滑动
- 当前资源信息
- 日期选择
- 时段选择
- 提交按钮状态

资产使用：

- 资源类型图标
- 资源封面图
- 位置、时间、日期图标

### 9.4 预约详情

代码实现：

- 信息卡
- 三个操作按钮
- 取消确认弹窗

资产使用：

- 位置、日期、时间、预约单号图标
- 修改、取消、首页图标

### 9.5 我的与子页

代码实现：

- 身份卡
- 四个功能行
- 活动图表
- 档案图表

资产使用：

- 头像
- 功能图标
- 活动封面图

## 10. 验收红线

以下情况不能通过：

- 统一预约页又被拆回多个预约入口页面
- 预约页只用静态参考图，没有真实可选状态
- 资源卡、日期、时段无法由数据驱动
- 访客可以直接提交预约
- 设施类资源没有显示所属场地
- 服务类资源被设计成复杂独立体系
- 用户扫码与办事员扫码混淆
- 图表使用截图代替真实数据组件
- 页面继续引用临时在线设计资源 URL
