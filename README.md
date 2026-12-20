# hmall 黑马商城（微服务版）

基于 Spring Cloud Alibaba 的电商微服务练习项目，在拆分后的商品、购物车、交易、用户、支付服务之上，依次实践了认证授权、搜索、消息队列、服务保护、分布式事务和任务调度。

## 技术栈

| 类别 | 技术 |
| --- | --- |
| 基础框架 | Spring Boot 2.7.12、Spring Cloud 2021.0.3、Spring Cloud Alibaba 2021.0.4.0 |
| 微服务治理 | Nacos 注册/配置中心、Spring Cloud Gateway、OpenFeign + LoadBalancer |
| 安全认证 | Spring Security、OAuth2 Resource Server、RS256 JWT、RBAC（`@PreAuthorize`） |
| 持久化 | MySQL 8、MyBatis-Plus 3.4.3 |
| 缓存/会话 | Redis（令牌黑名单、刷新令牌、登录失败计数） |
| 搜索 | Elasticsearch 7.12.1 + IK 分词 |
| 消息队列 | RabbitMQ（延迟消息插件实现订单超时取消） |
| 服务保护 | Sentinel（限流、线程隔离、Fallback 降级） |
| 分布式事务 | Seata 1.5.2（AT 模式） |
| 任务调度 | XXL-Job 2.3.1 |
| 接口文档 | Knife4j |

## 模块结构

| 模块 | 端口 | 说明 |
| --- | --- | --- |
| `hm-gateway` | 8080 | 网关：统一路由、JWT 鉴权、白名单放行 |
| `item-service` | 8081 | 商品服务：商品 CRUD、ES 搜索、Seata 参与者 |
| `cart-service` | 8082 | 购物车服务：调用商品服务，Seata 参与者 |
| `trade-service` | 8083 | 交易服务：下单（`@GlobalTransactional`）、订单超时关单、支付状态兜底（XXL-Job） |
| `user-service` | 8084 | 用户服务：登录/刷新/注销、地址、余额扣减、角色权限 |
| `pay-service` | 8085 | 支付服务：支付单、余额支付、支付成功通知（MQ） |
| `hm-common` | — | 公共模块：异常、工具类、安全组件（JWT 转换器、401/403 处理器等） |
| `hm-api` | — | Feign 客户端与 DTO，Feign 调用自动透传 Bearer token |
| `hm-service` | 8089 | 旧单体，已从父 POM 移除，仅保留参考 |

其他目录：

- `nacos-config/hmall-shared.yaml`：Nacos 共享配置（Redis、MyBatis-Plus、日志、JWT、安全参数）
- `sql/`：`undo_log.sql`（Seata 回滚日志表）、`role_permission.sql`（角色权限表）
- `api-tests/`：认证授权相关 Postman 集合与环境
- `jmeter/`：Sentinel 雪崩/线程隔离/限流压测脚本与《压测报告.md》
- `seata/`、`seata-server/`、`sentinel/`、`xxl-job/`、`rabbitmq/`、`elasticsearch/`、`filebeat/`、`kibana/`：本地中间件与 ELK 采集配置（多数已在 `.gitignore` 中忽略）

## 核心功能

### 认证授权

- 网关与各微服务均作为 OAuth2 资源服务器，使用 `hmall.jks` 中的 RSA 密钥对做 RS256 签发/验签，并校验 issuer 与 Redis 注销黑名单。
- 登录走 `AuthenticationManager`，登录成功返回 `token` + `refreshToken`；支持刷新令牌轮换、注销、连续登录失败锁定（默认 5 次，锁 10 分钟）。
- 权限模型：用户 → 角色 → `role_permission` 表，JWT 中携带 `roles` / `permissions`；支持 `@PreAuthorize`（如 `hasAuthority('order:read')`、`hasRole('ADMIN')`）。
- 各服务 Controller 通过 `@AuthenticationPrincipal Jwt` 获取当前用户 id；Feign 调用时从 SecurityContext 取出 Bearer token 透传给下游。
- 登录接口 `/users/login`、`/users/refresh` 及商品浏览、搜索等路径在网关白名单放行。

### 订单与支付（RabbitMQ）

- 下单后向延迟交换机 `trade.delay.topic` 发送多档延迟消息（由 `hm.order.timeout-delays` 配置），到期后查询订单状态，未支付则关单并恢复库存。
- 支付成功后向 `pay.topic` 发送 `pay.success` 消息，交易服务消费并标记订单已支付。
- 消费失败进入错误队列；XXL-Job 任务 `checkUnpaidOrderHandler` 作为兜底定期核对未支付订单。

