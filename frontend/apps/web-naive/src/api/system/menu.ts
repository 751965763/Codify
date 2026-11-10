import { requestClient } from '#/api/request';

/**
 * 菜单管理 API（V8 新增）。
 *
 * <p>请求客户端已配置 baseURL=/api、成功码 0、responseReturn:'data'，
 * 因此此处路径相对 /api，返回结果直接为业务 data。
 */

/** 菜单树节点 DTO */
export interface SysMenuDTO {
  id: number;
  /** 模块名称（仅 parentId=0 的模块节点） */
  moduleName?: string;
  /** 模块图标组件名（如 SettingOutlined，仅模块节点） */
  moduleIcon?: string;
  /** 菜单名称（仅 parentId>0 的菜单节点） */
  menuName?: string;
  /** 菜单路由路径（仅菜单节点） */
  menuPath?: string;
  /** 前端组件路径（相对 views/，如 'system/user/index'；模块节点为 'BasicLayout'） */
  component?: string;
  /** 父节点ID，0=根模块 */
  parentId: number;
  /** 排序号 */
  sort: number;
  /** 状态：1=启用，0=禁用 */
  status: number;
  createdAt?: string;
  updatedAt?: string;
  /** 子节点（菜单树） */
  children?: SysMenuDTO[];
}

/** 创建菜单/模块请求 */
export interface SysMenuCreateRequest {
  moduleName?: string;
  moduleIcon?: string;
  menuName?: string;
  menuPath?: string;
  /** 前端组件路径（仅菜单节点，如 'system/user/index'） */
  component?: string;
  /** 父节点ID：0=创建模块，>0=创建子菜单 */
  parentId: number;
  sort?: number;
  status?: number;
}

/** 更新菜单/模块请求（不支持修改 parentId） */
export interface SysMenuUpdateRequest {
  moduleName?: string;
  moduleIcon?: string;
  menuName?: string;
  menuPath?: string;
  /** 前端组件路径（仅菜单节点） */
  component?: string;
  sort?: number;
  status?: number;
}

/**
 * 获取菜单管理树（模块→菜单两级）。
 * GET /api/menu/admin
 */
export function getMenuTree() {
  return requestClient.get<SysMenuDTO[]>('/menu/admin');
}

/**
 * 创建模块或菜单。
 * POST /api/menu/admin
 */
export function createMenu(body: SysMenuCreateRequest) {
  return requestClient.post<SysMenuDTO>('/menu/admin', body);
}

/**
 * 更新模块或菜单。
 * PUT /api/menu/admin/{id}
 */
export function updateMenu(id: number | string, body: SysMenuUpdateRequest) {
  return requestClient.put<SysMenuDTO>(`/menu/admin/${id}`, body);
}

/**
 * 删除模块或菜单。
 * DELETE /api/menu/admin/{id}
 */
export function deleteMenu(id: number | string) {
  return requestClient.delete(`/menu/admin/${id}`);
}

export const menuAdminApi = {
  getMenuTree,
  createMenu,
  updateMenu,
  deleteMenu,
};
