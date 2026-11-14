# 第五阶段本机浏览器验收启动指南（Windows PowerShell）

本指南使用项目当前的开发配置，在本机回环地址运行服务，不将端口暴露到公网。验收代码尚未在浏览器中通过，本指南只用于准备可访问的本机环境。

## 1. 启动前环境检查

在普通 PowerShell（不需要管理员权限）执行：

```powershell
Set-Location 'D:\Study\JAVA\medica-project\hospital'
java -version
mvn -version
node --version
npm.cmd --version
```

项目 pom 声明 Spring Boot 2.7.18、Java 8；当前机器记录中的 `JAVA_HOME` 是 JDK 17。如果 `mvn -version` 显示 Java 17，项目通常可编译运行，但若遇到兼容问题，按项目既有说明使用 JDK 8 后重试。前端依赖为 React 18、Vite 5，脚本名 `dev/build/typecheck`。

检查端口占用：

```powershell
Get-NetTCPConnection -State Listen -LocalPort 8080,5173 -ErrorAction SilentlyContinue |
  Select-Object LocalAddress,LocalPort,OwningProcess
```

默认启动 Vite 配置 `host: true` 会绑定可用网卡。验收时使用仅本机回环的启动参数 `--host 127.0.0.1`，避免对局域网/公网开放。

## 2. 数据库和 Redis

默认 Spring profile（不设置 `SPRING_PROFILES_ACTIVE`）使用内嵌 H2：

- JDBC：`jdbc:h2:mem:hospital;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE`
- 用户：`sa`，密码为空
- H2 Console：`http://127.0.0.1:8080/h2-console`
- 数据只在该后端进程生命周期内；重启后重建演示数据。

默认配置还声明 Redis `localhost:6379`，但是否为启动硬依赖取决于实际使用路径。先检查服务，不要因此改动或清空数据：

```powershell
Get-Service | Where-Object { $_.Name -match 'redis' -or $_.DisplayName -match 'redis' }
Test-NetConnection 127.0.0.1 -Port 6379
```

若采用 PostgreSQL/Redis 的 `dev` profile，则项目 `application-dev.yml` 默认连接 `localhost:5432/hospital`（用户名 `hospital`，密码 `hospital123`）及 Redis `localhost:6379`。也可由 `SPRING_DATASOURCE_URL`、`SPRING_DATASOURCE_USERNAME`、`SPRING_DATASOURCE_PASSWORD`、`SPRING_REDIS_HOST`、`SPRING_REDIS_PORT` 覆盖。仅在确认本机服务和数据卷后使用已有 Docker Compose：

```powershell
docker compose up -d postgres redis
docker compose ps
Test-NetConnection 127.0.0.1 -Port 5432
Test-NetConnection 127.0.0.1 -Port 6379
```

不要为验收执行 `docker compose down -v` 或其他删除卷/数据的命令。默认推荐 H2 profile，不需要先启动数据库或 Redis。

## 3. 启动后端

打开第一个普通 PowerShell：

```powershell
Set-Location 'D:\Study\JAVA\medica-project\hospital'
$env:TEMP = (Get-Location).Path
$env:TMP = (Get-Location).Path
mvn -f .\backend\pom.xml spring-boot:run
```

该命令不设置 `dev` profile，因此使用 `application.yml` 的 H2 默认配置。实际主类为 `com.hospital.HospitalApplication`，HTTP 端口由 `server.port: 8080` 配置。

后端启动后另开 PowerShell 检查：

```powershell
Invoke-WebRequest 'http://127.0.0.1:8080/actuator/health' -UseBasicParsing
```

预期 HTTP 200，响应状态为 `UP`。API 文档地址：`http://127.0.0.1:8080/swagger-ui.html`。若日志报端口占用，先用 `Get-NetTCPConnection` 查明占用进程；不要直接结束未知进程。

## 4. 启动前端

打开第二个普通 PowerShell：

```powershell
Set-Location 'D:\Study\JAVA\medica-project\hospital\frontend'
npm.cmd run dev -- --host 127.0.0.1
```

