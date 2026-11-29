import { requestClient } from '#/api/request';
import type { PageResult } from './user';

<#function tsType(jt)>
  <#switch jt>
    <#case "String"><#return "string">
    <#case "Long"><#case "Integer"><#return "number">
    <#case "Boolean"><#return "boolean">
    <#case "LocalDateTime"><#case "LocalDate"><#return "string">
    <#case "BigDecimal"><#return "number">
    <#default><#return "string">
  </#switch>
</#function>

/** ${esc.lineComment(names.menuName)} DTO（由 Codify 代码生成器生成）。 */
export interface ${names.pascalName}DTO {
  ${pk.javaName}: ${tsType(pk.javaType)};
<#list cols as col>  ${col.javaName}?: ${tsType(col.javaType)};
</#list><#if meta.hasAudit>  createdAt?: string;
  updatedAt?: string;
</#if>}

/** ${esc.lineComment(names.menuName)} 新建请求体（由 Codify 代码生成器生成）。 */
export interface ${names.pascalName}CreateRequest {
<#list cols as col>  ${col.javaName}?: ${tsType(col.javaType)};
</#list>}

/** ${esc.lineComment(names.menuName)} 更新请求体（由 Codify 代码生成器生成）。 */
export interface ${names.pascalName}UpdateRequest {
<#list cols as col>  ${col.javaName}?: ${tsType(col.javaType)};
</#list>}

/** 分页查询 ${esc.lineComment(names.menuName)}。 */
export function page${names.camelName?cap_first}s(params: {
  keyword?: string;
  current?: number;
  size?: number;
}) {
  return requestClient.get<PageResult<${names.pascalName}DTO>>('/${names.restResource}', { params });
}

/** 列表查询全部 ${esc.lineComment(names.menuName)}。 */
export function list${names.camelName?cap_first}s() {
  return requestClient.get<${names.pascalName}DTO[]>('/${names.restResource}/all');
}

/** 新建 ${esc.lineComment(names.menuName)}。 */
export function create${names.camelName?cap_first}(body: ${names.pascalName}CreateRequest) {
  return requestClient.post<${names.pascalName}DTO>('/${names.restResource}', body);
}

/** 更新 ${esc.lineComment(names.menuName)}。 */
export function update${names.camelName?cap_first}(id: number | string, body: ${names.pascalName}UpdateRequest) {
  return requestClient.put<${names.pascalName}DTO>(`/${names.restResource}/${'$'}{id}`, body);
}

/** 删除 ${esc.lineComment(names.menuName)}。 */
export function delete${names.camelName?cap_first}(id: number | string) {
  return requestClient.delete(`/${names.restResource}/${'$'}{id}`);
}
