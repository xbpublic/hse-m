# 面向“可上线软件”的 GitHub 高星 Skills 推荐与标准工作链路

> 文档目标：为“从 0 到 1 做一个可上线的软件”整理一套可执行的 Skills 组合方案，而不是单纯罗列仓库。
>
> 统计时间：2026-04-09
>
> 适用对象：个人开发者、2-10 人小团队、使用 Codex / Claude Code / Copilot / Cursor 等 AI 编码代理协作开发的项目。

## 1. 结论先行

如果你现在就要搭一条能支撑上线交付的软件开发工作流，我建议把下面这 5 类能力作为主骨架：

1. `github/spec-kit`
   作为“需求、规格、计划、任务拆解、实施”的主流程骨架。
2. `anthropics/skills`
   作为高质量通用技能库，优先拿它的 `frontend-design`、`webapp-testing`、`skill-creator`。
3. `openai/skills`
   作为 Codex 侧的执行技能库，优先拿它的 `frontend-skill`、`playwright`、`security-threat-model`、`security-best-practices`、`gh-fix-ci`、`gh-address-comments`、`vercel-deploy`。
4. `OthmanAdi/planning-with-files`
   作为长周期项目的“持久化计划与上下文恢复层”。
5. `vercel-labs/skills` + `VoltAgent/awesome-agent-skills`
   前者负责跨代理安装与分发，后者负责后续扩展选型。

这套组合的核心思路不是“哪个 skill 最强”，而是：

- `spec-kit` 负责把项目推进顺序标准化。
- `planning-with-files` 负责把长周期上下文沉淀下来，避免代理在几轮后失忆。
- `anthropics/skills` 和 `openai/skills` 负责把每个阶段的具体动作做深做细。
- `vercel-labs/skills` 负责把这些技能真正装进不同代理与项目里。
- `awesome-agent-skills` 负责在你要扩展支付、Supabase、Sentry、Cloudflare、Netlify、Stripe 等能力时继续选型。

---

## 2. 推荐仓库总览

### 2.1 核心推荐

| 仓库 | Stars | 角色定位 | 为什么推荐 |
| --- | ---: | --- | --- |
| `github/spec-kit` | 约 86.2k | 规格驱动开发主流程 | 目前最适合作为完整软件开发骨架的项目，覆盖 constitution/specify/plan/tasks/implement 全链路 |
| `anthropics/skills` | 约 113k | 官方高质量 skill 库 | 单个 skill 质量高，尤其适合 UI 设计、Web 测试、定制 skill 生产 |
| `openai/skills` | 约 16.4k | Codex 官方技能目录 | 适合 Codex 场景，包含浏览器自动化、安全、PR 评论处理、CI 修复、部署等实战能力 |
| `OthmanAdi/planning-with-files` | 约 18.3k | 持久化计划与上下文工程 | 非常适合长周期项目，能把计划、进度、恢复做成文件化流程 |
| `vercel-labs/skills` | 约 13.3k | 通用安装器/分发层 | 让 skill 不绑定单一代理，支持 Codex、Claude Code、Cursor 等多种代理 |
| `VoltAgent/awesome-agent-skills` | 约 14.7k | 扩展目录/市场索引 | 用来继续找行业 skill、平台 skill、团队经验 skill，而不是自己从零搜仓库 |

### 2.2 它们各自的最佳位置

- `spec-kit` 不是单个 skill，而是你的“开发流程操作系统”。
- `anthropics/skills` 更像高质量的任务技能库，适合做产出质量要求高的工作。
- `openai/skills` 更像 Codex 场景下的执行工具箱，尤其适合安全、自动化、CI、发布。
- `planning-with-files` 是上下文治理层，适合任何复杂项目。
- `vercel-labs/skills` 是分发层，解决“怎么装、怎么共享、怎么跨代理复用”。
- `awesome-agent-skills` 是发现层，不直接负责交付，但负责后续扩容。

---

## 3. 标准软件开发链路

