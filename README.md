# 自然音乐歌单（music-web）

Java EE 及高级开发课程设计项目。学号 24110741094，姓名拼音 ZhangLiang。需求文档见 [docs/需求规格说明书.md](docs/需求规格说明书.md)，架构与数据库设计见 [docs/架构与数据库设计说明书.md](docs/架构与数据库设计说明书.md)，AI 协作记录见 [AI_LOG.md](AI_LOG.md)。

Java EE 课程实践项目：一个以雨声、溪流、鸟鸣、篝火等自然声音为主题的歌单网站，包含前台浏览/收藏与运营后台。

## 功能特性

### 前台
- 首页：运营推荐位 coverflow、标签筛选、歌单分页、3D 翻转卡片、骨架屏与 toast
- 歌单详情：服务端渲染（利于 SEO），展示标签、描述与曲目单
- 用户注册 / 登录 / 退出，密码使用 BCrypt 存储，登录态存容器会话
- 收藏 / 取消收藏、我的收藏（下架歌单保留记录并标记不可用）
- SEO：`/sitemap.xml`、`/robots.txt`、详情页 JSON-LD 结构化数据

### 后台（仅 ADMIN）
- 歌单管理：新增、编辑、上下架、曲目整体替换、封面上传
- 标签管理：新增、编辑、删除（有关联时需二次确认强制解除）
- 推荐位管理：排序、启用/停用、关联跳转歌单
- `AdminAuthFilter` 统一拦截 `/api/admin/**`

## 技术栈

| 层次 | 技术 |
|---|---|
| Web | Java EE 8 / Servlet 4.0（javax.servlet）、JSP + JSTL 1.2 |
| 持久层 | JDBC（PreparedStatement + 手动事务）、MySQL 8.0 |
| JSON | Jackson（含 JSR-310 时间模块） |
| 安全 | jBCrypt 密码摘要、Session 登录态 |
| 构建 | Maven（WAR 包） |
| 运行 | Tomcat 9、JDK 11 |

## 运行形态一览（端口与 context）

同一个 WAR（`target/music-web.war`）在不同方式下端口和 context 不一样，**context 由 WAR 文件名（IDEA 由工件名）决定**，演示时按下表访问：

| 方式 | 端口 | WAR / 工件名 | context | 访问地址 |
|---|---|---|---|---|
| **本机演示**（本仓库验收环境，Tomcat 9） | **9531** | `javaee-cd.war` | `/javaee-cd` | `http://localhost:9531/javaee-cd/` |
| Docker Compose | 宿主 **9540** → 容器 8080 | `music-web.war` | `/music-web` | `http://localhost:9540/music-web/` |
| 直接拷进 Tomcat（默认端口） | 8080 | `music-web.war` | `/music-web` | `http://localhost:8080/music-web/` |
| IDEA exploded（开发用） | 按 Tomcat 的 Connector 配置 | 工件名决定 | 常见 `/music_web_war_exploded`，也可在 IDEA 里配成 `/javaee-cd` | `http://localhost:<端口>/<context>/` |

- 健康检查跟着地址走：本机演示 `curl http://localhost:9531/javaee-cd/health`，Docker `curl http://localhost:9540/music-web/health`，都应返回 `OK db=up`。
- 数据库与上传目录两套方式共用同一份 `db.properties`（Docker 用环境变量 `DB_URL`/`DB_USERNAME`/`DB_PASSWORD` 覆盖，不改文件）。

### Docker Compose（9540 / music-web）

```bash
docker compose up -d --build
```

- 应用：`http://localhost:9540/music-web/`；同一局域网另一台设备用 `http://<宿主机IP>:9540/music-web/`。
- `docker-compose.yml` 同时启动 Tomcat 9 与 MySQL 8，MySQL 首次启动时按文件名顺序执行 `db/init.sql`（结构+索引）和 `db/seed.sql`（种子数据）。
- 容器状态：`docker compose ps`；健康检查：`curl http://localhost:9540/music-web/health`。

## 快速开始

### 1. 环境要求

