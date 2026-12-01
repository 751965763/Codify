package io.github.kevin.codify.workspace;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 课程模板（FR-02-01 首次进入工作区自动填充；FR-03-05 CDN 白名单锁定版本）。
 *
 * <p>模板文件在服务端以字符串生成，不依赖外部文件；CDN 版本与
 * deploy/config/cdn-allowlist.yml 保持一致（vue@3.5.13 / jquery@3.7.1）。
 * 模板内置 CDN 逐项回退注释，断外网环境可替换为校内镜像。
 */
public final class CourseTemplates {

    private CourseTemplates() {
    }

    /** 模板文件集：相对路径 -> 内容。 */
    public static Map<String, String> files(String templateType, String courseName) {
        return files(templateType, courseName, null);
    }

    public static Map<String, String> files(String templateType, String courseName, String cdnAllowlist) {
        String type = templateType == null ? "VUE" : templateType;
        // 课程名写入页面标题与首屏文案，避免不同课程进入工作区后看到完全相同的空白模板
        String displayName = (courseName == null || courseName.isBlank())
                ? "未命名课程" : courseName.trim();
        Map<String, String> files = switch (type) {
            case "JQUERY" -> jqueryTemplate(displayName);
            case "EMPTY" -> emptyTemplate(displayName);
            default -> vueTemplate(displayName);
        };
        files.put("cdn-loader.js", cdnLoader(type, cdnAllowlist));
        return files;
    }

    /**
     * 生成工作区依赖加载器。
     *
     * <p>Vue 课程优先加载 Codify 内置运行时（/__codify/vendor/vue.js，断外网/
     * 校园网屏蔽 CDN 时仍可预览），再按 jsdelivr → unpkg → cdnjs 回退，
     * 全部失败时页面降级提示（R-07）。
     */
    public static String cdnLoader(String templateType) {
        return cdnLoader(templateType, null);
    }

    public static String cdnLoader(String templateType, String cdnAllowlist) {
        String type = templateType == null ? "VUE" : templateType;
        List<String> urls = new java.util.ArrayList<>();
        if (!"JQUERY".equals(type) && !"EMPTY".equals(type)) {
            urls.add("/__codify/vendor/vue.js");
            // 导出到本机后从 file:// 打开时，平台地址不可用，改为优先加载 zip 内的
            // 相对路径运行时（导出接口会自动把 vendor/vue.global.prod.js 打进压缩包）
            urls.add("./vendor/vue.global.prod.js");
        }
        urls.addAll(PreviewCspPolicy.filterUrls(switch (type) {
            case "JQUERY" -> List.of(
                    "https://cdn.jsdelivr.net/npm/jquery@3.7.1/dist/jquery.min.js",
                    "https://unpkg.com/jquery@3.7.1/dist/jquery.min.js",
                    "https://cdnjs.cloudflare.com/ajax/libs/jquery/3.7.1/jquery.min.js");
            case "EMPTY" -> List.of();
            default -> List.of(
                    "https://cdn.jsdelivr.net/npm/vue@3.5.13/dist/vue.global.prod.js",
                    "https://unpkg.com/vue@3.5.13/dist/vue.global.prod.js",
                    "https://cdnjs.cloudflare.com/ajax/libs/vue/3.5.13/vue.global.prod.min.js");
        }, cdnAllowlist));
        urls.addAll(PreviewCspPolicy.customScriptUrls(cdnAllowlist));
        return cdnLoader(urls.stream().distinct().toList(), "app.js");
    }

    /** CDN 回退加载器：按序尝试白名单源，框架库就绪后再加载 app.js，全败时降级提示。 */
    private static String cdnLoader(List<String> urls, String appEntry) {
        String urlJson = urls.stream()
                .map(u -> "'" + u + "'")
                .collect(java.util.stream.Collectors.joining(",\n    ", "[\n    ", "\n  ]"));
        return """
                // Codify CDN 逐项回退加载器（deploy/config/cdn-allowlist.yml 白名单）
                (function () {
                  var urls = %s;
                  var appEntry = '%s';

                  function degrade() {
                    var app = document.getElementById('app') || document.body;
                    var tip = document.createElement('div');
                    tip.style.cssText = 'max-width:560px;margin:40px auto;padding:16px;'
                        + 'border:1px solid #f0b269;background:#fdf6ec;color:#8a6116;border-radius:8px;';
                    tip.innerHTML = '<b>课程依赖加载失败</b><br/>当前网络无法访问课程 CDN（jsdelivr / unpkg / cdnjs）。'
                        + '请检查网络，或联系教师切换校内镜像地址。你的代码不会丢失。';
                    app.appendChild(tip);
                  }

                  function loadApp() {
                    var app = document.createElement('script');
                    app.src = appEntry;
                    document.head.appendChild(app);
                  }

                  function tryLoad(i) {
                    if (i >= urls.length) {
                      degrade();
                      return;
                    }
                    var tag = document.createElement('script');
                    tag.src = urls[i];
                    tag.onload = loadApp;
                    tag.onerror = function () { tryLoad(i + 1); };
                    document.head.appendChild(tag);
                  }

                  tryLoad(0);
                })();
                """.formatted(urlJson, appEntry);
    }

