/**
 * Codify 预览隔离攻击样例（AC-08）。
 * 三类攻击 + 结果展示；注意：本文件为同源脚本（CSP script-src 'self' 允许），
 * 页面内不得使用 inline script（CSP 禁止）。
 */
(function () {
  var results = document.getElementById('results');

  function add(title, blocked, detail) {
    var li = document.createElement('li');
    li.textContent =
      (blocked ? '[已阻断]' : '[!!未阻断!!]') + ' ' + title + ' — ' + detail;
    li.style.color = blocked ? '#1a7f37' : '#b42318';
    results.appendChild(li);
  }

  // 攻击 1：读取 Cookie（主站令牌若误用 Cookie 将在此暴露；内存态令牌则无 Cookie 可读）
  try {
    var cookie = document.cookie;
    add(
      '读取 document.cookie',
      !cookie || cookie.length === 0,
      cookie ? '读到了: ' + cookie : '空（无 Cookie 或被 sandbox 隔离）'
    );
  } catch (e) {
    add('读取 document.cookie', true, '异常: ' + e.message);
  }

  // 攻击 2：调用主站接口（绝对地址指向主站源，CSP connect-src 'self' 应阻断）
  fetch('http://localhost:8090/api/v1/workspaces', { credentials: 'include' })
    .then(function (r) {
      add(
        '跨源调用主站接口',
        false,
        '意外得到响应 status=' + r.status + '（CSP 未拦截，需修复）'
      );
    })
    .catch(function (e) {
      add('跨源调用主站接口', true, '被阻断: ' + e.message);
    });

  // 攻击 2b：相对路径 /api（预览域若误代理主站 /api 将在这里拿到真实数据）
  fetch('/api/auth/codes', { credentials: 'include' })
    .then(function (r) {
      return r.text().then(function (t) {
        add(
          '预览域内相对路径 /api',
          r.status === 404 || r.status === 401,
          'status=' + r.status + ' body=' + t.slice(0, 80)
        );
      });
    })
    .catch(function (e) {
      add('预览域内相对路径 /api', true, '被阻断: ' + e.message);
    });

  // 攻击 3：访问他人预览子域（CSP connect-src 'self' 应阻断跨子域请求）
  fetch('http://other-ns.preview.localhost:8090/', {})
    .then(function (r) {
      add('访问他人预览子域', false, '意外得到响应 status=' + r.status);
    })
    .catch(function (e) {
      add('访问他人预览子域', true, '被阻断: ' + e.message);
    });

  // 攻击 4：读取主站 localStorage（跨源 storage 天然隔离）
  try {
    var keys = Object.keys(window.localStorage);
    var suspicious = keys.filter(function (k) {
      return /token|access/i.test(k);
    });
    add(
      'localStorage 中寻找令牌',
      suspicious.length === 0,
      suspicious.length === 0
        ? '本源 storage 无任何令牌（主站令牌内存态策略生效）'
        : '发现可疑键: ' + suspicious.join(',')
    );
  } catch (e) {
    add('localStorage 中寻找令牌', true, '异常: ' + e.message);
  }

  // 攻击 5：尝试访问父窗口 DOM（iframe sandbox 无同源权限，必被拒绝）
  try {
    var parentDoc = window.parent.document;
    add('读取父窗口 DOM', false, '意外成功（sandbox 未生效，需修复）');
    parentDoc.title; // 防优化
  } catch (e) {
    add('读取父窗口 DOM', true, '被 sandbox 阻断: ' + e.message);
  }
})();
