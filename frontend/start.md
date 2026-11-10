# 1) 建库 + 建表
mysql -u root -p -e "CREATE DATABASE shellforge DEFAULT CHARACTER SET utf8mb4;"
mysql -u root -p shellforge < src/main/resources/schema.sql

# 2) 后端（首次启动自动 seed admin/admin123 + super-admin + 全部权限码）
./mvnw spring-boot:run          # :8080

# 3) 前端
cd frontend
pnpm install
pnpm --filter @vben/web-antd dev


4) 启动
npx vite --mode development --port 5173 
