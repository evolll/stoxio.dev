# Agent 部署流程

本文件面向维护这台服务器的 Agent。先遵循根目录 `AGENTS.md`，读取 `.agents/memory/MEMORY.md` 以及与任务相关的记忆。修改生产代码前必须读取代码规范。面向用户用中文回复。

以下命令均从项目根目录执行。部署操作使用 `deploy/compose.yaml`，不要与根目录 `Containerfile` 或 README 中的开发环境示例混用。

## 当前部署信息

以下是部署时记录的状态，操作前需检查实际状态。

| 项目 | 配置 |
| --- | --- |
| 项目目录 | `/home/Zhouruixiang/stoxio.dev` |
| 访问地址 | `http://10.10.19.14:6900` |
| Compose 项目名 | `stoxio` |
| 服务 | `app`、`database` |
| 应用镜像 | `stoxio:local` |
| 端口 | 服务器 `6900` 映射容器 `8080` |
| 数据库 | PostgreSQL 16，仅 Compose 网络内可访问 |
| 数据库卷 | `stoxio_postgres-data` |
| 应用数据卷 | `stoxio_app-data` |
| 日志卷 | `stoxio_app-logs` |
| 重启策略 | 两个服务均为 `unless-stopped` |

服务器有其他业务容器，已有服务占用了 `8080`。只操作本项目服务，不停止其他容器，不执行全局清理。

## 操作前检查

```sh
pwd
git status --short
docker compose version
docker compose -f deploy/compose.yaml config --quiet
docker compose -f deploy/compose.yaml ps
docker ps --format 'table {{.Names}}\t{{.Image}}\t{{.Ports}}'
df -h .
```

保留已有未提交修改。检查当前代码、部署配置和用户授权范围后继续。构建失败时先保留正在运行的服务，修复构建后再替换应用。

`config --quiet` 仅验证配置。不要直接输出解析后的完整 Compose 配置、容器环境变量、`deploy/.env` 或模型连接 JSON，这些内容可能包含密钥。读取业务日志时也要避免将敏感内容复制到回复中。

## 首次部署

仅在 `deploy/.env` 不存在时创建，已有部署不得覆盖或重新生成数据库密码：

```sh
python3 - <<'PY'
from pathlib import Path
import os
import secrets

path = Path('deploy/.env')
with open(path, 'x', opener=lambda name, flags: os.open(name, flags, 0o600)) as stream:
    stream.write('DATABASE_PASSWORD=' + secrets.token_hex(32) + '\n')
    stream.write('STOXIO_PORT=6900\nSTOXIO_BIND_ADDRESS=0.0.0.0\n')
PY
docker compose -f deploy/compose.yaml config --quiet
docker compose --progress plain -f deploy/compose.yaml build
docker compose -f deploy/compose.yaml up -d --no-build --wait --wait-timeout 180
```

确认 `6900` 未被其他服务占用。如需改端口，修改 `deploy/.env` 中的 `STOXIO_PORT`。运行配置来自 `deploy/stoxio.toml`，数据库密码经环境变量传入。宿主机无需安装 Java 25、Node 或 pnpm。

## 更新现有部署

1. 查看工作区差异，确认本次要部署的变更。即使只修改前端，也必须重新构建镜像；前端资源内嵌于后端 JAR。
2. 记录当前运行镜像并保留回退标签：

   ```sh
   stoxio_current_container=$(docker compose -f deploy/compose.yaml ps -q app)
   stoxio_current_image=$(docker inspect --format '{{.Image}}' "$stoxio_current_container")
   stoxio_rollback_tag="stoxio:rollback-$(date -u +%Y%m%dT%H%M%SZ)"
   docker image tag "$stoxio_current_image" "$stoxio_rollback_tag"
   printf 'Rollback image: %s\n' "$stoxio_rollback_tag"
   ```

3. 涉及数据库迁移时，先按下方说明备份数据库和应用数据。检查迁移对旧镜像的兼容性。
4. 先构建，再替换应用。用日志文件保留构建结果，不因等待构建而长时间停止服务：

   ```sh
   docker compose --progress plain -f deploy/compose.yaml build > /tmp/stoxio-build.log 2>&1
   ```

   确认退出码为零；失败时读取 `/tmp/stoxio-build.log` 定位错误。不要在失败后继续部署。

   ```sh
   docker compose -f deploy/compose.yaml up -d --no-build --wait --wait-timeout 180
   ```

5. 执行下方验收。向用户说明变更、验证结果、访问地址及仍存在的问题。前端更新后可提示用户刷新页面。

## 部署验收

