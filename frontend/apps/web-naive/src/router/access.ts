import type {
  ComponentRecordType,
  GenerateMenuAndRoutesOptions,
  RouteRecordStringComponent,
} from '@vben/types';

import { generateAccessible } from '@vben/access';
import { preferences } from '@vben/preferences';

import { message } from '#/adapter/naive';
import { getAllMenusApi } from '#/api';
import { BasicLayout, IFrameView, TerminalBlankLayout } from '#/layouts';
import { $t } from '#/locales';

const forbiddenComponent = () => import('#/views/_core/fallback/forbidden.vue');

/**
 * 将路径转换为 PascalCase 路由名称。
 * e.g., '/system/user' → 'SystemUser', '/hosts/quick-command' → 'HostsQuickCommand'
 *
 * @param isModule 模块节点使用 Module 后缀避免与首个子菜单同名
 *                 （如 /hosts 模块和 /hosts 子菜单都会生成 "Hosts"）
 */
function generateRouteName(path: string, id?: number, isModule = false): string {
  const segments = path.split('/').filter(Boolean);
  if (segments.length === 0) {
    return `Menu_${id ?? Math.random().toString(36).slice(2)}`;
  }
  const baseName = segments
    .map((s) => s.charAt(0).toUpperCase() + s.slice(1).replace(/-/g, ''))
    .join('');
  // 模块节点添加 Module 后缀，避免与同名子菜单冲突
  // 例如 /hosts 模块 → "HostsModule"，/hosts 子菜单 → "Hosts"
  return isModule ? `${baseName}Module` : baseName;
}

/**
 * 判断菜单项是否为终端管理
 */
function isTerminalManageMenu(displayName: string, path: string, child?: any): boolean {
  const name = displayName || child?.name || child?.menuName || '';
  const menuPath = path || child?.menuPath || child?.path || '';
  return name.includes('终端') || menuPath.includes('terminal');
}

/**
 * 构建全屏终端路由（新窗口打开，无 BasicLayout 包裹）。
 * - 外层使用 TerminalBlankLayout（100vw/100vh 空白布局）
 * - 内层子路由为终端管理页面组件
 * - 路由路径保持与数据库菜单一致（如 /terminal-manage），
 *   确保 useNavigation 的 routeMetaMap 能正确匹配并触发 openInNewWindow
 */
function buildTerminalFullscreenRoute(
  meta: RouteRecordStringComponent['meta'],
  pageComponent: string,
  routePath: string,
): RouteRecordStringComponent {
  return {
    name: 'TerminalFullscreen',
    path: routePath,
    component: 'TerminalBlankLayout',
    meta: {
      ...meta,
      openInNewWindow: true,
      noBasicLayout: true,
      hideInMenu: false,
      keepAlive: true,
    },
    children: [
      {
        name: 'TerminalFullscreenIndex',
        path: '',
        component: pageComponent,
        meta: {
          title: meta?.title || '终端管理',
          hideInMenu: true,
          keepAlive: true,
        },
      },
    ],
  } as RouteRecordStringComponent;
}

/**
 * 将后端 MenuNode 数据转换为 Vben backend 模式所需的 RouteRecordStringComponent 格式。
 *
 * 关键转换：
 * 1. 模块节点：从第一个子菜单路径推导模块路径（如 /system），component='BasicLayout'
 * 2. 菜单子节点：使用相对路径（如 'user'），component=视图组件路径
 * 3. 单子菜单模块：合并为独立路由（避免冗余层级）
 * 4. 路由名称：从路径生成 PascalCase 唯一标识符
 * 5. 终端管理特殊处理：在新窗口打开全屏终端布局（保持原菜单路径如 /terminal-manage）
 */