下面是一条更贴近真实交付的软件开发工作链路。重点是“哪个阶段用哪个 skill，为什么要在这个阶段用，而不是更早或更晚”。

### 阶段 0：建立项目治理基线

**目标**

- 明确代码质量标准
- 明确测试策略
- 明确安全底线
- 明确性能和发布标准

**推荐 skill / 工具**

- `github/spec-kit` 的 `constitution`
- `openai/skills` 的 `security-best-practices`
- `OthmanAdi/planning-with-files`

**为什么先做这个阶段**

因为一旦开始写代码，再回头补规则，代价会很高。上线软件最怕的是：

- 没有统一的技术决策标准
- 功能做出来了，但安全和测试标准补不上
- 每一轮需求变更都导致返工

**这一步的产物**

- 项目原则文档
- 安全默认约束
- 计划文件与进度文件

### 阶段 1：需求澄清与规格定义

**目标**

- 把“我要做一个软件”变成可以实施的功能规格
- 明确用户故事、边界条件、验收标准

**推荐 skill / 工具**

- `github/spec-kit` 的 `specify`
- `OthmanAdi/planning-with-files`

**什么时候使用**

- 用户需求仍然是模糊描述时
- 你还不能准确说出 API、数据模型、页面清单、角色权限边界时
- 项目涉及多人协作，需要形成可回溯规格时

**不要跳过的原因**

很多项目不是死在编码，而是死在规格不稳定。`spec-kit` 的价值在于把需求变成后续计划、任务拆解和实现可以直接消费的规格。

### 阶段 2：技术方案与任务拆解

**目标**

- 明确架构
- 形成数据模型、接口合同、研究结论
- 拆出可执行任务

**推荐 skill / 工具**

- `github/spec-kit` 的 `plan`
- `github/spec-kit` 的 `tasks`
- `openai/skills` 的 `security-threat-model`
- `OthmanAdi/planning-with-files`

**什么时候使用**

- 已经知道要做什么，但还不知道先做数据库还是先做 API
- 不确定哪些任务可以并行
- 需要识别认证、权限、租户隔离、上传、第三方回调等高风险点

**这一步应该形成的产物**

- `research.md`
- `data-model.md`
- `plan.md`
- `tasks.md`
- 威胁建模文档

### 阶段 3：原型与前端体验设计

**目标**

- 在真正大量编码前，把用户界面和交互风格打磨出来
- 明确视觉方向、信息层级、关键页面结构

**推荐 skill / 工具**

- `anthropics/skills` 的 `frontend-design`
- `openai/skills` 的 `frontend-skill`

**什么时候使用**

- 要做登录页、官网、控制台、后台、表单流、营销页、仪表盘
- 项目需要“可上线”，不仅要能用，还要看起来专业

**两者的分工**

- `frontend-design` 更适合在“创意方向、风格定调、页面体验质量”上拉高上限。
- `frontend-skill` 更适合在 Codex 环境里做“结构克制、视觉统一、动效有节制、避免 AI 感”的页面实现。

### 阶段 4：实现与代码落地

**目标**

- 按规格和任务表逐项落地
- 在实现阶段尽量保持安全默认、可测试、可发布

**推荐 skill / 工具**

- `github/spec-kit` 的 `implement`
- `openai/skills` 的 `security-best-practices`
- `anthropics/skills` 或 `openai/skills` 的 `skill-creator`

**什么时候使用 `skill-creator`**

- 当你发现团队里反复做同一类事情时
- 当你已经有自己的工程规范、目录约定、接口风格、日志策略、测试模板时
- 当你想把“团队隐性经验”沉淀成可复用 skill 时

**典型例子**

如果你做的是 SaaS 后台，可以在项目早期就把这些沉淀成自定义 skill：

- `saas-api-conventions`
- `tenant-aware-data-access`
- `admin-dashboard-patterns`
- `release-checklist`

这样后续每次新增模块，不再从零描述规范。

### 阶段 5：联调、验收与浏览器级测试

**目标**

