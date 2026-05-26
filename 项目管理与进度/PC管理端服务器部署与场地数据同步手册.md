# PC 管理端服务器部署与场地数据同步手册

更新时间：2026-05-25

## 适用范围

本手册用于把当前项目的 PC 管理端前端、Spring Boot 后端部署到服务器，并将当前规划好的“老干部楼 / 老干部活动中心主楼”及其场地、设备、房间设备绑定数据同步到服务器数据库。

本手册默认沿用此前服务器部署习惯：

- 服务器项目目录：`/www/wwwroot/olderadmin`
- 后端目录：`/www/wwwroot/olderadmin/backend`
- 后端端口：`8080`
- MySQL 数据库：`olderadmin_fresh`
- MySQL 连接端口：优先按宝塔环境常见的 `33060`
- 前端由 Nginx / 宝塔网站托管静态文件
- `/api` 反向代理到 `http://127.0.0.1:8080`

所有服务器命令尽量保持“一行一条”，不要使用反斜杠续行，避免粘贴到宝塔终端后被拆断。

## 一、部署前确认

在服务器上确认基础服务：

```bash
java -version
```

要求 JDK 17。

```bash
redis-cli ping
```

期望返回：

```txt
PONG
```

确认 MySQL 端口。此前服务器使用过 `33060`：

```bash
mysql -uroot -p -h127.0.0.1 -P33060 olderadmin_fresh -e "SELECT DATABASE();"
```

如果失败，再试默认 `3306`：

```bash
mysql -uroot -p -h127.0.0.1 -P3306 olderadmin_fresh -e "SELECT DATABASE();"
```

以下命令都以 `33060` 为例。如果你的服务器实际是 `3306`，把命令里的 `-P33060` 改为 `-P3306`。

## 二、本地构建

在本地 PowerShell 执行。

后端打包：

```powershell
cd E:\work\irelaxing\code\olderadmin-fresh\backend
```

```powershell
mvn clean package -DskipTests
```

后端产物：

```txt
E:\work\irelaxing\code\olderadmin-fresh\backend\target\olderadmin-backend-0.0.1-SNAPSHOT.jar
```

前端打包：

```powershell
cd E:\work\irelaxing\code\olderadmin-fresh\frontend
```

```powershell
npm run build
```

前端产物：

```txt
E:\work\irelaxing\code\olderadmin-fresh\frontend\dist
```

场地数据脚本：

```txt
E:\work\irelaxing\code\olderadmin-fresh\sql\20260515_seed_center_facility_resources.sql
```

该脚本内容范围：

- 1 栋楼
- 44 个场地
- 31 条设备目录
- 45 条房间设备绑定

脚本使用 `ON DUPLICATE KEY UPDATE`，可以重复执行，适合服务器初始化和后续覆盖更新。

## 三、上传方式选择

### 方式 A：服务器 Git 拉取

如果服务器目录 `/www/wwwroot/olderadmin` 是 Git 仓库，推荐先在本地提交并推送，再服务器拉取。

本地查看状态：

```powershell
cd E:\work\irelaxing\code\olderadmin-fresh
```

```powershell
git status
```

本地推送示例：

```powershell
git push origin main
```

如果直连 GitHub 不稳定，沿用此前代理方式：

```powershell
git -c http.proxy=http://127.0.0.1:7897 -c https.proxy=http://127.0.0.1:7897 push origin main
```

服务器拉取：

```bash
cd /www/wwwroot/olderadmin
```

```bash
git pull origin main
```

服务器重新打包后端：

```bash
cd /www/wwwroot/olderadmin/backend
```

```bash
mvn clean package -DskipTests
```

服务器重新打包前端：

```bash
cd /www/wwwroot/olderadmin/frontend
```

```bash
npm run build
```

### 方式 B：本地构建后直接上传

如果不想在服务器打包，可以直接上传这三个产物：

```txt
backend/target/olderadmin-backend-0.0.1-SNAPSHOT.jar
frontend/dist
sql/20260515_seed_center_facility_resources.sql
```

上传到：

```txt
/www/wwwroot/olderadmin/backend/olderadmin-backend-0.0.1-SNAPSHOT.jar
/www/wwwroot/olderadmin/frontend/dist
/www/wwwroot/olderadmin/sql/20260515_seed_center_facility_resources.sql
```