Vite 配置端口为 5173；本次绑定回环地址，浏览器访问：

`http://127.0.0.1:5173/login`

Vite 将 `/api` 代理到 `http://localhost:8080`，将 `/ai` 代理到 `http://localhost:8000`。数字孪生 API 走 `/api`。AI 服务不是浏览数字孪生场景的必要条件。

## 5. 登录方式

登录页有“演示账号”页签。点击页面提供的账号按钮会调用登录 API；前端源码说明这些账号由 `DataSeeder` 初始化，开发演示密码为 `123456`。账号可从登录页读取，也可核对 `backend/src/main/java/com/hospital/init/DataSeeder.java` 的 `seedUsers`：`admin`、`doctor1`、`doctor2`、`nurse1`、`reg1`、`pharm1`、`tech1`。患者账号按实际初始化患者数据生成（`patient1` 起）。若本机数据库已有自定义用户，使用本机已有凭证；不要尝试猜测或重置密码。

## 6. GLB 静态资源检查

登录后打开数字孪生页面，在 Chrome 开发者工具 Network 中过滤 `glb`；也可直接检查静态资源响应：

```powershell
Invoke-WebRequest 'http://127.0.0.1:5173/models/campus/hospital-campus.glb' -Method Head -UseBasicParsing
Invoke-WebRequest 'http://127.0.0.1:5173/models/clinical-floor-1f/clinical-floor-1f.glb' -Method Head -UseBasicParsing
```

两项均应返回 HTTP 200，内容类型为二进制资源。Vite 静态资源来自 `frontend/public/models/`。

## 7. Chrome Console / Network 检查

1. 在 Chrome 打开 `http://127.0.0.1:5173/login`，用演示账号页签登录。
2. 按 `F12` 打开开发者工具，选择 **Console**，清空旧消息后刷新；记录红色错误及 WebGL/context 报错。
3. 选择 **Network**，勾选 **Preserve log** 后刷新；检查 `/api/auth/login`、`/api/twin/*` 是否成功，筛选 `glb` 检查两个 GLB 请求状态为 200。
4. 点击园区建筑、进入楼层并实际拾取对象；观察请求失败、CORS、WebGL 和运行时错误。
5. 截图用 Chrome 截屏或开发者工具截图功能保存到 `spatial/phase5/screenshots/`；必须是正在运行的 React 页面，不能用 Blender 预览图代替。

## 8. 连接失败排查

- 前后端 API 失败：确认后端窗口出现 Spring Boot started 日志；`Test-NetConnection 127.0.0.1 -Port 8080`；直接请求 actuator；检查 Vite `/api` proxy 仍指向 localhost:8080。
- `ERR_CONNECTION_REFUSED/TIMED_OUT`：确认 Vite 使用 `--host 127.0.0.1` 且终端仍运行；再查 `Get-NetTCPConnection -State Listen -LocalPort 5173`。本指南针对同一台 Windows 主机上的 Chrome；远程/容器浏览器的 localhost 不等同于宿主机回环地址。
- 登录失败：确认后端启动时 DataSeeder 正常结束、使用正确 profile 和本机账号；不要切换数据库 profile，除非 PostgreSQL/Redis 确已配置运行。
- 后端 `Permission denied` 监听错误：不要关闭防火墙或安全软件。确认使用普通本机 PowerShell、地址为回环且端口空闲；若仍失败，停止测试并由管理员检查系统策略/安全软件日志。
- H2 profile 下 Redis 日志：核对异常是否影响 Spring Boot 启动及 actuator；不要误切 dev profile 来绕过问题。

## 9. 配置缺失时需要补充

若使用默认 H2，不需要额外数据库凭据。若必须连接 `dev` profile 的真实 PostgreSQL/Redis，需由项目维护者提供或确认对应服务地址、数据库名称、用户名、密码及 Redis 地址/端口；当前仓库有开发默认值，但不能据此认定用户本机服务存在或凭据有效。
