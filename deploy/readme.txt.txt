导入步骤（按目标服务器状态二选一）
情况 A：全新服务器（推荐，零手工操作）​

bash

# 把整个 deploy/ 目录拷过去，直接启动
cd deploy && docker compose up -d
# mysql 首次初始化自动执行：1create_table.sql 建表 → 2data.sql 灌数据
# 验证：
docker exec shellforge-mysql mysql -uroot -pshellforge123 -e "SELECT COUNT(*) FROM shellforge.`user`;"
情况 B：目标服务器已经起过 mysql（数据卷非空）​

⚠️ docker-entrypoint-initdb.d 只在数据卷为空的首次初始化时执行，卷非空时情况 A 的自动导入不会触发，需手动灌入：

bash

cd deploy
docker compose up -d
docker exec -i shellforge-mysql mysql -uroot -pshellforge123 shellforge < SQL/2data.sql