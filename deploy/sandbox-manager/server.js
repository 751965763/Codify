'use strict';
/**
 * Codify 沙箱管理服务（code-server 容器池）
 * ----------------------------------------------------------------------------
 * 职责：
 *   1. 按工作区命名空间创建 / 启动独立的 code-server 容器（只挂载该命名空间子目录，
 *      学生无法读取他人代码）；
 *   2. 池化：容器启动后保持 Running，由工作台心跳续期，闲置超时自动 stop（释放内存）；
 *   3. 按「实际并发」扩容：仅当 ensure 被调用（学生真正打开工作台）才启动容器，
 *      maxRunning 达到上限时按 LRU 停止最久未活跃的容器；
 *   4. 启动时预热镜像（不存在则 pull），避免课堂首次进入的拉取抖动。
 *
 * 该服务只被后端 app 调用，持有 docker.sock；对外必须放在内网（不对宿主机映射端口），
 * 并使用 X-Sandbox-Token 内部令牌鉴权。
 */

const http = require('http');
const fs = require('fs');
const path = require('path');

// ============================ 配置 ============================
const PORT = parseInt(process.env.PORT || '8091', 10);
const INTERNAL_TOKEN = process.env.SANDBOX_TOKEN || 'codify-sandbox-dev-token';
const IMAGE = process.env.CODE_SERVER_IMAGE || 'codify-code-server:local';
const DOCKER_SOCK = process.env.DOCKER_SOCK || '/var/run/docker.sock';
/** 闲置回收时间（分钟），教学场景默认 20 分钟 */
const IDLE_MS = parseInt(process.env.IDLE_MINUTES || '20', 10) * 60 * 1000;
/** 实际并发上限（同时 Running 的 code-server 容器数） */
const MAX_RUNNING = parseInt(process.env.MAX_RUNNING || '30', 10);
/** 单容器 CPU 配额（核，可小数） */
const NANO_CPUS = Math.round(parseFloat(process.env.CPU_LIMIT || '0.5') * 1e9);
/** 单容器内存上限（MB） */
const MEMORY_BYTES = parseInt(process.env.MEMORY_MB || '1024', 10) * 1024 * 1024;
const PIDS_LIMIT = parseInt(process.env.PIDS_LIMIT || '256', 10);
/** 容器内 code-server 监听端口 / 工作区挂载点 */
const CS_PORT = 8080;
const WORKSPACE_MOUNT = '/srv/workspaces';
/** 工作区卷在本服务容器内的挂载点（用于探测卷名、预创建命名空间子目录） */
const WORKSPACE_REF = '/srv/workspaces-ref';
/**
 * 个性化数据卷（code-server 的 --user-data-dir）：保存学生自选主题、
 * 字号、快捷键等 settings.json，容器重建/回收后再进入仍然保留。
 */
const IDE_DATA_REF = '/srv/ide-data-ref';
const IDE_DATA_MOUNT = '/root/.local/share/code-server';
/** 镜像内预装扩展目录（简体中文语言包等，与用户数据卷分离） */
const EXTENSIONS_DIR = '/opt/codify/extensions';
/**
 * 教学镜像版本：镜像内容随 Dockerfile.code-server 变化时递增，
 * ensureImage 发现本地镜像版本不一致会自动重建（否则旧镜像会一直复用）。
 */
const IMAGE_VERSION = '3';
const LANGUAGE_PACK_FILE = 'vscode-language-pack-zh-hans-1.101.0.vsix';
/** 镜像内预装的 Vue 教学扩展（与 Dockerfile.code-server 保持一致，随构建上下文打包） */
const BUNDLED_EXTENSIONS = ['vue-volar-3.3.14.vsix', 'vue-vine-1.7.28.vsix'];
/** 语言包扩展标识与版本（须与 LANGUAGE_PACK_FILE 及镜像内安装路径一致） */
const LANGUAGE_PACK_ID = 'ms-ceintl.vscode-language-pack-zh-hans';
const LANGUAGE_PACK_VERSION = '1.101.0';
/** 等待 code-server 就绪的最长时间（首次启动 + 卷挂载） */
const READY_TIMEOUT_MS = parseInt(process.env.READY_TIMEOUT_MS || '90000', 10);
const REAPER_INTERVAL_MS = 30000;

