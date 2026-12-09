# 已知接受项（Known Issues）

本文件登记**已确认且不在本版本修复**的问题与取舍，避免每轮测试 / 审查重复提出。
安全审查原文归档在 `docs/archive/`（不入库）。

## 安全相关

| 编号 | 状态 | 说明与不修理由 |
|---|---|---|
| C-1b（真实 Key 外带） | **已按裁定实现** | 保留 `/api/settings/test-connection` 临时 Key 传参的便利性；但**用服务端真实 Key 时 baseUrl 锁定为已保存地址**（忽略尾斜杠），只有临时 Key 才允许临时地址。前提：仅监听回环 + M-1 Host/Origin 生效 + 本机单人使用。若将来放宽监听地址、加反向代理或多用户化，必须重新封堵。 |
| m-1（CSP 过宽） | 部分整改 | P3-3 已去掉 `unsafe-eval`；仍保留 `unsafe-inline`（HTML 内联脚本 / onclick 大量存在，一次去掉会破坏页面）。彻底去 inline 单列为 **P3.4** 独立子阶段，本轮不做。 |
| m-2（备份接口无鉴权） | 接受 | `GET /api/backup` 无独立鉴权；M-1 已间接保护，响应带 `Cache-Control: no-store`，Key 为密文。备份文件须私密保存。 |
| m-3（`SecretCipher` 弱密钥静默回退） | **已解决**（v0.14.4 U-03） | 密钥文件不可读 / 为空 / 无法生成时直接启动失败并给出配置指引，不再静默回退到机器特征弱密钥；首次启动自动生成密钥文件的行为保留。 |
| m-4（批量接口回显 `e.getMessage()`） | 接受 | `batch/greeting`、`batch/status`、`batch/delete`、`batch/contacted` 的逐条错误含原始异常文案；仅本机可见，且便于定位单条失败。全局异常处理器已对 500 脱敏。 |
| m-5（MySQL SSL / 默认口令） | 接受 | 本机开发环境，`MYSQL_PASSWORD` 走环境变量，仓库无真实口令；生产部署需自行启用 TLS 与强口令。 |
| m-6（`ddl-auto: update`） | **已解决** | P1 起由 Flyway 管理 schema，`ddl-auto=validate`，实体与表结构不一致会启动失败。 |

## 功能与工程

- **外部脚本依赖**：按网址取数 / 会话阶段识别依赖交付包外的 `.mjs`（默认 `../打招呼脚本`）与本机已登录 Edge。
  缺依赖默认只告警，`SCRIPT_STRICT=true` 时可改为启动失败；相关接口会给出明确修复提示。
- **MySQL 5.7 方言**：备份恢复使用 `ON DUPLICATE KEY UPDATE ... VALUES(col)`；多 base 地点筛选改用 `EXISTS (select ...)`，
  避免 `select 1` 在旧版 JPQL 的兼容风险。升级数据库版本时需回归这两处。
- **CSP 内联脚本**：6 个页面仍有内联 `script` 与 `onclick`， CSP 保留 `unsafe-inline`；公共 `api()` 已抽到 `/app.js`，
  页面特有逻辑仍内联。去 inline 属于 P3.4，需逐页冒烟后再做。
- **QA 驳回项**：F-07（安全响应头）、F-05、F-03 经供应商确认不修改，作为已确认的已知项保留，不再作为缺陷复测。
- **测试证据滞后**：历史基线报告在 `ci-reports/`（不入库）；本地一份命令可重建全部报告与校验和，见 `scripts/ci-local.sh`。
