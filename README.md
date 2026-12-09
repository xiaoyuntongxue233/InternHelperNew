# 实习投递助手（intern-helper）

**该项目由人工智能软件（DeepSeek Harness、WorkBuddy 等）辅助生成。**

一个把找实习流程沉淀成系统的本机工具：**岗位库 + 内置模板与 AI 润色的话术生成 + 投递记录 + 转化统计**。

> 免责声明：仅用于个人求职信息管理与话术草稿生成，不含任何自动发送功能；请勿用于违反目标网站服务条款的行为。
> 当前版本：**v0.14.4**。完整版本流水见 [CHANGELOG.md](CHANGELOG.md)。

## 快速开始

前提：JDK 17、MySQL 5.7+ 已启动，且已建库：

```sql
CREATE DATABASE intern_helper DEFAULT CHARACTER SET utf8mb4;
```

Git Bash：

```bash
cd "/你的实际路径/intern-helper"
export MYSQL_PASSWORD=你的密码
java -jar ./intern-helper-0.14.4.jar
```

Windows PowerShell：

```powershell
cd "你的实际路径"
$env:MYSQL_PASSWORD="你的密码"
java -jar .\intern-helper-0.14.4.jar
```

看到 `Started InternHelperApplication` 后打开 `http://127.0.0.1:12231/`。启动窗口保持打开，按 `Ctrl+C` 停止；不要用 `file://` 直接打开 HTML。
若端口被占用，先 `netstat -ano | findstr :12231` 确认是否已有实例在运行。

**可选环境变量**：`MYSQL_USER`（默认 root）、`CANDIDATE_SCHOOL`、`CANDIDATE_GRADE`、`GREETING_ENGINE`（RULE/AI/HYBRID）、
`DEEPSEEK_BASE_URL`、`DEEPSEEK_MODEL`、`PLATFORM_DEEPSEEK_API_KEY`（平台 Key）、`DEEPSEEK_API_KEY`（自带 Key）、
`DEEPSEEK_PRICE_*_PER_1M`（单价）、`AI_ALLOWED_HOSTS`（内网模型白名单）、`SCRIPT_DIR`（外部脚本目录）、
`NODE_EXE`、`SCRIPT_STRICT=true`（缺脚本即启动失败）、`IMPORT_DIR`、
`GREETING_CACHE_TTL_MINUTES`（AI 话术缓存分钟数，默认 30）、`INTERNHELPER_SECRET_KEY`（加密密钥；不设时用 `~/.internhelper/secret.key`，两者皆不可用时启动失败）。
**不要把真实密码 / Key 写进仓库。**

源码构建：`mvn clean package`（本机代理不通 Maven 时清掉 `HTTP_PROXY`/`HTTPS_PROXY`），或直接用仓库自带的 `./mvnw`；
一条命令跑完编译、测试、检查、打包与报告归档见 `scripts/ci-local.sh`。

## 技术栈

Java 17 · Spring Boot 3.3.5 · Spring Data JPA（Hibernate 6）· MySQL 5.7 · Flyway · 原生 HTML/JS（无构建）· Maven。

## 功能

1. **岗位库**：增删改查、多 base 地点按省 / 市 / 区三级筛选、关键词搜索、游标分页与跳页排序。
2. **结构化字段**：解析实习月数 / 每周出勤；日薪与月薪统一折算为最低 / 最高日薪（不取平均）；自动区分实习 / 社招。
3. **话术生成**：基于个人资料与岗位要求，使用简洁 / 正式内置模板或可选 AI 润色；自定义模板支持白名单占位符与试渲染；失败或额度不足自动回退模板。
4. **投递与看板**：投递记录落痕、四阶段跟进看板（待投递 / 已联系 / 面试中 / 已结束）、下次跟进日期与逾期高亮、会话阶段识别（人工确认后写回）。
5. **统计与收藏**：今日 / 累计投递数、成功率、公司 Top；收藏夹支持搜索、排序、单条 / 批量取消。
6. **数据同步**：JSON 批量导入（公司 + 岗位去重）、导入预览与冲突覆盖、投放目录 5 分钟扫描自动入库、导入批次留痕。
7. **岗位抽取**：新增页粘贴页面正文或直接贴网址（本机脚本取正文），抽取字段草稿；只生成草稿不落库，字段必须有原文依据。
8. **设置与备份**：四套主题 + 系统跟随、BYO 用量展示、模型连接测试、JSON 逻辑备份与恢复、启动自检。

## 页面

