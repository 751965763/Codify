/**
 * 测试环境补丁：在 node 测试环境（无浏览器全局）下补充 sessionStorage / localStorage，
 * 避免 `@vben/stores` 在模块导入期直接引用 `sessionStorage` 抛 `ReferenceError`。
 * 本文件必须在导入 `#/api/request`（及其依赖链）之前被导入，故 ws.spec.ts 将其置于首位。
 */
if (typeof (globalThis as any).sessionStorage === 'undefined') {
  const createStorage = () => {
    const map = new Map<string, string>();
    return {
      getItem: (key: string) => (map.has(key) ? (map.get(key) as string) : null),
      setItem: (key: string, value: string) => void map.set(key, String(value)),
      removeItem: (key: string) => void map.delete(key),
      clear: () => map.clear(),
      key: (index: number) => Array.from(map.keys())[index] ?? null,
      get length() {
        return map.size;
      },
    };
  };
  (globalThis as any).sessionStorage = createStorage();
  (globalThis as any).localStorage = createStorage();
}

export {};