const NAMESPACE_RE = /^[a-z0-9](?:[a-z0-9-]*[a-z0-9])?$/;

// ============================ Docker Engine API ============================
/**
 * 直接通过 unix socket 调用 Docker Engine API（不引入 dockerode，镜像零依赖）。
 * 不写 API 版本前缀 = 使用 daemon 支持的最新版本（Docker 29 支持 volume Subpath）。
 */
function dockerRequest(method, path, body, timeoutMs = 60000, contentType = 'application/json') {
  return new Promise((resolve, reject) => {
    let payload = null;
    if (body !== undefined) {
      payload = Buffer.isBuffer(body) ? body : Buffer.from(JSON.stringify(body));
    }
    const req = http.request(
      {
        socketPath: DOCKER_SOCK,
        path,
        method,
        headers: {
          'Content-Type': contentType,
          ...(payload ? { 'Content-Length': payload.length } : {}),
        },
        timeout: timeoutMs,
      },
      (res) => {
        let data = '';
        res.setEncoding('utf8');
        res.on('data', (chunk) => (data += chunk));
        res.on('end', () => {
          let json = null;
          try {
            json = data ? JSON.parse(data) : null;
          } catch {
            // 非 JSON 响应（如镜像 pull 流式日志）保持原文
          }
          if (res.statusCode >= 200 && res.statusCode < 300) {
            resolve({ status: res.statusCode, body: json, raw: data });
          } else {
            const err = new Error(`docker ${method} ${path} -> ${res.statusCode} ${data}`);
            err.statusCode = res.statusCode;
            err.body = json;
            reject(err);
          }
        });
      },
    );
    req.on('timeout', () => req.destroy(new Error(`docker timeout: ${method} ${path}`)));
    req.on('error', reject);
    if (payload) req.write(payload);
    req.end();
  });
}

/** 运行时发现：自身容器挂载的工作区卷名与所在网络名（免手写 compose 前缀）。 */
const runtime = { volume: null, network: null, ideDataVolume: null };

async function discoverRuntime() {
  const hostname = process.env.HOSTNAME || '';
  if (hostname) {
    try {
      const { body } = await dockerRequest('GET', `/containers/${hostname}/json`);
      const wsMount = (body.Mounts || []).find((m) => m.Destination === '/srv/workspaces-ref');
      if (wsMount && wsMount.Name) runtime.volume = wsMount.Name;
      const ideMount = (body.Mounts || []).find((m) => m.Destination === IDE_DATA_REF);
      if (ideMount && ideMount.Name) runtime.ideDataVolume = ideMount.Name;
      const nets = (body.NetworkSettings && body.NetworkSettings.Networks) || {};
      const candidate = Object.keys(nets).find((k) => !['bridge', 'host', 'none'].includes(k));
      if (candidate) runtime.network = candidate;
    } catch (e) {
      console.warn('[sandbox] 无法探测自身容器信息，回退环境变量:', e.message);
    }
  }
  runtime.volume = process.env.WORKSPACE_VOLUME || runtime.volume || 'codify_codify-workspaces';
  runtime.ideDataVolume =
    process.env.IDE_DATA_VOLUME || runtime.ideDataVolume || 'codify_codify-ide-data';
  runtime.network = process.env.DOCKER_NETWORK || runtime.network || 'codify_codify-net';
  console.log(
    `[sandbox] 工作区卷=${runtime.volume} 个性化数据卷=${runtime.ideDataVolume} 网络=${runtime.network}`,
  );
}

function containerName(ns) {
  return `codify-cs-${ns}`;
}

function internalAddress(ns) {
  return `http://${containerName(ns)}:${CS_PORT}`;
}