- 验证真实交互流程
- 检查前端行为、表单、跳转、登录、异常提示
- 在“用户真的会怎么点”这个层面发现问题

**推荐 skill / 工具**

- `anthropics/skills` 的 `webapp-testing`
- `openai/skills` 的 `playwright`

**两者的分工**

- `webapp-testing` 更适合“本地 Web 应用测试”场景，它强调用原生 Python Playwright 脚本，并带服务器生命周期管理思路。
- `playwright` 更适合“从终端直接驱动真实浏览器”，快速做导航、填表、截图、抽取信息、调试 UI 流程，而不是先写一套正式测试文件。

**最佳实践**

- 开发中：先用 `playwright` 做快速回归和 UI 调试。
- 提测前：用 `webapp-testing` 把关键业务流固化成更稳定的脚本。

### 阶段 6：代码评审、PR 收口与 CI 修复

**目标**

- 吃掉审查意见
- 修复 GitHub Actions 失败
- 确保合并前状态可接受

**推荐 skill / 工具**

- `openai/skills` 的 `gh-address-comments`
- `openai/skills` 的 `gh-fix-ci`

**什么时候使用**

- PR 上已经有人 review
- GitHub Actions 失败了
- 需要系统处理评论，而不是手工翻一个个线程

**它们怎么配合**

1. 用 `gh-address-comments` 抓出当前分支 PR 上待处理评论。
2. 先挑出必须改的线程，逐个修复。
3. 如果修复后 CI 爆了，再切到 `gh-fix-ci` 抓 Actions 日志。
4. 根据失败原因补修代码、配置或测试。
5. 再次回到 PR 评论流，确认评论是否都已闭合。

### 阶段 7：预发布与上线

**目标**

- 得到真实可访问的预览地址
- 做发布前检查
- 确认不是“本地能跑”而是“线上能用”

**推荐 skill / 工具**

- `openai/skills` 的 `vercel-deploy`
- 其他平台可在 `awesome-agent-skills` 中查找对应 skill

**什么时候使用**

- 做前端站点、Next.js、SSR、小型全栈应用时
- 需要快速拿到预览地址给测试、产品、设计、客户看时

**注意**

`vercel-deploy` 非常适合“预览部署优先”的工作方式。对上线软件而言，预览环境先跑通，比直接推生产更稳。

### 阶段 8：持续迭代与技能固化

**目标**

- 把项目中反复出现的流程抽象成团队 skill
- 降低后续功能开发成本

**推荐 skill / 工具**

- `anthropics/skills` 的 `skill-creator`
- `openai/skills` 的 `skill-creator`
- `vercel-labs/skills`

**什么时候使用**

- 第 2 个模块开始开发时，而不是第 20 个
- 团队已经识别出重复流程时
- 你希望项目形成“组织记忆”时

**你真正应该固化的不是“知识”，而是“动作顺序”**

例如：

- 新接口开发时，必须先写 schema，再写 handler，再写权限校验，再写审计日志，再写测试
- 新页面开发时，必须先确定 loading/empty/error 三态，再写主流程
- 发布时，必须做 migration 检查、回滚方案检查、监控点检查

---

## 4. 每个核心 Skill 的详细说明

下面这部分按“作用、何时用、输入、输出、与其他 skill 的关系”来写。

### 4.1 `spec-kit` 主流程组

#### 4.1.1 `speckit-constitution`

**作用**

- 定义项目原则和治理规则。

**适用时机**

- 项目启动第一天
- 技术栈已定但工程规范未定
- 多人协作即将开始

**典型输入**

- 项目类型
- 性能目标
- 安全要求
- 测试要求
- 代码质量要求

**典型输出**

- `constitution.md`

**和其他 skill 的配合**

- 为 `specify`、`plan`、`tasks`、`implement` 提供统一约束。
- 可以把 `security-best-practices` 的输出沉淀到 constitution 里，形成默认安全规则。

#### 4.1.2 `speckit-specify`

**作用**

- 把模糊需求变成规范化功能规格。

**适用时机**