如果服务器没有 SQL 目录：

```bash
mkdir -p /www/wwwroot/olderadmin/sql
```

## 四、服务器备份

上线前先备份数据库、旧 jar、旧前端 dist。

创建备份目录：

```bash
mkdir -p /www/wwwroot/olderadmin/backup/$(date +%Y%m%d_%H%M%S)
```

记录备份目录变量：

```bash
BACKUP_DIR=/www/wwwroot/olderadmin/backup/$(date +%Y%m%d_%H%M%S)
```

创建目录：

```bash
mkdir -p "$BACKUP_DIR"
```

备份数据库：

```bash
mysqldump -uroot -p -h127.0.0.1 -P33060 --default-character-set=utf8mb4 olderadmin_fresh > "$BACKUP_DIR/olderadmin_fresh.sql"
```

备份旧 jar：

```bash
cp /www/wwwroot/olderadmin/backend/olderadmin-backend-0.0.1-SNAPSHOT.jar "$BACKUP_DIR/olderadmin-backend-0.0.1-SNAPSHOT.jar.bak"
```

备份旧前端：

```bash
cp -r /www/wwwroot/olderadmin/frontend/dist "$BACKUP_DIR/frontend-dist.bak"
```

如果前端实际托管目录不是 `/www/wwwroot/olderadmin/frontend/dist`，以宝塔网站根目录为准。

## 五、部署后端 jar

如果你是服务器 Git 拉取并服务器打包：

```bash
cp /www/wwwroot/olderadmin/backend/target/olderadmin-backend-0.0.1-SNAPSHOT.jar /www/wwwroot/olderadmin/backend/olderadmin-backend-0.0.1-SNAPSHOT.jar
```

如果你是本地构建后上传，确认目标文件存在即可：

```bash
ls -lh /www/wwwroot/olderadmin/backend/olderadmin-backend-0.0.1-SNAPSHOT.jar
```

停止旧后端。先看 8080 上是谁：

```bash
ss -lntp | grep ':8080'
```

如果看到 Java 进程，例如 `pid=2314992`，停止它：

```bash
kill 2314992
```

如果几秒后还在，再确认：

```bash
ss -lntp | grep ':8080'
```

启动新后端。下面是一行命令，按你的实际微信配置和数据库密码替换：

```bash
cd /www/wwwroot/olderadmin/backend && SPRING_PROFILES_ACTIVE=prod OLDERADMIN_DB_URL='jdbc:mysql://127.0.0.1:33060/olderadmin_fresh?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true' OLDERADMIN_DB_USERNAME='root' OLDERADMIN_DB_PASSWORD='替换成数据库密码' OLDERADMIN_JWT_SECRET='替换成至少32位以上随机长密钥' OLDERADMIN_WECHAT_APPID='替换成小程序AppID' OLDERADMIN_WECHAT_SECRET='替换成小程序Secret' nohup java -jar olderadmin-backend-0.0.1-SNAPSHOT.jar > app.log 2>&1 &
```

如果生产库不是 root 用户，改成生产数据库账号：

```txt
OLDERADMIN_DB_USERNAME='olderadmin'
OLDERADMIN_DB_PASSWORD='对应密码'
```

确认 8080 监听：

```bash
ss -lntp | grep ':8080'
```

查看启动日志：

```bash
tail -n 120 /www/wwwroot/olderadmin/backend/app.log
```

如果启动失败，先查关键错误：

```bash
grep -n -E "APPLICATION FAILED|Caused by|BindException|Unable|Error|Exception|Port|Communications|Access denied|Unknown database|Unable to access jarfile" /www/wwwroot/olderadmin/backend/app.log | tail -n 100
```

后端接口验证：

```bash
curl -sS -X POST http://127.0.0.1:8080/api/auth/precheck -H "Content-Type: application/json" --data-raw '{"loginType":"PASSWORD","identity":"admin"}'
```

返回 JSON 即说明后端基本正常。

## 六、导入“老干部楼”和场地数据

确认 SQL 文件存在：

```bash
ls -lh /www/wwwroot/olderadmin/sql/20260515_seed_center_facility_resources.sql
```

导入：

```bash
mysql --default-character-set=utf8mb4 -uroot -p -h127.0.0.1 -P33060 olderadmin_fresh < /www/wwwroot/olderadmin/sql/20260515_seed_center_facility_resources.sql
```