### 商品搜索（Elasticsearch）

- `GET /search/list`、`POST /search/filters`、`GET /search/suggestion`、`POST /search/init?force=true` 由 ES 提供，索引 `items`，支持中文分词与聚合筛选。
- 商品新增、修改、上下架、删除时增量同步到 ES。

### 服务保护与分布式事务

- cart/trade/pay 接入 Sentinel，Feign 集成 FallbackFactory 降级；压测过程与结果见 `jmeter/压测报告.md`。
- 下单链路 `trade → item（扣库存）→ cart（清购物车）` 使用 Seata AT 模式保证一致性，相关库已建 `undo_log` 表。

## 快速开始

### 环境依赖

- JDK 11（父 POM 编译目标为 11，JDK 17+ 下 MyBatis-Plus 3.4.3 的 LambdaQuery 会报 `InaccessibleObjectException`）
- Maven 3.x
- MySQL 8（默认 `root/136888`，按服务分库：`hm-item`、`hm-cart`、`hm-trade`、`hm-user`、`hm-pay`）
- Nacos（默认 `127.0.0.1:8848`，需在控制台创建共享配置 `hmall-shared.yaml`，内容见 `nacos-config/hmall-shared.yaml`）
- Redis（默认 `127.0.0.1:6379`，无密码）
- RabbitMQ（默认 `127.0.0.1:5672`，vhost `/hmall`，账号 `hmall/123`，需启用 `rabbitmq_delayed_message_exchange` 插件）
- Elasticsearch 7.12.1 + IK 分词插件（默认 `127.0.0.1:9200`）
- Seata TC（注册到 Nacos 的 `SEATA_GROUP/seata-server`）
- Sentinel Dashboard（`127.0.0.1:8090`，启动时需指定 `-Dserver.port=8090` 避免占用网关 8080）
- XXL-Job Admin（`127.0.0.1:8088`，库脚本见 `xxl-job/tables_xxl_job.sql`，执行器组需包含 `trade-service-executor`）
- 前端 Nginx（反向代理 `/api` 到网关，商城 18080、后台 18081）

### 初始化数据库

各服务库建表脚本（`hm-item` / `hm-cart` / `hm-trade` / `hm-user` / `hm-pay`）按需导入后，再执行：

```bash
mysql -uroot -p < sql/undo_log.sql
mysql -uroot -p hm-user < sql/role_permission.sql
```

### 构建与启动

```bash
# 编译打包（以 JDK 11 为例）
JAVA_HOME=C:/Users/oxc/.jdks/temurin-11 mvn -q -DskipTests clean package

# 依次启动（必须带 -Dfile.encoding=UTF-8，否则 Nacos 共享配置中的中文注释会导致读取失败）
java -Dfile.encoding=UTF-8 -jar hm-gateway/target/hm-gateway.jar
java -Dfile.encoding=UTF-8 -jar item-service/target/item-service.jar
java -Dfile.encoding=UTF-8 -jar cart-service/target/cart-service.jar
java -Dfile.encoding=UTF-8 -jar trade-service/target/trade-service.jar
java -Dfile.encoding=UTF-8 -jar user-service/target/user-service.jar
java -Dfile.encoding=UTF-8 -jar pay-service/target/pay-service.jar
```

### 接口文档与测试

- Knife4j 文档：`http://localhost:<端口>/doc.html`（网关未配置 `/doc.html` 路由，请直接访问各服务端口）
- 账号：`Jack` / `Rose` / `Hope` / `Thomas`，密码均为 `123`；用户名 `admin` 登录后拥有 `ROLE_ADMIN`
- 认证接口测试：用 Postman 导入 `api-tests/hmall-security.postman_collection.json` 和 `api-tests/hmall-security.postman_environment.json`
- 登录示例：

```bash
curl -X POST http://localhost:8080/users/login \
  -H "Content-Type: application/json" \
  -d '{"username":"Jack","password":"123"}'
```

## 注意事项

- 各服务启动时从 Nacos 读取 `hmall-shared.yaml`，修改 JWT 密钥位置、TTL 等配置请同步更新 Nacos 中的共享配置。
- `hmall.jks` 为演示用密钥库（密码 `hmall123`），生产环境请替换为自己的密钥并妥善保管。
- `trade-service` 的 XXL-Job 执行器若调度中心运行在 Docker 中，需设置 `xxl.job.executor.ip=host.docker.internal` 以便回调宿主机执行器。
- `item-service` 中的 `DemoController`（`/demo/slow`）仅用于 Sentinel 压测演示，可在压测结束后删除。
