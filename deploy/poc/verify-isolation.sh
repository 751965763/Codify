#!/usr/bin/env bash
# ==============================================================================
# Codify 预览隔离自动校验（Sprint 0 / Sprint 6 复用）
# ------------------------------------------------------------------------------
# 用法：先启动 codify compose（或本地 nginx），再把攻击样例工作区放进 nginx
# 可访问的工作区卷，然后执行本脚本：
#   bash deploy/poc/verify-isolation.sh [主站地址] [预览页地址]
# 默认：主站 http://localhost:8090  预览页 http://poc.preview.localhost:8090/
#
# 校验项：
#   1) 预览响应必须带严格 CSP（含 connect-src 'self'）
#   2) 预览响应禁止设置 X-Frame-Options DENY/SAMEORIGIN（允许主站 iframe 嵌套）
#   3) 预览域不代理主站 /api（相对 /api 请求必须 404 或 401）
#   4) 预览响应不得下发任何 Set-Cookie
#   5) 主站必须设置 X-Frame-Options SAMEORIGIN（主站自身防嵌套）
# ==============================================================================
set -u

MAIN_URL="${1:-http://localhost:8090}"
PREVIEW_URL="${2:-http://poc.preview.localhost:8090/}"
FAIL=0

check() {
  local name="$1" ok="$2" detail="$3"
  if [ "$ok" = "1" ]; then
    echo "[PASS] $name — $detail"
  else
    echo "[FAIL] $name — $detail"
    FAIL=1
  fi
}

CSP=$(curl -sI "$PREVIEW_URL" | tr -d '\r' | grep -i '^content-security-policy:' | head -1)
CSP_HAS_CONNECT=$(echo "$CSP" | grep -ci "connect-src 'self'" || true)
CSP_HAS_SCRIPT=$(echo "$CSP" | grep -ci "script-src" || true)
CSP_HAS_OBJECT_NONE=$(echo "$CSP" | grep -ci "object-src 'none'" || true)
if [ -z "$CSP" ]; then
  check "预览 CSP 注入" 0 "响应缺失 Content-Security-Policy 头"
elif [ "${CSP_HAS_CONNECT:-0}" -ge 1 ] && [ "${CSP_HAS_SCRIPT:-0}" -ge 1 ] && [ "${CSP_HAS_OBJECT_NONE:-0}" -ge 1 ]; then
  check "预览 CSP 注入" 1 "connect-src 'self' + script-src 白名单 + object-src 'none' 齐备"
else
  check "预览 CSP 注入" 0 "CSP 头不完整: $CSP"
fi

XFO=$(curl -sI "$PREVIEW_URL" | tr -d '\r' | grep -i '^x-frame-options:' | head -1)
if [ -z "$XFO" ]; then
  check "预览域允许 iframe 嵌套" 1 "未设置 X-Frame-Options（由 CSP frame-ancestors 精确放行主站）"
else
  check "预览域允许 iframe 嵌套" 0 "预览域不应设置 X-Frame-Options: $XFO"
fi

API_CODE=$(curl -s -o /dev/null -w "%{http_code}" "$PREVIEW_URL/api/v1/workspaces")
case "$API_CODE" in
  404|401|403) check "预览域无 /api 代理" 1 "相对 /api 返回 $API_CODE" ;;
  *) check "预览域无 /api 代理" 0 "相对 /api 返回 $API_CODE，疑似误代理主站接口" ;;
esac

COOKIE_SET=$(curl -sI "$PREVIEW_URL" | tr -d '\r' | grep -ci '^set-cookie:' || true)
if [ "${COOKIE_SET:-0}" -eq 0 ]; then
  check "预览响应无 Cookie 下发" 1 "未发现 Set-Cookie"
else
  check "预览响应无 Cookie 下发" 0 "检测到 $COOKIE_SET 个 Set-Cookie"
fi

MAIN_XFO=$(curl -sI "$MAIN_URL" | tr -d '\r' | grep -i '^x-frame-options:' | head -1)
case "$MAIN_XFO" in
  *SAMEORIGIN*|*DENY*) check "主站防嵌套" 1 "$MAIN_XFO" ;;
  "") check "主站防嵌套" 0 "主站缺少 X-Frame-Options" ;;
esac

if [ "$FAIL" -eq 0 ]; then
  echo "== 隔离自动校验全部通过 =="
else
  echo "== 存在未通过项，禁止进入下一阶段 =="
  exit 1
fi