- 产品需求刚明确
- 功能大改版
- 新模块立项

**典型输出**

- `spec.md`

**和其他 skill 的配合**

- `planning-with-files` 负责记录规格讨论过程和决策变更。
- `security-threat-model` 可在规格稳定后进入风险分析。

#### 4.1.3 `speckit-plan`

**作用**

- 产出技术方案、数据模型、合同、研究文档。

**适用时机**

- 规格已定，但尚未开始大规模编码

**典型输出**

- `plan.md`
- `research.md`
- `data-model.md`
- `contracts/*`

**和其他 skill 的配合**

- `security-threat-model` 在此阶段最有价值，因为架构边界刚好清晰。
- `frontend-design` 可以基于 plan 中的页面清单和业务流生成高质量 UI 方向。

#### 4.1.4 `speckit-tasks`

**作用**

- 从计划自动拆出有依赖顺序的任务列表。

**适用时机**

- 准备进入开发排期
- 准备多人并行开发

**典型输出**

- `tasks.md`

**和其他 skill 的配合**

- 它是 `implement` 的直接输入。
- 也适合和 `planning-with-files` 配合做每日进度推进。

#### 4.1.5 `speckit-implement`

**作用**

- 按任务顺序推进实际编码。

**适用时机**

- 规格、计划、任务已经足够稳定

**和其他 skill 的配合**

- 对前端任务，配合 `frontend-design` / `frontend-skill`
- 对安全敏感模块，配合 `security-best-practices`
- 对联调验收，配合 `playwright` / `webapp-testing`

---

### 4.2 `planning-with-files`

**作用**

- 用持久化 Markdown 文件管理计划、进度和上下文恢复。

**适用时机**

- 项目会持续多天到多周
- 需要跨多轮会话持续推进
- 需要防止代理上下文遗失

**什么时候特别该用**

- 功能点很多
- 任务链路长
- 你需要把“做到哪了、下一步做什么、哪些决策已经定了”持续写进文件

**典型输出**

- 计划文件
- 状态文件
- 会话恢复信息

**与其他 skill 的关系**

- 它不替代 `spec-kit`，而是给 `spec-kit` 提供长期记忆层。
- 它不替代测试或部署 skill，而是记录“测试结论”和“发布状态”。

**一句话判断**

如果你的项目不是一次性脚本，而是可上线软件，就应该尽早把它接进来。

---

### 4.3 前端与体验类

#### 4.3.1 `frontend-design`

**来源**

- `anthropics/skills`

**作用**

- 生成有明确视觉方向、质量较高、可直接交付的前端界面。

**适用时机**

- 做首页、产品官网、后台控制台、营销页、可视化页面、组件库页面

**优点**

- 适合拉高设计上限
- 对“不要泛 AI 味 UI”有明确约束

**适合接在哪一步**

- 规格已初步确定，但正式大量编码前
- 或在核心业务流已经确定后，做 UI 提质

#### 4.3.2 `frontend-skill`

**来源**

- `openai/skills`

**作用**

- 在 Codex 环境中产出视觉上更强、层级更稳、动效更克制的前端实现。

**适用时机**

- 你使用 Codex 为主
- 要快速做可展示、可预览、可上线的界面

**和 `frontend-design` 的关系**

- 如果你先要“定风格”，优先 `frontend-design`
- 如果你已经在 Codex 内部实现页面，优先 `frontend-skill`
- 两者可以串联：
  `frontend-design` 负责方向，`frontend-skill` 负责在 Codex 中稳定复现

---

### 4.4 安全类

#### 4.4.1 `security-threat-model`

**来源**

- `openai/skills`

**作用**

- 做基于仓库和代码路径的威胁建模，分析信任边界、资产、攻击路径和缓解措施。

**适用时机**

- 登录、支付、文件上传、第三方回调、后台管理、多租户、管理员权限、敏感数据处理

**什么时候一定要用**

- 软件要上线到公网
- 涉及账号体系
- 涉及权限分层
- 涉及用户数据

**最佳接入点**