async function findContainer(ns) {
  const name = containerName(ns);
  const filters = encodeURIComponent(JSON.stringify({ name: [`^/${name}$`] }));
  const { body } = await dockerRequest('GET', `/containers/json?all=1&filters=${filters}`);
  const exact = (body || []).find((c) => (c.Names || []).includes(`/${name}`));
  if (exact) return exact;
  // 兜底：早期版本容器名未生效会生成随机名，按标签认领并重命名，避免重复创建
  const labelFilters = encodeURIComponent(
    JSON.stringify({ label: [`codify.ide=code-server`, `codify.namespace=${ns}`] }),
  );
  const { body: labeled } = await dockerRequest(
    'GET',
    `/containers/json?all=1&filters=${labelFilters}`,
  );
  const found = (labeled || [])[0];
  if (found) {
    try {
      await dockerRequest('POST', `/containers/${found.Id}/rename?name=${encodeURIComponent(name)}`);
      console.log(`[sandbox] 已认领并重命名容器 ${found.Id.slice(0, 12)} -> ${name}`);
    } catch (e) {
      console.warn(`[sandbox] 重命名容器失败：${e.message}`);
    }
  }
  return found || null;
}

async function startContainer(id) {
  try {
    await dockerRequest('POST', `/containers/${id}/start`);
  } catch (e) {
    // 304: 已经在运行
    if (e.statusCode !== 304) throw e;
  }
}

async function stopContainer(id, reason) {
  try {
    const info = await dockerRequest('GET', `/containers/${id}/json`);
    if (info.body && info.body.State && !info.body.State.Running) return;
    await dockerRequest('POST', `/containers/${id}/stop?t=5`, undefined, 30000);
    console.log(`[sandbox] 已停止容器 ${id.slice(0, 12)}（${reason}）`);
  } catch (e) {
    if (e.statusCode === 404 || e.statusCode === 304) return;
    console.warn(`[sandbox] 停止容器失败 ${id.slice(0, 12)}: ${e.message}`);
  }
}

/** 创建容器：只挂载该命名空间的工作区子目录 + 该命名空间的个性化设置子目录（Docker ≥26 volume-subpath）。 */
async function createContainer(ns) {
  const name = containerName(ns);
  const hostConfig = {
    NetworkMode: runtime.network,
    NanoCpus: NANO_CPUS,
    Memory: MEMORY_BYTES,
    MemorySwap: MEMORY_BYTES,
    PidsLimit: PIDS_LIMIT,
    AutoRemove: false,
    RestartPolicy: { Name: 'no' },
    Mounts: [
      {
        Type: 'volume',
        Source: runtime.volume,
        Target: WORKSPACE_MOUNT,
        VolumeOptions: { Subpath: ns },
      },
      {
        Type: 'volume',
        Source: runtime.ideDataVolume,
        Target: IDE_DATA_MOUNT,
        VolumeOptions: { Subpath: ns },
      },
    ],
  };
  const body = {
    Image: IMAGE,
    User: '10001:0',
    WorkingDir: WORKSPACE_MOUNT,
    Env: ['HOME=/home/coder'],
    Labels: { 'codify.ide': 'code-server', 'codify.namespace': ns, 'codify.ide.version': IMAGE_VERSION },
    // --locale zh-cn：界面中文化（镜像内已预装 1.101.0 简体中文语言包）；
    // --extensions-dir：语言包放镜像内固定目录，与用户数据卷（主题等设置）分离。
    Cmd: [
      '--auth',
      'none',
      '--disable-telemetry',
      '--disable-update-check',
      '--locale',
      'zh-cn',
      '--extensions-dir',
      EXTENSIONS_DIR,
      '--bind-addr',
      `0.0.0.0:${CS_PORT}`,
      '--user-data-dir',
      IDE_DATA_MOUNT,
      WORKSPACE_MOUNT,
    ],
    HostConfig: hostConfig,
  };
  try {
    // 注意：容器名必须走 query 参数（body 中的 name 会被 Docker 忽略并生成随机名）
    const { body: created } = await dockerRequest(
      'POST',
      `/containers/create?name=${encodeURIComponent(name)}`,
      body,
    );
    return created.Id;
  } catch (e) {
    // 兜底：旧版 API 不支持 VolumeOptions.Subpath 时，用卷在宿主机的 Mountpoint 做 bind
    if (e.statusCode === 400 && /subpath|volume.*option/i.test(e.message)) {
      const { body: wsVol } = await dockerRequest('GET', `/volumes/${encodeURIComponent(runtime.volume)}`);
      const { body: ideVol } = await dockerRequest(
        'GET',
        `/volumes/${encodeURIComponent(runtime.ideDataVolume)}`,
      );
      const wsRoot = wsVol && wsVol.Mountpoint;
      const ideRoot = ideVol && ideVol.Mountpoint;
      if (!wsRoot || !ideRoot) throw e;
      console.warn('[sandbox] volume-subpath 不可用，回退 bind 挂载');
      delete hostConfig.Mounts;
      hostConfig.Binds = [
        `${wsRoot}/${ns}:${WORKSPACE_MOUNT}:rw`,
        `${ideRoot}/${ns}:${IDE_DATA_MOUNT}:rw`,
      ];
      const { body: created } = await dockerRequest(
        'POST',
        `/containers/create?name=${encodeURIComponent(name)}`,
        body,
      );
      return created.Id;
    }
    throw e;
  }
}