- JDK 11 或更高版本
- MySQL 8.0
- Tomcat 9（Servlet 4.0 容器；Tomcat 10+ 使用 jakarta 命名空间，不能部署本 war）

### 2. 初始化数据库

```bash
mysql -u<数据库用户名> -p < db/init.sql   # 建库、7 张表与索引
mysql -u<数据库用户名> -p < db/seed.sql   # 种子数据（歌单、曲目、标签、推荐位、种子账号）
```

`db/init.sql` 只建结构：创建 `music_web` 库、7 张表与索引（含 `favorites(user_id, created_at)`），**含 `DROP TABLE`，重复执行会清空并重建全部表**。
`db/seed.sql` 只写数据：歌单、曲目、标签、推荐位和两个种子账号，在 `init.sql` 之后执行一次（有唯一约束，重复执行会报重复键）。
已经有数据的老库不要重跑 `init.sql`，按 `db/migrations/` 里的脚本升级（例：`20261228_add_favorites_user_created_index.sql` 给 favorites 补复合索引，只 ALTER 索引、不重建表）。

### 3. 配置数据库连接

编辑 `src/main/resources/db.properties`：

```properties
db.url=jdbc:mysql://localhost:3306/music_web?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8&allowPublicKeyRetrieval=true&useUnicode=true
db.username=<数据库用户名>
db.password=<数据库密码>
# 可选：封面上传目录，默认 <catalina.base>/music-web-uploads/covers
# upload.dir=D:/music-web-uploads
```

### 4. 构建

```bash
# Windows
.\mvnw.cmd package

# macOS / Linux
./mvnw package
```

产物：`target/music-web.war`。

### 5. 部署

把 `target/music-web.war` 复制进 Tomcat 的 `webapps/` 目录，**WAR 文件名就是 context**：

```bash
# 本机演示（验收环境）：命名为 javaee-cd.war -> context /javaee-cd，Tomcat 端口 9531
cp target/music-web.war <CATALINA_BASE>/webapps/javaee-cd.war
# 启动 Tomcat 后访问 http://localhost:9531/javaee-cd/
```

若按原名 `music-web.war` 放进 `webapps/`，context 就是 `/music-web`（Tomcat 默认端口 8080：`http://localhost:8080/music-web/`）；Docker Compose 用的就是这个 context，只是宿主端口映射成 9540（`http://localhost:9540/music-web/`）。端口一律以实际 `conf/server.xml` 的 Connector port 为准，几种方式的对照见上面「运行形态一览」。

> 若使用 IDEA 的 exploded 部署，context 由工件名决定（常见 `/music_web_war_exploded`，也可在 IDEA 里配成 `/javaee-cd`），前端已做 context 路径自适应。

完整部署步骤、配置外置与常见故障排查见根目录 [DEPLOY.md](DEPLOY.md)。

### 管理员账号

种子数据只在 `db/seed.sql` 的 `users` 行里写入管理员账号 `admin` 的 BCrypt 摘要，仓库与页面均不提供明文口令。
首次部署请自行设定管理员口令并生成 BCrypt 摘要替换 `users.password_hash`（`$2a$`/`$2b$` 前缀应用都兼容），再用该口令登录。普通用户可在登录页切换到“注册”自行创建。

## 课程实验附加页（非产品导航）

为完成 JavaEE8 课程实验，项目内附以下非产品入口，不影响前台/后台正常页面与导航：

- `/hello`：Servlet 映射、请求参数、响应编码与生命周期日志演示（实验一）
- `/health`：数据库连通性健康检查，正常返回 `OK db=up`（实验七加固）
- `/lab/playlists`：JSP + JSTL/EL + JDBC 的歌单列表/新增演示页（实验二/三，需登录，视图位于 `WEB-INF/views/lab/`）
- `verify-deploy.sh`：部署后一键验证脚本（实验七加固）

## 文档索引

- 需求与设计：[docs/需求规格说明书.md](docs/需求规格说明书.md)、[docs/架构与数据库设计说明书.md](docs/架构与数据库设计说明书.md)
- 接口与部署：[docs/api.md](docs/api.md)、[docs/deploy.md](docs/deploy.md)、[DEPLOY.md](DEPLOY.md)
- 测试：[docs/test-report.md](docs/test-report.md)、[docs/测试用例集.md](docs/测试用例集.md)
- 协作记录：[AI_LOG.md](AI_LOG.md)