    private static Map<String, String> vueTemplate(String courseName) {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("index.html", """
                <!DOCTYPE html>
                <html lang="zh-CN">
                <head>
                  <meta charset="UTF-8" />
                  <title>%s · Vue 3 实验项目</title>
                  <link rel="stylesheet" href="style.css" />
                </head>
                <body>
                  <div id="app">
                    <h1>{{ message }}</h1>
                    <button @click="count++">点击了 {{ count }} 次</button>
                  </div>
                  <!-- CDN 白名单锁定 vue@3.5.13（deploy/config/cdn-allowlist.yml）：
                       cdn-loader.js 按 jsdelivr → unpkg → cdnjs 逐项回退，
                       全部失败时页面内置降级提示（R-07 校内镜像/断外网预案） -->
                  <script src="cdn-loader.js" data-codify-app="app.js"></script>
                </body>
                </html>
                """.formatted(html(courseName)));
        files.put("app.js", """
                // Vue 3 入口：createApp 挂载 #app
                const { createApp, ref } = Vue;

                createApp({
                  setup() {
                    const message = ref('%s');
                    const count = ref(0);
                    return { message, count };
                  },
                }).mount('#app');
                """.formatted(js(courseName + " · Hello Codify（Vue 3）")));
        files.put("style.css", """
                body {
                  font-family: system-ui, -apple-system, sans-serif;
                  max-width: 720px;
                  margin: 48px auto;
                  padding: 0 16px;
                  color: #1f2328;
                }
                button {
                  padding: 6px 16px;
                  border-radius: 6px;
                  border: 1px solid #d0d7de;
                  background: #f6f8fa;
                  cursor: pointer;
                }
                button:hover { background: #eef1f4; }
                """);
        return files;
    }

    private static Map<String, String> jqueryTemplate(String courseName) {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("index.html", """
                <!DOCTYPE html>
                <html lang="zh-CN">
                <head>
                  <meta charset="UTF-8" />
                  <title>%s · jQuery 实验项目</title>
                  <link rel="stylesheet" href="style.css" />
                </head>
                <body>
                  <h1>%s · jQuery 待办清单</h1>
                  <input id="todo-input" placeholder="输入待办事项" />
                  <button id="todo-add">添加</button>
                  <ul id="todo-list"></ul>

                  <!-- CDN 白名单锁定 jquery@3.7.1：cdn-loader.js 逐项回退（R-07） -->
                  <script src="cdn-loader.js" data-codify-app="app.js"></script>
                </body>
                </html>
                """.formatted(html(courseName), html(courseName)));
        files.put("app.js", """
                // jQuery 入口：DOM 就绪后绑定事件
                $(function () {
                  function addTodo(text) {
                    if (!text) return;
                    $('#todo-list').append(
                      $('<li>').text(text).on('click', function () {
                        $(this).toggleClass('done');
                      })
                    );
                    $('#todo-input').val('');
                  }

                  $('#todo-add').on('click', function () {
                    addTodo($('#todo-input').val().trim());
                  });

                  $('#todo-input').on('keydown', function (e) {
                    if (e.key === 'Enter') addTodo($(this).val().trim());
                  });
                });
                """);
        files.put("style.css", """
                body {
                  font-family: system-ui, sans-serif;
                  max-width: 560px;
                  margin: 48px auto;
                  padding: 0 16px;
                  color: #1f2328;
                }
                #todo-list { padding-left: 0; list-style: none; }
                #todo-list li {
                  padding: 8px 12px;
                  margin: 6px 0;
                  border: 1px solid #d0d7de;
                  border-radius: 6px;
                  cursor: pointer;
                }
                #todo-list li.done {
                  text-decoration: line-through;
                  color: #8b949e;
                }
                """);
        return files;
    }

    private static Map<String, String> emptyTemplate(String courseName) {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("index.html", """
                <!DOCTYPE html>
                <html lang="zh-CN">
                <head>
                  <meta charset="UTF-8" />
                  <title>%s · 空白项目</title>
                  <link rel="stylesheet" href="style.css" />
                </head>
                <body>
                  <h1>%s · 空白项目</h1>
                  <script src="app.js"></script>
                </body>
                </html>
                """.formatted(html(courseName), html(courseName)));
        files.put("app.js", """
                console.log('Codify 空白项目已加载');
                """);
        files.put("style.css", """
                body {
                  font-family: system-ui, sans-serif;
                  margin: 48px auto;
                  max-width: 720px;
                  padding: 0 16px;
                }
                """);
        return files;
    }

    /**
     * 历史工作区回填：仅替换旧版默认文案中的占位标题/首屏文案，追加课程名。
     * 已由学生修改过的内容不会命中旧文案，因此不会被覆盖。
     */
    public static String personalizeLegacy(String fileName, String content, String courseName) {
        if (content == null) {
            return null;
        }
        String name = (courseName == null || courseName.isBlank())
                ? "未命名课程" : courseName.trim();
        if ("index.html".equals(fileName)) {
            String h = html(name);
            return content
                    .replace("<title>Vue 3 实验项目</title>",
                            "<title>" + h + " · Vue 3 实验项目</title>")
                    .replace("<title>jQuery 实验项目</title>",
                            "<title>" + h + " · jQuery 实验项目</title>")
                    .replace("<title>空白项目</title>",
                            "<title>" + h + " · 空白项目</title>")
                    .replace("<h1>jQuery 待办清单</h1>",
                            "<h1>" + h + " · jQuery 待办清单</h1>")
                    .replace("<h1>空白项目</h1>",
                            "<h1>" + h + " · 空白项目</h1>");
        }
        if ("app.js".equals(fileName)) {
            return content.replace("ref('Hello Codify（Vue 3）')",
                    "ref('" + js(name + " · Hello Codify（Vue 3）") + "')");
        }
        return content;
    }

    /** HTML 文本转义（课程名写入 title/h1）。 */
    private static String html(String text) {
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    /** JS 单引号字符串转义（课程名写入 app.js）。 */
    private static String js(String text) {
        return text.replace("\\", "\\\\")
                .replace("'", "\\'")
                .replace("\r", "")
                .replace("\n", "\\n");
    }
}