/** 预创建工作区/个性化设置两个卷下的命名空间子目录（幂等，失败不阻断）。 */
function ensureWorkspaceDirs(ns) {
  try {
    fs.mkdirSync(path.join(WORKSPACE_REF, ns), { recursive: true });
    fs.mkdirSync(path.join(IDE_DATA_REF, ns), { recursive: true });
    fs.chownSync(path.join(WORKSPACE_REF, ns), 10001, 0);
    fs.chownSync(path.join(IDE_DATA_REF, ns), 10001, 0);
    fs.chmodSync(path.join(WORKSPACE_REF, ns), 0o775);
    fs.chmodSync(path.join(IDE_DATA_REF, ns), 0o775);
  } catch (e) {
    console.warn(`[sandbox] 预创建命名空间目录失败 ${ns}: ${e.message}`);
  }
}

/**
 * 教学场景默认编辑器设置。
 *
 * maxTsServerMemory：VS Code 默认给每个 tsserver 3GB 堆上限（实测命令行
 * --max-old-space-size=3072，且 Volar 会同时起 partialSemantic + 主语义两个
 * tsserver），对教学体量的项目严重过剩；压到 512MB 不影响功能，只是更早 GC。
 * disableAutomaticTypeAcquisition：关闭 @types 自动下载，省掉常驻的
 * typingsInstaller 进程（实测约 86MB），也避免离线/校园网环境卡在下载。
 * watchOptions：大项目索引时降低文件监听开销。
 */
const DEFAULT_USER_SETTINGS = {
  // 沙箱内每个学生只能访问自己的命名空间目录，扩展也由镜像统一预装，
  // 无需工作区信任；关闭后不再弹「是否信任此工作区作者」，也不会落到
  // 限制模式（限制模式下 Volar 等扩展被禁用，等于没有智能提示）。
  'security.workspace.trust.enabled': false,
  // 默认深色主题；学生手动换过主题后该键已存在，不会被这里覆盖。
  'workbench.colorTheme': 'Default Dark Modern',
  'typescript.tsserver.maxTsServerMemory': 512,
  'typescript.disableAutomaticTypeAcquisition': true,
  'typescript.tsserver.watchOptions': { watchFile: 'useFsEventsOnParentDirectory' },
};

/**
 * 下发默认编辑器设置（幂等）：文件不存在时整体写入；已存在时只补充缺失的键，
 * 不覆盖学生自己改过的配置。VS Code 的 settings.json 允许注释（JSONC），
 * 解析失败说明学生用了注释格式，此时原样保留、不做任何修改。
 */
function ensureDefaultSettings(ns, userDir) {
  const settingsPath = path.join(userDir, 'settings.json');
  if (!fs.existsSync(settingsPath)) {
    fs.writeFileSync(settingsPath, `${JSON.stringify(DEFAULT_USER_SETTINGS, null, 2)}\n`);
    console.log(`[sandbox] 已写入默认编辑器设置：${ns}`);
    return;
  }
  let current;
  try {
    current = JSON.parse(fs.readFileSync(settingsPath, 'utf8'));
  } catch {
    return;
  }
  if (!current || typeof current !== 'object' || Array.isArray(current)) return;
  let changed = 0;
  for (const [key, value] of Object.entries(DEFAULT_USER_SETTINGS)) {
    if (!(key in current)) {
      current[key] = value;
      changed += 1;
    }
  }
  if (changed > 0) {
    fs.writeFileSync(settingsPath, `${JSON.stringify(current, null, 2)}\n`);
    console.log(`[sandbox] 已补充默认编辑器设置 ${changed} 项：${ns}`);
  }
}

