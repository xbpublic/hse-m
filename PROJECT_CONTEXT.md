# HSE-M 项目上下文

本仓库用于开发 HSE-M：榆林市老干部活动中心单位管理系统。

## 所属项目群

HSE-M 属于 HSE 项目群，与以下目录协同：

- `D:\CODING\hse-ca`：HSE-CA，老年人认知失能等级评估软件。
- `D:\CODING\hse-t`：HSE-T，老年人认知与情绪训练服务系统。
- `D:\CODING\hse-platform-docs`：统一架构、数据模型、需求拆解和实施计划。
- `D:\CODING\hse-shared-contracts`：跨系统接口契约、枚举、OpenAPI、公共说明。

## 当前系统定位

HSE-M 是活动中心单位管理系统，负责：

- 用户与人员管理。
- 部门、岗位、角色、权限。
- 场地、活动室、设备资源管理。
- 活动计划、预约、审核、签到。
- 证件、通知、消息。
- 活动中心运营报表。

HSE-M 不承载 HSE-CA 的认知失能等级评估规则，也不承载 HSE-T 的训练游戏和生物反馈主流程。HSE-M 后续需要通过统一接口读取评估摘要、训练摘要、风险分布和活动效果统计。

## 当前技术栈

- 后台：Spring Boot 3 + JDK 17 + Spring Security + JPA + Redis + MySQL。
- PC 前端：Vue 3 + Vite + Element Plus + Pinia + Axios + ECharts。
- 微信小程序：用于活动中心用户侧轻量入口。

## 新对话恢复方式

进入本仓库工作前，先读：

1. `D:\CODING\hse-platform-docs\README.md`
2. `D:\CODING\hse-platform-docs\00-项目总览\HSE项目群说明.md`
3. `D:\CODING\hse-platform-docs\00-项目总览\三套系统边界与关系.md`
4. 本文件