function transformMenuNodes(
  nodes: any[],
): RouteRecordStringComponent[] {
  if (!nodes || !Array.isArray(nodes)) {
    return [];
  }

  // 收集需要提取到顶级的终端管理菜单
  const extraTopLevelRoutes: RouteRecordStringComponent[] = [];

  const routes = nodes.map((node) => {
    const isModule = node.isModule === true;
    const rawChildren = Array.isArray(node.children) ? node.children : [];
    const displayName: string =
      node.name || node.moduleName || node.menuName || '';
    const order: number = node.order ?? node.sort ?? 0;
    const icon: string | undefined = isModule
      ? node.moduleIcon || node.icon
      : node.icon;

    // ---- 模块节点（有子菜单）----
    if (isModule && rawChildren.length > 0) {
      // 从第一个子菜单路径推导模块路径（排除终端管理子菜单）
      const nonTerminalChildren = rawChildren.filter(
        (child: any) => !isTerminalManageMenu('', '', child),
      );
      const firstNonTerminalChild = nonTerminalChildren[0] || rawChildren[0];
      const firstChildPath: string =
        firstNonTerminalChild?.menuPath || firstNonTerminalChild?.path || '';
      const pathSegments = firstChildPath.split('/').filter(Boolean);
      const modulePath: string =
        pathSegments.length > 0 ? `/${pathSegments[0]}` : '/';

      // 转换子菜单为相对路径，同时提取终端管理子菜单到顶级
      const transformedChildren: RouteRecordStringComponent[] = [];
      rawChildren.forEach((child: any) => {
        const childPath: string = child.menuPath || child.path || '';
        const childDisplayName: string = child.name || child.menuName || '';
        const childSegments = childPath.split('/').filter(Boolean);

        // 终端管理子菜单特殊处理：提取为顶级路由，在新窗口打开全屏版
        if (isTerminalManageMenu(childDisplayName, childPath, child)) {
          extraTopLevelRoutes.push(
            buildTerminalFullscreenRoute(
              {
                title: childDisplayName,
                icon: child.icon,
                order: child.order ?? child.sort ?? 0,
              },
              child.component || '',
              childPath,
            ),
          );
          return;
        }

        // 相对路径 = 模块路径之后的段（如 'user' from '/system/user'）。
        // 注意：模块下可能存在与模块前缀不同名的单段菜单（如教学管理下的
        // /help-requests），此时 slice(1) 会得到空串，导致该菜单被注册成
        // 模块首页（与「我的课程」内容相同）甚至 404，这里改为保留绝对路径。
        const relativePath: string =
          childSegments[0] === pathSegments[0]
            ? childSegments.slice(1).join('/')
            : `/${childSegments.join('/')}`;

        transformedChildren.push({
          name: generateRouteName(childPath, child.id),
          path: relativePath,
          component: child.component || '',
          meta: {
            title: childDisplayName,
            icon: child.icon,
            order: child.order ?? child.sort ?? 0,
            hideInMenu: child.hideInMenu ?? false,
            keepAlive: true,
          },
        });
      });

      // 如果所有子菜单都被提取了（只有终端管理），模块本身作为普通路由处理
      if (transformedChildren.length === 0) {
        return null as unknown as RouteRecordStringComponent;
      }

      // 单子菜单且为索引路由 → 合并为独立路由
      if (
        transformedChildren.length === 1 &&
        transformedChildren[0]!.path === ''
      ) {
        const child = transformedChildren[0]!;
        return {
          name: generateRouteName(modulePath, node.id),
          path: modulePath,
          component: child.component,
          meta: {
            title: displayName,
            icon,
            order,
            hideInMenu: false,
            keepAlive: true,
          },
        };
      }

      // 多子菜单 → 保持父子结构
      return {
        name: generateRouteName(modulePath, node.id, true),
        path: modulePath,
        component: 'BasicLayout',
        redirect: firstChildPath !== modulePath ? firstChildPath : undefined,
        meta: {
          title: displayName,
          icon,
          order,
        },
        children: transformedChildren,
      };
    }

    // ---- 独立菜单节点（非模块）----
    const path: string = node.menuPath || node.path || '/';

    // 终端管理独立节点特殊处理：改为在新窗口打开全屏版
    if (isTerminalManageMenu(displayName, path)) {
      extraTopLevelRoutes.push(
        buildTerminalFullscreenRoute(
          {
            title: displayName,
            icon,
            order,
            hideInMenu: node.hideInMenu ?? false,
          },
          node.component || '',
          path,
        ),
      );
      return null as unknown as RouteRecordStringComponent;
    }

    return {
      name: generateRouteName(path, node.id),
      path,
      component: node.component || '',
      meta: {
        title: displayName,
        icon,
        order,
        hideInMenu: node.hideInMenu ?? false,
        keepAlive: true,
      },
    };
  });

  // 过滤掉 null 条目，添加提取出的顶级路由
  const validRoutes = routes.filter(Boolean);
  return [...validRoutes, ...extraTopLevelRoutes];
}

async function generateAccess(options: GenerateMenuAndRoutesOptions) {
  const pageMap: ComponentRecordType = import.meta.glob('../views/**/*.vue');

  const layoutMap: ComponentRecordType = {
    BasicLayout,
    IFrameView,
    TerminalBlankLayout,
  };

  const result = await generateAccessible(preferences.app.accessMode, {
    ...options,
    fetchMenuListAsync: async () => {
      message.loading(`${$t('common.loadingMenu')}...`, {
        duration: 1.5,
      });
      const rawMenus = await getAllMenusApi();
      return transformMenuNodes(rawMenus as any[]);
    },
    forbiddenComponent,
    layoutMap,
    pageMap,
  });

  // backend 模式下 generateRoutesByBackend 不会注册 options.routes 中的静态路由，
  // 需要手动将 /exercise/:questionId、/dashboard/workspace 等详情页/静态路由注册到 router。
  if (preferences.app.accessMode === 'backend' && options.routes?.length) {
    const router = options.router;
    const root = router.getRoutes().find((item) => item.path === '/');
    const existingNames = new Set(
      router.getRoutes().map((r) => r.name).filter(Boolean),
    );

    for (const route of options.routes) {
      if (existingNames.has(route.name)) continue; // 跳过已存在的同名路由
      if (root && !route.meta?.noBasicLayout) {
        // 有子路由的（如 /dashboard）直接将子路由挂到 root 下，避免多层 Layout
        if (route.children && route.children.length > 0) {
          root.children?.push(...route.children);
        } else {
          root.children?.push(route);
        }
      } else {
        router.addRoute(route);
      }
    }

    // 重新注册 root 以使新增子路由生效
    if (root?.name) {
      router.removeRoute(root.name);
      router.addRoute(root);
    }

    // 合并到 accessibleRoutes 以支持 keep-alive
    result.accessibleRoutes.push(...options.routes);
  }

  return result;
}

export { generateAccess };