/**
 * 默认显示语言：VS Code 的显示语言读取自 {user-data-dir}/User/argv.json，
 * 仅在文件不存在时写入 zh-cn（首次进入），学生之后在 UI 里切换语言会覆盖该文件
 * 并随个性化数据卷持久化，不会被这里重置。
 *
 * 另外必须预置 languagepacks.json：VS Code 服务端靠它定位语言包的翻译文件，
 * 缺失时即使 locale=zh-cn 也会整体回退英文（该文件平时由 UI 的
 * 「配置显示语言」动作写入，容器首次启动前不可能有 UI 操作，故在此预置）。
 */
function ensureDefaultLocale(ns) {
  try {
    const userDir = path.join(IDE_DATA_REF, ns, 'User');
    fs.mkdirSync(userDir, { recursive: true });
    const argvPath = path.join(userDir, 'argv.json');
    if (!fs.existsSync(argvPath)) {
      fs.writeFileSync(argvPath, '{\n  "locale": "zh-cn"\n}\n');
      console.log(`[sandbox] 已写入默认显示语言 zh-cn：${ns}`);
    }
    ensureDefaultSettings(ns, userDir);
    const langPacksPath = path.join(IDE_DATA_REF, ns, 'languagepacks.json');
    if (!fs.existsSync(langPacksPath)) {
      const packDir = `${EXTENSIONS_DIR}/${LANGUAGE_PACK_ID}-${LANGUAGE_PACK_VERSION}`;
      const payload = {
        'zh-cn': {
          hash: `${LANGUAGE_PACK_ID}-${LANGUAGE_PACK_VERSION}`,
          extensions: [
            {
              extensionIdentifier: { id: LANGUAGE_PACK_ID, uuid: LANGUAGE_PACK_ID },
              version: LANGUAGE_PACK_VERSION,
            },
          ],
          translations: { vscode: `${packDir}/translations/main.i18n.json` },
          label: '中文（简体）',
        },
      };
      fs.writeFileSync(langPacksPath, JSON.stringify(payload, null, 2));
      console.log(`[sandbox] 已预置中文语言包配置：${ns}`);
    }
  } catch (e) {
    console.warn(`[sandbox] 初始化默认显示语言失败 ${ns}: ${e.message}`);
  }
}

/** 等待 code-server /healthz 就绪（容器名在 codify 网络内可直接解析）。 */
async function waitReady(ns, timeoutMs) {
  const deadline = Date.now() + timeoutMs;
  let lastError = null;
  while (Date.now() < deadline) {
    try {
      await new Promise((resolve, reject) => {
        const req = http.get(
          { host: containerName(ns), port: CS_PORT, path: '/healthz', timeout: 3000 },
          (res) => {
            res.resume();
            res.on('end', () => (res.statusCode < 500 ? resolve() : reject(new Error(`healthz ${res.statusCode}`))));
          },
        );
        req.on('timeout', () => req.destroy(new Error('healthz timeout')));
        req.on('error', reject);
      });
      return;
    } catch (e) {
      lastError = e;
      await new Promise((r) => setTimeout(r, 1000));
    }
  }
  throw new Error(`code-server 启动超时（${timeoutMs}ms）：${lastError && lastError.message}`);
}

// ============================ 镜像预热 ============================
let imageReady = null;