- `speckit-plan` 之后、正式编码之前

**原因**

这时系统边界已经足够清晰，最适合识别风险；如果等代码全写完再做，成本就高了。

#### 4.4.2 `security-best-practices`

**来源**

- `openai/skills`

**作用**

- 按语言和框架做安全最佳实践检查，并指导你按 secure-by-default 的方式写代码。

**适用时机**

- 写后端接口时
- 做鉴权中间件时
- 做前后端联调时
- 做发布前安全复查时

**和 `security-threat-model` 的关系**

- `security-threat-model` 偏“系统级风险识别”
- `security-best-practices` 偏“编码级安全落实”

二者组合起来，才像真正可上线的软件安全流程。

---

### 4.5 测试与验收类

#### 4.5.1 `webapp-testing`

**来源**

- `anthropics/skills`

**作用**

- 使用 Playwright 测试本地 Web 应用，适合验证功能、调试 UI、截图和查看浏览器日志。

**适用时机**

- 本地开发环境已经能跑起来
- 你要验证真实页面流程
- 你想把关键业务流逐步固化为稳定脚本

**最适合验证的内容**

- 注册/登录
- 下单/提交流程
- 表单校验
- 异常提示
- 权限跳转

#### 4.5.2 `playwright`

**来源**

- `openai/skills`

**作用**

- 从终端直接驱动真实浏览器，适合快速做页面导航、截图、填表、抽取信息、排查 UI 流程问题。

**适用时机**

- 你需要快
- 你暂时不想先写正式测试文件
- 你要做冒烟测试或快速回归

**与 `webapp-testing` 的关系**

- `playwright` 是快刀
- `webapp-testing` 是稳定化

推荐顺序：

1. 开发中用 `playwright` 快速验证
2. 提测前用 `webapp-testing` 固化关键流程

---

### 4.6 PR、CI 与上线类

#### 4.6.1 `gh-address-comments`

**来源**

- `openai/skills`

**作用**

- 抓取当前分支 PR 的 review 评论，帮助你系统处理反馈。

**适用时机**

- 团队 code review 开始以后
- 你需要逐条吃掉评论

**为什么有价值**

因为真实项目里，PR 收口往往比“写功能”更耗时。这个 skill 能把评论处理流程组织起来。

#### 4.6.2 `gh-fix-ci`

**来源**

- `openai/skills`

**作用**

- 定位 GitHub Actions 失败检查，抓日志，整理失败上下文，并形成修复方案。

**适用时机**

- PR checks 失败
- workflow 红了
- 你需要从海量日志里快速定位问题

**推荐使用顺序**

- 先处理 review 评论
- 再修 CI
- 然后重新看 PR 状态

#### 4.6.3 `vercel-deploy`

**来源**

- `openai/skills`

**作用**

- 将项目快速部署到 Vercel，默认优先预览部署。

**适用时机**

- 前端项目
- Next.js 项目
- 需要快速拿预览链接

**上线建议**

- 先用预览部署做验收
- 再做生产发布
- 不要一上来直推 production

---

### 4.7 技能沉淀类

#### 4.7.1 `skill-creator`

**来源**

- `anthropics/skills` / `openai/skills`

**作用**

- 创建新 skill、改进现有 skill、做测试和性能评估。

**适用时机**

- 团队流程开始重复
- 需要定制行业流程
- 需要把工程规范产品化

**最值得做成自定义 skill 的内容**

- 行业规范
- 项目模板
- 安全检查清单
- 发布清单
- 测试套路
- 接口设计约定
- 日志与监控约定

**与其他 skill 的关系**

- 它是把项目经验反哺回流程的“闭环工具”
- 没有它，你永远在复用公共 skill
- 有了它，你才开始形成自己的研发体系

---

## 5. 推荐的实际协作方式

这一部分最重要。因为 skill 之间不是平铺使用，而是前后咬合。

### 5.1 一条可执行的主链路

#### 第 1 步：初始化项目

