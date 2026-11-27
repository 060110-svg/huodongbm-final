# 校园活动报名系统 (huodongbm)

![CI](https://github.com/060110-svg/huodongbm/actions/workflows/ci.yml/badge.svg)

一个基于 **Spring Boot 3 + MyBatis-Plus + MySQL** 的校园活动报名管理系统后端，以 REST API（`/api/**`，JWT 认证）形式对外提供服务；前端为独立的 **Vue 3 前后端分离项目**（`huodongbm-web/`）。覆盖活动发布、在线报名、管理员审核、现场签到、站内通知与数据看板的完整业务闭环。

## 功能特性

- **双角色体系**：管理员（admin）与学生（student）差异化权限，JWT 无状态认证 + `@RequireAdmin` 注解鉴权
- **活动管理**：发布、编辑、下线、删除活动，封面图上传（jpg/jpeg/png/gif/webp，≤10MB），标题检索 + **状态分类筛选**
- **在线报名**：自动校验活动状态、报名截止时间、重复报名与名额限制；**行级锁（SELECT ... FOR UPDATE）防并发超卖**
- **报名审核**：通过 / 拒绝（带原因）/ 重新审核，实时重算活动参与人数（自愈防漂移）；**状态分类筛选 + 签到率统计**
- **现场签到**：管理员为活动生成 6 位签到码（学生端接口掩码防代签），学生输码签到，防重复签到
- **通知中心**：审核结果、活动开始、活动下线自动生成站内信，顶栏铃铛红点 + 30s 轮询
- **数据看板**：管理员统计卡 + **近 7 日报名趋势折线图 + 活动状态分布条形图**（ECharts，配色经色盲安全校验）；学生端热门活动与最近报名
- **活动状态自动流转**：定时任务每分钟将活动切换为 进行中(ongoing) / 已结束(ended)，并推送"活动已开始"通知
- **接口文档**：SpringDoc OpenAPI，启动后访问 `/swagger-ui.html`
- **持续集成**：GitHub Actions 自动跑后端集成测试（含 MySQL 服务容器）与前端构建

## 技术栈

| 分类 | 技术 |
| --- | --- |
| 后端框架 | Spring Boot 3.3.6 / JDK 17+ |
| ORM | MyBatis-Plus 3.5.16 |
| 数据库 | MySQL 8.x |
| 认证 | JWT（jjwt 0.12.6）无状态认证 |
| 安全 | BCrypt 惰性哈希、登录暴力破解限速、并发报名行级锁 |
| 接口文档 | SpringDoc OpenAPI 2.6 |
| 前端 | Vue 3.5、Vite 8、Vue Router 4、Pinia、Axios、ECharts |
| 构建/CI | Maven、npm、GitHub Actions |

## 系统架构

```mermaid
flowchart LR
    subgraph 前端 huodongbm-web
        V[Vue 3 SPA<br/>Router + Pinia + Axios]
    end
    subgraph 后端 huodongbm :8080
        JI[JwtInterceptor<br/>认证/鉴权]
        C[REST Controllers<br/>/api/**]
        S[Service 层<br/>业务校验/事务]
        MP[MyBatis-Plus]
        T[定时任务<br/>状态流转+通知]
    end
    DB[(MySQL 8)]
    V -- HTTP /api + Bearer JWT --> JI --> C --> S --> MP --> DB
    T --> S
```

## 数据模型

```mermaid
erDiagram
    user ||--o{ registration : "报名"
    activity ||--o{ registration : "被报名"
    user ||--o{ notification : "接收"
    user {
        int id PK
        string username UK
        string password "BCrypt(惰性升级)"
        string role "admin/student"
    }
    activity {
        int id PK
        string title
        datetime start_time
        datetime end_time
        datetime deadline "报名截止"
        int max_participants "0=不限"
        string status "published/ongoing/ended/offline"
        string checkin_code "6位签到码"
    }
    registration {
        int id PK
        int user_id FK
        int activity_id FK
        string status "registered/approved/rejected/cancelled"
        datetime checkin_time "签到时间"
    }
    notification {
        int id PK
        int user_id FK
        string type "approve/reject/start/offline"
        int read_flag
    }
```

活动状态机：`published`(已发布) → `ongoing`(进行中) → `ended`(已结束)，任意时刻可 `offline`(已下线)。
报名状态机：`registered`(待审核) → `approved`(已通过) / `rejected`(已拒绝)，`approved`/`registered` 可 `cancelled`(已取消)。

## 快速开始

### 环境要求

- JDK 17+、Maven 3.9+、MySQL 8.x、Node.js 18+

### 1. 初始化数据库

```bash
mysql -u root -p --default-character-set=utf8mb4 < huodongbm/xiaoyuanhdbmxt.sql
```

> 种子数据的活动时间**相对初始化当天生成**，任何时候建库都同时存在可报名/进行中/已结束三种状态，便于演示。

### 2. 启动后端

```bash
cd huodongbm
mvn spring-boot:run
```

- API 根路径：<http://localhost:8080/api/activities>
- 接口文档：<http://localhost:8080/swagger-ui.html>（调带鉴权接口前先 `/api/login` 取 token，点 Authorize 填入）

数据库连接与 JWT 密钥支持环境变量覆盖（`DB_HOST/DB_PORT/DB_NAME/DB_USERNAME/DB_PASSWORD/JWT_SECRET`），默认值见 `application.yml`。

### 3. 启动前端

```bash
cd huodongbm-web
npm install
npm run dev
```

访问：<http://localhost:5173>（Vite 已代理 `/api` 与 `/uploads` 到 8080）。登录态为**会话级**：刷新不丢、关闭浏览器即退出。

### 默认账号

| 角色 | 用户名 | 密码 |
| --- | --- | --- |
| 管理员 | `admin` | `123456` |
| 学生 | `student01` ~ `student08` | `123456` |

> 种子密码为明文仅演示用；登录成功后自动惰性升级为 BCrypt 哈希。

## 答辩演示剧本（约 3 分钟）

双窗口同屏：左学生 `student01`、右管理员 `admin`。

1. 右屏管理员**发布活动**（填时间/名额/封面）→ 左屏活动广场立即出现，状态筛选切"可报名"
2. 左屏学生**报名** → 右屏报名管理出现待审核 → **通过** → 左屏铃铛**红点通知**弹出"审核通过"
3. 右屏把活动状态改"进行中"（或等定时任务）→ 左屏收到"活动已开始"
4. 右屏活动详情**生成签到码**（大字出示）→ 左屏学生输码**签到** → 右屏报名名单签到列打勾、签到率 +1
5. 右屏看板展示**报名趋势折线 + 状态分布条形图**收尾

## 技术亮点（答辩提问弹药）

- **并发报名防超卖**：`join` 事务内先 `SELECT ... FOR UPDATE` 锁活动行，查重与名额 COUNT 在锁内原子完成；审核通过时名额二次校验
- **人数自愈**：`current_participants` 不手工 ±1，每次审核/取消后按 `approved` 实时 COUNT 重算，消除并发漂移
- **密码惰性迁移**：存量明文密码在登录成功后就地升级 BCrypt，零停机迁移
- **暴力破解防护**：按 `IP|用户名` 计数，连续 5 次失败锁 10 分钟，内存态惰性清理防膨胀
- **ThreadLocal  hygiene**：JWT 拦截器在 403 拒绝路径显式清理 `UserContext`，防线程池复用串身份
- **签到码掩码**：学生端列表/详情接口统一抹掉 `checkinCode`，防远程代签；签到写入用条件更新兜底并发重复提交
- **测试**：18 个 MockMvc 集成测试覆盖登录/鉴权/名额/审核链/签到/通知/筛选/分页，`@Transactional` 自动回滚不污染开发库；CI 中由 MySQL 服务容器支撑

## 开源许可

本项目采用 [MIT](./LICENSE) 许可证开源。