```sh
docker compose -f deploy/compose.yaml ps
docker compose -f deploy/compose.yaml logs --no-color --tail 100 app
curl --fail --silent --show-error -o /dev/null -w 'Homepage HTTP %{http_code}\n' http://127.0.0.1:6900/
curl --fail --silent --show-error http://127.0.0.1:6900/config.js
curl --fail --silent --show-error http://127.0.0.1:6900/api/v1/auth/register/policy
```

使用自定义端口时同步调整验收命令。两个服务均应为 `healthy`。启动日志应确认数据库迁移和 Tomcat 启动成功。仅看到容器 `Up` 不能认定部署完成。

还需通过服务器地址验证页面和 `/config.js`，确认生成的 API 地址使用访问者实际访问的地址，而不是容器地址或固定的 `localhost`。从首页提取当前 JS/CSS 地址再检查 HTTP 200，不要复制旧版本资源文件名。

对功能修复执行对应验证。顾问是否能回答，需要另外验证模型认证和流式输出，首页健康检查不覆盖模型服务。不要为验证而重置用户密码或创建管理员账号。

## 构建与运行注意事项

- `deploy/Dockerfile` 使用 Node 24、pnpm 11.8.0 构建前端及邮件模板，使用 Maven/Java 25 构建后端，最后运行 Java 25 JRE 镜像。
- 外部依赖 `web-common-starter` 使用 `v0.2.1`，在构建容器中安装到 Maven 本地缓存。不要依赖宿主机恰好已有的依赖。
- 保留前端安装前复制 `frontend/pnpm-workspace.yaml` 的步骤，其中声明了允许执行的依赖构建脚本。
- 邮件模板是生成资源，源码目录中可能不存在；不要添加要求该目录预先存在的 `COPY`。若再次遇到 `ViteNodeServer ... node_modules/.vite/deps/vue.js not found`，可先重试一次构建；重复失败应定位工具问题，不应跳过模板生成或忽略构建错误。
- 后端构建保留 `--no-configuration-cache`。缺少 pnpm 时，项目的 pnpm 可用性探测曾导致 Gradle 配置缓存写入失败，尽管源码已编译通过。
- 应用以非 root 用户运行。保留 `conf/filtertable -> ../data/filtertable` 链接；防火墙会写入该固定路径，缺少链接曾导致所有 HTTP 请求返回 500 / `Permission denied`。
- `deploy/stoxio.toml` 只读挂载；运行状态、法律文档和防火墙规则写入应用数据卷。
- `.dockerignore` 排除了 `deploy`、本地配置及依赖目录，避免将密码和备份打入镜像。Docker 仍会读取指定的 `deploy/Dockerfile`。

## 模型配置排错

模型在 `/admin/models` 中配置，保存在数据库中，不在 `deploy/.env` 中。API Key 在编辑页不回显；留空保存保留旧值，不能据此判断没有保存。

顾问无输出时，先检查最新请求日志。区分认证失败、余额不足、模型名称错误、网络超时以及流式事件处理问题。验证密钥是否保存时只查询是否为空；比对密钥时在进程内完成，只输出是否一致，不输出完整连接配置。若用户提供新密钥，按授权范围更新对应模型并验证，优先通过管理页面或管理 API 完成。

DeepSeek 官方接口使用 `https://api.deepseek.com`，当前已验证的模型 ID 为 `deepseek-flash`。第三方平台密钥必须配合第三方地址和对应模型名称。模型列表认证检查不产生聊天输出，不能替代流式聊天验证。

## 备份和回退

数据库备份使用独立文件名，避免覆盖历史备份：

```sh
mkdir -p deploy/backups
chmod 700 deploy/backups
umask 077
stoxio_backup_file="deploy/backups/stoxio-$(date -u +%Y%m%dT%H%M%SZ).dump"
docker compose -f deploy/compose.yaml exec -T database pg_dump -U stoxio -d stoxio -Fc > "$stoxio_backup_file"
test -s "$stoxio_backup_file"
```

同时备份 `stoxio_app-data` 卷、`deploy/stoxio.toml` 和 `deploy/.env`。需要一致的应用文件备份时，安排维护窗口停止 `app` 后归档数据卷，备份结束后恢复服务。密钥文件及备份应限制访问，禁止提交 Git。

镜像回退前先检查数据库是否仍兼容旧版本。选择前面记录的真实回退标签，将它重新标为 `stoxio:local`，再执行 `up -d --no-build --wait` 并重新验收。镜像回退不会自动回滚 Liquibase 迁移；需要恢复数据库或覆盖当前数据时，先说明影响并取得相应授权。

禁止为普通更新执行 `docker compose down -v`、删除数据卷、清空数据库或 `docker system prune`。不要为消除认证错误而覆盖数据库密码；已有 PostgreSQL 数据卷的密码不会随 `.env` 修改自动轮换。