## 目录结构

```
music-web/
├── src/main/java/com/chenlumina/musicweb/
│   ├── dao/          # JDBC 查询与写入（PreparedStatement）
│   ├── dto/          # 请求/响应数据结构
│   ├── entity/       # 领域对象（7 张表）
│   ├── service/      # 业务与事务边界
│   ├── util/         # DbUtil、JSON、上传、异常工具
│   └── web/          # Servlet 与 AdminAuthFilter
├── src/main/resources/
│   └── db.properties # 数据库与上传目录配置
├── src/main/webapp/
│   ├── index.jsp / playlist.jsp / error.jsp
│   ├── login.html / my-favorites.html / admin.html
│   ├── assets/       # 公共 JS、主题 CSS、内置图片
│   ├── WEB-INF/views/lab/  # 实验二/三 JSP 演示页（仅经 Servlet 转发）
│   └── robots.txt
├── db/               # init.sql（结构+索引）、seed.sql（种子数据）、migrations/（老库升级 ALTER）
├── docs/
│   ├── 需求规格说明书.md        # 需求、必备/扩展功能映射、主流程
│   ├── 架构与数据库设计说明书.md # 分层架构、ER 图、选型取舍
│   ├── api.md                  # 接口清单
│   ├── deploy.md               # 部署与上线检查
│   ├── test-report.md          # 迁移回归测试报告
│   └── 测试用例集.md            # 131 条用例（单元/接口/异常/权限/手工GUI/部署）
├── DEPLOY.md         # 从零部署 + 故障排查
├── AI_LOG.md         # AI 协作记录
├── verify-deploy.sh  # 部署后一键验证
└── pom.xml
```

## 接口文档

统一前缀 `/api`，响应结构：

```json
{ "code": 0, "message": "ok", "data": {} }
```

`code=0` 表示成功；错误码：400 参数错误 / 401 未登录 / 403 无权限 / 404 资源不存在 / 409 冲突 / 500 系统错误。

完整接口见 [docs/api.md](docs/api.md)。

## 配置与运维

- 数据库连接、上传目录均在 `src/main/resources/db.properties` 中配置；生产环境应将配置外置，禁止提交真实密钥。
- 封面仅支持 jpg / jpeg / png / webp，单文件不超过 2MB，服务端会校验文件头。
- 上传文件按 UUID 重命名，读取接口使用文件名白名单，避免路径穿越。
- 部署与上线检查清单见 [docs/deploy.md](docs/deploy.md)。
- 联调验收记录见 [docs/test-report.md](docs/test-report.md)。
- 测试用例集（编号 / 模块 / 前置 / 步骤 / 预期 / 实际 / 类型）见 [docs/测试用例集.md](docs/测试用例集.md)。

## 配对部署验证

- 搭档姓名：王逢毅；环境：Windows 11 + JDK 11 + Tomcat 9 + MySQL 8。
- 部署结论：本项目已由王逢毅在其电脑上按 [DEPLOY.md](DEPLOY.md) 独立部署成功，访问 `http://localhost:9531/music_web_war_exploded/`。
- 验证范围：登录、首页、收藏（2 条）均正常；截图由王逢毅提供。
- 说明：`http://localhost:9531/music_web_war_exploded/` 是王逢毅电脑上 IDEA exploded 的地址（端口 9531 与本机演示相同只是巧合，context 不同，不是同一环境）；本机演示地址是 `http://localhost:9531/javaee-cd/`，本机 Docker 复核地址是 `http://localhost:9540/music-web/`。三者分开记录，不混作同一证据。

## 已知限制

- 曲目播放为占位，当前仅展示曲目信息。
- 推荐位为运营人工配置，暂未实现推荐算法。
- 未实现 CSRF Token、推荐位曝光/点击埋点与更细粒度操作日志。
- 后台推荐位关联歌单下拉、首页收藏状态、我的收藏列表均按前 50 条处理，数据量较大时需补充分页。