验证楼栋：

```bash
mysql --default-character-set=utf8mb4 -uroot -p -h127.0.0.1 -P33060 olderadmin_fresh -e "SELECT id,building_code,building_name,floor_count,status FROM building WHERE building_code='CENTER_MAIN';"
```

验证楼层场地数：

```bash
mysql --default-character-set=utf8mb4 -uroot -p -h127.0.0.1 -P33060 olderadmin_fresh -e "SELECT floor_no,COUNT(*) AS venue_count FROM venue WHERE building_code='CENTER_MAIN' GROUP BY floor_no ORDER BY floor_no;"
```

验证总场地数：

```bash
mysql --default-character-set=utf8mb4 -uroot -p -h127.0.0.1 -P33060 olderadmin_fresh -e "SELECT COUNT(*) AS venue_count FROM venue WHERE building_code='CENTER_MAIN';"
```

验证设备目录：

```bash
mysql --default-character-set=utf8mb4 -uroot -p -h127.0.0.1 -P33060 olderadmin_fresh -e "SELECT COUNT(*) AS equipment_count FROM equipment_catalog WHERE equipment_code LIKE 'PLAN_EQ_%';"
```

验证房间设备绑定：

```bash
mysql --default-character-set=utf8mb4 -uroot -p -h127.0.0.1 -P33060 olderadmin_fresh -e "SELECT COUNT(*) AS binding_count FROM venue_equipment ve JOIN venue v ON ve.venue_id=v.id WHERE v.building_code='CENTER_MAIN';"
```

期望结果：

```txt
building: 1
venue: 44
floor 1: 3
floor 2: 15
floor 3: 26
equipment_catalog: 31
venue_equipment: 45
```

如果最终产品名称要显示“老干部楼”，执行：

```bash
mysql --default-character-set=utf8mb4 -uroot -p -h127.0.0.1 -P33060 olderadmin_fresh -e "UPDATE building SET building_name='老干部楼',address='老干部楼',updated_at=NOW() WHERE building_code='CENTER_MAIN'; UPDATE venue SET building_name='老干部楼',updated_at=NOW() WHERE building_code='CENTER_MAIN';"
```

注意：如果以后再次执行原始 seed SQL，可能会把名称覆盖回脚本中的名称。长期做法应该把 seed SQL 里的名称统一改成最终名称。

## 七、部署前端 dist

如果前端 dist 在：

```txt
/www/wwwroot/olderadmin/frontend/dist
```

宝塔网站根目录可以直接指向该目录。

如果宝塔网站根目录是另一个目录，例如：

```txt
/www/wwwroot/hselgb
```

则复制前端构建产物：

```bash
rm -rf /www/wwwroot/hselgb/*
```

```bash
cp -r /www/wwwroot/olderadmin/frontend/dist/* /www/wwwroot/hselgb/
```

如果你的宝塔站点根目录就是 `/www/wwwroot/olderadmin/frontend/dist`，不需要复制。

## 八、Nginx / 宝塔配置

PC 前端需要两个关键配置：

1. Vue Router 刷新不 404。
2. `/api` 反向代理到 Spring Boot。

Nginx 核心配置参考：

```nginx
location / {
    try_files $uri $uri/ /index.html;
}

location /api/ {
    proxy_pass http://127.0.0.1:8080/api/;
    proxy_http_version 1.1;
    proxy_set_header Host $host;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto $scheme;
    proxy_connect_timeout 60s;
    proxy_send_timeout 60s;
    proxy_read_timeout 60s;
}
```

宝塔里可以这样设置：

- 网站根目录：前端 `dist` 目录
- 伪静态：`try_files $uri $uri/ /index.html;`
- 反向代理路径：`/api`
- 目标 URL：`http://127.0.0.1:8080`
- 不开启缓存

保存后重载 Nginx：

```bash
nginx -t
```

```bash
nginx -s reload
```

如果是宝塔面板，也可以在面板里点“保存”后自动重载。

## 九、上线验证

后端本机验证：

```bash
curl -sS -X POST http://127.0.0.1:8080/api/auth/precheck -H "Content-Type: application/json" --data-raw '{"loginType":"PASSWORD","identity":"admin"}'
```