- 用 `spec-kit` 建立 `constitution/specify/plan/tasks/implement` 主骨架
- 用 `planning-with-files` 建立持久化计划与会话恢复

#### 第 2 步：写项目原则

- 用 `speckit-constitution` 明确：
  - 代码规范
  - 测试标准
  - 安全标准
  - 性能要求
  - 发布要求

#### 第 3 步：把需求写成规格

- 用 `speckit-specify` 形成功能规格
- 用 `planning-with-files` 记录未决问题、假设、后续补充点

#### 第 4 步：做技术方案和威胁建模

- 用 `speckit-plan` 形成实现计划
- 紧接着用 `security-threat-model` 分析系统边界和攻击路径
- 把关键安全结论回写到计划和 constitution 中

#### 第 5 步：做 UI 原型和页面风格

- 先用 `frontend-design` 定风格和页面结构
- 在 Codex 中用 `frontend-skill` 把页面做成更稳定的工程实现

#### 第 6 步：开始实现

- 用 `speckit-tasks` 拆任务
- 用 `speckit-implement` 推进编码
- 对后端和关键模块持续引入 `security-best-practices`

#### 第 7 步：联调与验收

- 先用 `playwright` 做快速冒烟
- 再用 `webapp-testing` 固化关键流程测试

#### 第 8 步：处理 PR 与 CI

- 用 `gh-address-comments` 处理 review 反馈
- 用 `gh-fix-ci` 修 GitHub Actions

#### 第 9 步：部署预览与上线

- 用 `vercel-deploy` 做预览部署
- 验收通过后再发布生产

#### 第 10 步：沉淀团队经验

- 用 `skill-creator` 把这次项目中的高频动作封装成自定义 skill
- 用 `vercel-labs/skills` 分发到团队使用的代理环境

### 5.2 这条链路为什么有效

因为它解决了 AI 开发最常见的 4 个问题：

1. **没有流程骨架**
   只会“让代理写代码”，不会“让代理按阶段推进项目”。
2. **上下文会丢**
   长周期项目一旦跨会话，代理很容易忘记前面的关键决策。
3. **技能孤岛**
   前端 skill、测试 skill、安全 skill、部署 skill 各做各的，互相不衔接。
4. **经验无法复用**
   每个新模块都像新项目，团队知识不能沉淀。

---

## 6. 不同团队成熟度下的最小配置

### 6.1 个人开发者最小集

- `github/spec-kit`
- `openai/skills`
  - `frontend-skill`
  - `playwright`
  - `security-best-practices`
  - `vercel-deploy`
- `planning-with-files`

**适合**

- 单人做 MVP
- 要求速度快，同时保留上线基本质量

### 6.2 小团队标准集

- `github/spec-kit`
- `planning-with-files`
- `anthropics/skills`
  - `frontend-design`
  - `webapp-testing`
  - `skill-creator`
- `openai/skills`
  - `security-threat-model`
  - `security-best-practices`
  - `gh-address-comments`
  - `gh-fix-ci`
  - `playwright`
  - `vercel-deploy`

**适合**

- 2-10 人团队
- 有 code review
- 有 CI
- 有正式上线动作

### 6.3 正式上线项目增强集

在“小团队标准集”基础上，再加：

- `vercel-labs/skills`
- `VoltAgent/awesome-agent-skills`
- 团队自定义 `skill-creator` 产物

**适合**

- 准备长期迭代
- 准备标准化团队研发流程
- 需要跨多个代理工具协同

---

## 7. 安装与接入建议

### 7.1 如果你主要用 Codex

**建议顺序**

1. 先接 `spec-kit`
2. 再安装 `openai/skills` 中需要的 curated skills
3. 再引入 `planning-with-files`
4. 后续按项目需要补 `anthropics/skills` 中的高质量 skill

**接入方式**

- `spec-kit`：
  使用 `specify init --ai codex --ai-skills`
- `openai/skills`：
  用 Codex 内置的 `$skill-installer` 安装 curated 或 experimental skill