/** 生成单个 tar 条目（ustar 头 + 内容 + 512 对齐填充）。 */
function tarEntry(name, content) {
  const data = Buffer.isBuffer(content) ? content : Buffer.from(content, 'utf8');
  const header = Buffer.alloc(512, 0);
  header.write(name, 0, 100, 'utf8');
  header.write('0000644\0', 100, 8);
  header.write('0000000\0', 108, 8);
  header.write('0000000\0', 116, 8);
  header.write(`${data.length.toString(8).padStart(11, '0')}\0`, 124, 12);
  header.write('00000000000\0', 136, 12);
  header.write('        ', 148, 8);
  header.write('0', 156, 1);
  header.write('ustar\0', 257, 6);
  header.write('00', 263, 2);
  let sum = 0;
  for (const b of header) sum += b;
  header.write(`${sum.toString(8).padStart(6, '0')}\0 `, 148, 8);
  const padding = Buffer.alloc((512 - (data.length % 512)) % 512, 0);
  return Buffer.concat([header, data, padding]);
}

/** 生成最小 tar 构建上下文（Dockerfile + 离线语言包 vsix）。 */
function buildContextTar(entries) {
  return Buffer.concat([...entries.map((e) => tarEntry(e.name, e.content)), Buffer.alloc(1024, 0)]);
}

/** 本地构建教学镜像（镜像内容版本变化时重建；文本 Dockerfile + 二进制 vsix 一并进上下文）。 */
async function buildImage() {
  const dockerfilePath = path.join(__dirname, 'Dockerfile.code-server');
  const dockerfile = fs.readFileSync(dockerfilePath, 'utf8');
  const context = buildContextTar([
    { name: 'Dockerfile.code-server', content: dockerfile },
    // 语言包 + Vue Official + Vue Vine：随构建上下文送入 Docker，离线也能构建
    ...[LANGUAGE_PACK_FILE, ...BUNDLED_EXTENSIONS].map((f) => ({
      name: f,
      content: fs.readFileSync(path.join(__dirname, f)),
    })),
  ]);
  console.log(`[sandbox] 本地构建镜像 ${IMAGE}（版本 ${IMAGE_VERSION}，首次约 1 分钟）`);
  const labels = encodeURIComponent(JSON.stringify({ 'codify.image.version': IMAGE_VERSION }));
  const { raw } = await dockerRequest(
    'POST',
    `/build?t=${encodeURIComponent(IMAGE)}&dockerfile=Dockerfile.code-server&labels=${labels}`,
    context,
    900000,
    'application/x-tar',
  );
  if (/"error"\s*:/.test(raw || '')) {
    throw new Error(`镜像构建失败：${(raw || '').slice(-800)}`);
  }
  console.log(`[sandbox] 镜像构建完成：${IMAGE}（版本 ${IMAGE_VERSION}）`);
}

async function ensureImage() {
  if (imageReady) return imageReady;
  imageReady = (async () => {
    try {
      const { body } = await dockerRequest('GET', `/images/${encodeURIComponent(IMAGE)}/json`);
      const labels = (body && body.Config && body.Config.Labels) || {};
      if (labels['codify.image.version'] === IMAGE_VERSION) {
        console.log(`[sandbox] 镜像已存在：${IMAGE}（版本 ${IMAGE_VERSION}）`);
        return;
      }
      console.log(
        `[sandbox] 镜像版本不匹配（本地 ${labels['codify.image.version'] || '未知'} < 期望 ${IMAGE_VERSION}），重建`,
      );
    } catch (e) {
      if (e.statusCode !== 404) throw e;
    }
    await buildImage();
  })().catch((e) => {
    imageReady = null;
    throw e;
  });
  return imageReady;
}

// ============================ 会话池 ============================
/** ns -> { lastTouch:number, running:boolean, starting:Promise|null, version:string } */
const sessions = new Map();

function sessionOf(ns) {
  let st = sessions.get(ns);
  if (!st) {
    st = { lastTouch: Date.now(), running: false, starting: null };
    sessions.set(ns, st);
  }
  return st;
}

function runningSessions() {
  return [...sessions.entries()].filter(([, st]) => st.running);
}

/** LRU：达到并发上限时停止最久未活跃的容器，为新课腾出容量。 */
async function enforceCapacity(excludeNs) {
  const running = runningSessions().filter(([ns]) => ns !== excludeNs);
  if (running.length < MAX_RUNNING) return;
  running.sort((a, b) => a[1].lastTouch - b[1].lastTouch);
  const need = running.length - MAX_RUNNING + 1;
  for (let i = 0; i < need && i < running.length; i += 1) {
    const [ns, st] = running[i];
    const c = await findContainer(ns).catch(() => null);
    if (c) await stopContainer(c.Id, `LRU 扩容回收（上限 ${MAX_RUNNING}）`);
    st.running = false;
  }
}