域名 API 验证，把域名替换成你的实际域名：

```bash
curl -sS -X POST https://你的域名/api/auth/precheck -H "Content-Type: application/json" --data-raw '{"loginType":"PASSWORD","identity":"admin"}'
```

浏览器验证：

```txt
https://你的域名/login
```

使用管理员账号登录：

```txt
admin / Admin@123456
```

登录后检查：

- 工作台能打开。
- 总览能打开。
- 场地资源 / 楼栋与房间能看到“老干部楼”或“老干部活动中心主楼”。
- 一层、二层、三层场地数量符合预期。
- 房间详情能打开。
- 设备配置能看到绑定设备。
- 封场管理里“选择场地”不显示 `No data`。
- 新建封场能保存。
- 编辑封场能保存。

## 十、常见问题排查

### 1. 访问域名是空白页或刷新 404

检查 Nginx 是否有：

```nginx
try_files $uri $uri/ /index.html;
```

### 2. 前端能打开，但接口 404

检查 `/api` 反向代理是否配置到：

```txt
http://127.0.0.1:8080
```

检查后端是否在监听：

```bash
ss -lntp | grep ':8080'
```

### 3. 后端启动失败，提示数据库连接失败

检查 MySQL 端口是否正确：

```bash
mysql -uroot -p -h127.0.0.1 -P33060 olderadmin_fresh -e "SELECT 1;"
```

如果 33060 不通，试 3306：

```bash
mysql -uroot -p -h127.0.0.1 -P3306 olderadmin_fresh -e "SELECT 1;"
```

### 4. 后端启动失败，提示端口占用

查看占用：

```bash
ss -lntp | grep ':8080'
```

停止旧 Java 进程：

```bash
kill 进程ID
```

### 5. 登录失败或验证码异常

确认 Redis 正常：

```bash
redis-cli ping
```

确认后端日志：

```bash
tail -n 150 /www/wwwroot/olderadmin/backend/app.log
```

### 6. 场地资源为空

确认 seed SQL 是否执行成功：

```bash
mysql --default-character-set=utf8mb4 -uroot -p -h127.0.0.1 -P33060 olderadmin_fresh -e "SELECT COUNT(*) FROM venue WHERE building_code='CENTER_MAIN';"
```

如果返回 0，重新执行：

```bash
mysql --default-character-set=utf8mb4 -uroot -p -h127.0.0.1 -P33060 olderadmin_fresh < /www/wwwroot/olderadmin/sql/20260515_seed_center_facility_resources.sql
```

## 十一、回滚方案

如果部署后出现严重问题，先恢复 jar 和前端。

停止当前后端：

```bash
ss -lntp | grep ':8080'
```

```bash
kill 进程ID
```

恢复旧 jar：

```bash
cp /www/wwwroot/olderadmin/backup/你的备份目录/olderadmin-backend-0.0.1-SNAPSHOT.jar.bak /www/wwwroot/olderadmin/backend/olderadmin-backend-0.0.1-SNAPSHOT.jar
```

恢复旧前端：

```bash
rm -rf /www/wwwroot/olderadmin/frontend/dist
```

```bash
cp -r /www/wwwroot/olderadmin/backup/你的备份目录/frontend-dist.bak /www/wwwroot/olderadmin/frontend/dist
```

重启旧后端时沿用第五节启动命令。

如果数据库也需要回滚：

```bash
mysql -uroot -p -h127.0.0.1 -P33060 olderadmin_fresh < /www/wwwroot/olderadmin/backup/你的备份目录/olderadmin_fresh.sql
```

数据库回滚会覆盖回备份时状态，必须谨慎执行。

## 十二、推荐上线顺序

最终建议按这个顺序做：

1. 本地 `mvn clean package -DskipTests`。
2. 本地 `npm run build`。
3. 上传或服务器 `git pull`。
4. 服务器备份数据库、jar、dist。
5. 替换后端 jar。
6. 重启后端。
7. 验证 `/api/auth/precheck`。
8. 导入 `20260515_seed_center_facility_resources.sql`。
9. 验证楼栋、场地、设备、绑定数量。
10. 部署前端 dist。
11. 配置或确认 Nginx `/api` 反代。
12. 浏览器登录验证。
13. 验证场地资源、总览、封场管理。
14. 修改默认管理员密码。