- 通用 GitHub skill 仓库：
  可用 `vercel-labs/skills` 的 `npx skills add ...`

### 7.2 如果你团队是多代理混用

比如同时用：

- Codex
- Claude Code
- Cursor
- Copilot

那就应该尽早引入：

- `vercel-labs/skills`

**原因**

它更像通用 skill 安装层，能让你把 skill 作为团队资产分发，而不是绑定在单一代理里。

### 7.3 如果你准备长期做产品

不要只装公共 skill。应该在第一个版本上线后就开始做两类自定义 skill：

1. **项目级 skill**
   只服务当前产品，例如后台模块模板、权限模型模板、发布清单
2. **团队级 skill**
   服务多个项目，例如 PR 规范、数据库变更规范、日志与告警规范

---

## 8. 我的最终推荐组合

如果你让我现在为“一个要上线的软件”给出一套最实用、不过度复杂的组合，我会推荐：

### 主骨架

- `github/spec-kit`
- `OthmanAdi/planning-with-files`

### 设计与实现

- `anthropics/skills/frontend-design`
- `openai/skills/frontend-skill`

### 安全

- `openai/skills/security-threat-model`
- `openai/skills/security-best-practices`

### 测试

- `openai/skills/playwright`
- `anthropics/skills/webapp-testing`

### 收口与发布

- `openai/skills/gh-address-comments`
- `openai/skills/gh-fix-ci`
- `openai/skills/vercel-deploy`

### 团队沉淀

- `anthropics/skills/skill-creator`
- `vercel-labs/skills`
- `VoltAgent/awesome-agent-skills`

---

## 9. 一个最实战的落地原则

不要把 skill 当成“提示词包”，而要把它们当成“阶段化作业单元”。

真正可上线的软件开发，最需要的是：

- 有统一流程
- 有阶段产物
- 有测试和安全门槛
- 有 PR/CI/部署收口能力
- 有团队经验复用机制

从这个标准看：

- `spec-kit` 解决流程问题
- `planning-with-files` 解决上下文问题
- `frontend-design` / `frontend-skill` 解决质量问题
- `security-*` 解决上线风险问题
- `playwright` / `webapp-testing` 解决验收问题
- `gh-*` 与 `vercel-deploy` 解决交付问题
- `skill-creator` 解决组织能力沉淀问题

这才是一条真正能支撑“完整软件上线”的 skill 工作链路。

---

## 10. 参考链接

- `github/spec-kit`
  https://github.com/github/spec-kit
- `anthropics/skills`
  https://github.com/anthropics/skills
- `openai/skills`
  https://github.com/openai/skills
- `OthmanAdi/planning-with-files`
  https://github.com/OthmanAdi/planning-with-files
- `vercel-labs/skills`
  https://github.com/vercel-labs/skills
- `VoltAgent/awesome-agent-skills`
  https://github.com/VoltAgent/awesome-agent-skills

## 11. 关键事实依据

- `github/spec-kit` 提供 `constitution -> specify -> plan -> tasks -> implement` 的完整规格驱动开发流程，并支持以 agent skills 方式接入 Codex。
- `anthropics/skills` 中的 `frontend-design` 明确面向高质量、可上线的前端界面产出；`webapp-testing` 明确面向基于 Playwright 的本地 Web 应用测试；`skill-creator` 明确面向 skill 的创建、评估和迭代。
- `openai/skills` 中的 `frontend-skill`、`playwright`、`security-threat-model`、`security-best-practices`、`gh-address-comments`、`gh-fix-ci`、`vercel-deploy` 分别覆盖前端实现、浏览器自动化、安全建模、安全编码、PR 评论处理、CI 修复和部署。
- `planning-with-files` 明确提供基于持久化 Markdown 文件的计划管理和会话恢复机制，适合长周期项目。
- `vercel-labs/skills` 支持通过 `npx skills add` 在多个代理环境中统一安装和分发 skills。
- `VoltAgent/awesome-agent-skills` 是一个持续维护的 Agent Skills 索引，适合作为后续扩展目录。