async function doEnsure(ns) {
  const st = sessionOf(ns);
  st.lastTouch = Date.now();

  // 命名空间目录兜底创建（Subpath 挂载要求子目录已存在，否则容器 start 报
  // "cannot access path"）+ 首次进入写入默认显示语言。即使容器已在运行也执行，
  // 保证「库里有记录但卷被重置」「学生从未打开过 UI」等场景同样生效。
  ensureWorkspaceDirs(ns);
  ensureDefaultLocale(ns);

  // 镜像/容器参数版本变化时，即使容器仍在运行也要重建（语言包、挂载变更需重启生效）
  if (st.running && st.version === IMAGE_VERSION) {
    return { namespace: ns, address: internalAddress(ns), status: 'reused' };
  }
  await ensureImage();
  await discoverRuntimeIfNeeded();
  await enforceCapacity(ns);

  let container = await findContainer(ns);
  let status = 'reused';
  if (container) {
    // 容器参数/镜像内嵌内容（语言包等）变更后，旧容器需要重建才能生效
    const info = await dockerRequest('GET', `/containers/${container.Id}/json`);
    const labels = (info.body && info.body.Config && info.body.Config.Labels) || {};
    if (labels['codify.ide.version'] !== IMAGE_VERSION) {
      console.log(
        `[sandbox] 容器参数版本不匹配（${labels['codify.ide.version'] || '未知'} < ${IMAGE_VERSION}），重建 ${containerName(ns)}`,
      );
      await dockerRequest('DELETE', `/containers/${container.Id}?force=1`);
      container = null;
      status = 'created';
    }
  }
  if (!container) {
    const id = await createContainer(ns);
    container = { Id: id };
    status = 'created';
    console.log(`[sandbox] 创建容器 ${containerName(ns)}（${id.slice(0, 12)}）`);
  }
  const info = await dockerRequest('GET', `/containers/${container.Id}/json`);
  if (!info.body.State.Running) {
    await startContainer(container.Id);
    status = 'started';
  }
  await waitReady(ns, READY_TIMEOUT_MS);
  st.running = true;
  st.version = IMAGE_VERSION;
  st.lastTouch = Date.now();
  console.log(`[sandbox] 会话就绪 ${ns}（${status}），当前运行 ${runningSessions().length}/${MAX_RUNNING}`);
  return { namespace: ns, address: internalAddress(ns), status };
}

let runtimeDiscovered = false;
async function discoverRuntimeIfNeeded() {
  if (runtimeDiscovered) return;
  await discoverRuntime();
  runtimeDiscovered = true;
}

async function ensureSession(ns) {
  const st = sessionOf(ns);
  if (st.starting) {
    await st.starting;
    return { namespace: ns, address: internalAddress(ns), status: 'reused' };
  }
  st.starting = doEnsure(ns);
  try {
    return await st.starting;
  } finally {
    st.starting = null;
  }
}

async function touchSession(ns) {
  const st = sessionOf(ns);
  st.lastTouch = Date.now();
  if (!st.running) {
    const c = await findContainer(ns);
    if (c && c.State === 'running') {
      st.running = true;
      st.version = (c.Labels && c.Labels['codify.ide.version']) || '0';
    }
  }
  return { namespace: ns, running: st.running };
}

async function releaseSession(ns) {
  const st = sessionOf(ns);
  st.lastTouch = Date.now();
  const c = await findContainer(ns);
  if (c) await stopContainer(c.Id, '工作台释放');
  st.running = false;
  return { namespace: ns, running: false };
}

/** 定期回收闲置容器。 */
async function reapIdle() {
  const now = Date.now();
  for (const [ns, st] of runningSessions()) {
    if (now - st.lastTouch < IDLE_MS) continue;
    const c = await findContainer(ns).catch(() => null);
    if (c) await stopContainer(c.Id, `闲置 ${Math.round(IDLE_MS / 60000)} 分钟自动回收`);
    st.running = false;
  }
}

