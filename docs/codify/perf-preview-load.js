// Codify 预览并发压测（Sprint 6，NFR-01：600 并发预览请求）
// 用法：node perf-preview-load.js [并发数] [总请求数]
// 通过 127.0.0.1 + Host 头直打 nginx（*.preview 子域正则匹配），
// 绕开 Node DNS 不解析 *.localhost 的限制。
const CONCURRENCY = Number(process.argv[2] ?? 600);
const TOTAL = Number(process.argv[3] ?? 1800);
const TARGET = "http://127.0.0.1:8090/";
const HOST = "c1-u3.preview.localhost";

const latencies = [];
let errors = 0;
let done = 0;
let lastStatus = 0;

async function worker() {
  while (done < TOTAL) {
    const start = performance.now();
    try {
      const resp = await fetch(TARGET, {
        cache: "no-store",
        headers: { Host: HOST },
      });
      lastStatus = resp.status;
      if (resp.status !== 200) errors++;
    } catch {
      errors++;
    }
    latencies.push(performance.now() - start);
    done++;
  }
}

async function main() {
  console.log(`并发=${CONCURRENCY} 总请求=${TOTAL} 目标=${TARGET}（Host: ${HOST}）`);
  const start = performance.now();
  await Promise.all(
    Array.from({ length: Math.min(CONCURRENCY, TOTAL) }, () => worker()),
  );
  const wall = (performance.now() - start) / 1000;
  latencies.sort((a, b) => a - b);
  const pct = (p) =>
    latencies[Math.min(latencies.length - 1, Math.floor((p / 100) * latencies.length))]
      .toFixed(0);
  console.log(`完成 ${latencies.length} 请求 / 错误 ${errors}（最后状态码 ${lastStatus}）/ 墙钟 ${wall.toFixed(2)}s / QPS ${(latencies.length / wall).toFixed(1)}`);
  console.log(`P50=${pct(50)}ms P90=${pct(90)}ms P95=${pct(95)}ms P99=${pct(99)}ms`);
  console.log(`P95 判定（≤1500ms，NFR-02 预览首屏）: ${Number(pct(95)) <= 1500 ? "PASS" : "FAIL"}`);
}

main();