| 地址 | 作用 |
|---|---|
| `/` | 岗位列表：筛选、排序、跳页、生成话术、编辑、删除 |
| `/form.html` | 新增岗位（粘贴页面文本或网址抽取草稿） |
| `/form.html?id=123` | 修改岗位 |
| `/profile.html` | 个人资料 |
| `/kanban.html` | 投递跟进看板 |
| `/favorites.html` | 收藏夹 |
| `/settings.html` | 设置、主题、备份恢复、模板、额度、版本 |

## 接口

**完整契约（48 个端点、请求 / 响应结构）见运行后的 `/api-docs`；Swagger UI 在 `/swagger-ui.html`。**
下面按接口组给出入口，全部接口只监听 `127.0.0.1:12231`。

| 组 | 主要路径 |
|---|---|
| 岗位 | `GET/POST /api/jobs`、`GET/PUT/DELETE /api/jobs/{id}`、`/api/jobs/batch/*`（greeting / status / delete / contacted / favorite） |
| 话术 | `GET/PUT /api/jobs/{id}/greeting`（`?force=true` 重新生成、绕过缓存）、`GET /api/jobs/{id}/greetings`、`/api/greeting-templates*` |
| 看板与收藏 | `/api/jobs/kanban`、`/api/jobs/chat-stage/*`、`/api/jobs/{id}/favorite`、`/api/favorites/count` |
| 导入与抽取 | `/api/import/preview`、`/api/import/jobs`、`/api/jobs/extract`、`/api/jobs/extract/url*` |
| 统计与设置 | `/api/stats*`、`/api/settings*`（含 `test-connection`） |
| 备份 | `GET /api/backup`、`POST /api/backup/restore` |

读接口返回裸实体 / 列表；写接口至少返回 `success`。所有错误响应统一为
`{"success": false, "code": 400|404|405|409|500, "message": "..."}`，不透传内部异常细节。

导入示例：

```bash
curl -X POST "http://127.0.0.1:12231/api/import/jobs?source=manual" \
  -H "Content-Type: application/json; charset=utf-8" --data-binary "@sample_jobs.json"
```

也可把 `{"jobs":[...]}` 丢进 `import-drop/`，系统每 5 分钟扫描并移到 `import-drop/imported/`。

## 安全边界

- **仅本机**：服务绑定 `127.0.0.1`、无鉴权；Host 只接受 `localhost` / `127.0.0.1` / `::1`，跨站写请求（Origin）返回 403。若需公网访问，必须加反向代理与认证。
- **SSRF / Key 外带**：`SafeUrlValidator` 对 AI baseUrl 与网址取数做主机白名单 + DNS 解析后复核，按字节精确判定私网（172 仅 16–31，IPv6 ULA 仅含 `:` 时匹配）。内网模型用 `AI_ALLOWED_HOSTS` 显式放行。
- **Key 管理**：AES-GCM 密文入库，接口只回脱敏值，明文不可取回；`apiKey` 留空表示不修改，显式清空传 `clearApiKey:true`（先备份）。测试 Key 只在 `/api/settings/test-connection` 请求体传临时 Key，不写库；用已保存 Key 时 baseUrl 必须等于已保存地址。
- **响应头**：`nosniff` / `DENY` / `no-referrer` / `no-store` 与 CSP（当前保留 `unsafe-inline`，去 `unsafe-eval`；完全去 inline 列为 P3.4 独立子阶段）。
- **备份敏感**：备份文件含凭据密文，务必私密保存。

已知接受项（C-1b 决策、6 项 Minor、外部脚本依赖、MySQL 5.7 方言等）见 [docs/known-issues.md](docs/known-issues.md)。

## 数据与脚本

Flyway 管理 schema（`db/migration/V1__baseline.sql`），Hibernate `ddl-auto=validate`：已有库首次启动自动 baseline 到 V1，空库执行 V1 建表；实体与表结构不一致会启动失败。
按网址取数与会话阶段识别依赖交付包外的 `.mjs` 脚本，目录由 `SCRIPT_DIR` 指定（默认 `../打招呼脚本`），Node 由 `NODE_EXE` 指定。
缺依赖默认只告警，`SCRIPT_STRICT=true` 时启动失败。

## 后续方向

规则匹配可换多模式匹配；投递漏斗补「回复 / 简历 / 面试」字段；区县字典化；加登录做多用户；前端框架化（接口不变）。

详细实现取舍见 [CHANGELOG.md](CHANGELOG.md)；历史方案与审查报告归档在 `docs/archive/`（本地留存，不入库）。