/** 启动对账：接管上一次进程遗留的 code-server 容器（给予一个闲置周期的宽限）。 */
async function adoptOrphans() {
  try {
    const filters = encodeURIComponent(JSON.stringify({ label: ['codify.ide=code-server'] }));
    const { body } = await dockerRequest('GET', `/containers/json?all=1&filters=${filters}`);
    for (const c of body || []) {
      const ns = (c.Labels && c.Labels['codify.namespace']) || '';
      if (!NAMESPACE_RE.test(ns)) continue;
      const st = sessionOf(ns);
      st.running = c.State === 'running';
      st.version = (c.Labels && c.Labels['codify.ide.version']) || '0';
      st.lastTouch = Date.now();
    }
    console.log(`[sandbox] 接管历史容器 ${(body || []).length} 个`);
  } catch (e) {
    console.warn('[sandbox] 接管历史容器失败:', e.message);
  }
}

function stats() {
  return {
    idleMinutes: Math.round(IDLE_MS / 60000),
    maxRunning: MAX_RUNNING,
    image: IMAGE,
    running: runningSessions().map(([ns, st]) => ({
      namespace: ns,
      idleSeconds: Math.round((Date.now() - st.lastTouch) / 1000),
    })),
  };
}

// ============================ HTTP 服务 ============================
function json(res, status, body) {
  const payload = JSON.stringify(body);
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': Buffer.byteLength(payload),
  });
  res.end(payload);
}

function readBody(req) {
  return new Promise((resolve, reject) => {
    let data = '';
    req.setEncoding('utf8');
    req.on('data', (chunk) => {
      data += chunk;
      if (data.length > 1_000_000) {
        reject(new Error('请求体过大'));
        req.destroy();
      }
    });
    req.on('end', () => {
      if (!data) return resolve({});
      try {
        resolve(JSON.parse(data));
      } catch {
        reject(new Error('JSON 解析失败'));
      }
    });
    req.on('error', reject);
  });
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url, 'http://localhost');
  const path = url.pathname;

  if (path === '/healthz') {
    json(res, 200, { status: 'UP', ...stats() });
    return;
  }
  if (req.headers['x-sandbox-token'] !== INTERNAL_TOKEN) {
    json(res, 401, { message: '无效的内部令牌' });
    return;
  }

  try {
    if (req.method === 'POST' && path === '/sessions/ensure') {
      const body = await readBody(req);
      const ns = String(body.namespace || '');
      if (!NAMESPACE_RE.test(ns)) {
        json(res, 400, { message: '非法命名空间' });
        return;
      }
      json(res, 200, await ensureSession(ns));
      return;
    }

    const m = path.match(/^\/sessions\/([^/]+)\/(touch|release)$/);
    if (req.method === 'POST' && m) {
      const ns = decodeURIComponent(m[1]);
      if (!NAMESPACE_RE.test(ns)) {
        json(res, 400, { message: '非法命名空间' });
        return;
      }
      json(res, 200, m[2] === 'touch' ? await touchSession(ns) : await releaseSession(ns));
      return;
    }

    if (req.method === 'GET' && path === '/sessions') {
      json(res, 200, stats());
      return;
    }

    json(res, 404, { message: 'Not Found' });
  } catch (e) {
    console.error('[sandbox] 请求失败:', e.message);
    json(res, 500, { message: e.message });
  }
});

(async () => {
  await discoverRuntime();
  await adoptOrphans();
  // 预热在后台进行：不阻塞服务启动，ensure 时会复用同一个 Promise
  ensureImage().catch((e) => console.error('[sandbox] 镜像预热失败:', e.message));
  setInterval(() => {
    reapIdle().catch((e) => console.warn('[sandbox] 闲置回收异常:', e.message));
  }, REAPER_INTERVAL_MS);
  server.listen(PORT, '0.0.0.0', () => {
    console.log(
      `[sandbox] 监听 :${PORT} | 镜像=${IMAGE} | 闲置=${Math.round(IDLE_MS / 60000)}min | 并发上限=${MAX_RUNNING}`,
    );
  });
})();
