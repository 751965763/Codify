/**
 * Preload critical naive-ui components to force early CSS-in-JS injection.
 *
 * Without this, naive-ui injects CSS only when a component is first mounted,
 * which can cause unstyled buttons/tables on pages rendered after the first.
 *
 * 注意：使用 `import * as NaiveUI from 'naive-ui'`（命名空间导入）而非具名导入。
 * Rolldown 对 naive-ui 根入口多级 `export *` 转发下的具名导出（如 NOption、
 * NSegmented）静态推断严格，会报 MISSING_EXPORT；而命名空间导入不会被静态
 * 具名检查拦截，运行时仍能从合并的导出中取到全部组件，从而正确触发 CSS 注册。
 */
// @ts-nocheck
import * as NaiveUI from 'naive-ui';

// 引用关键组件以触发其模块副作用（CSS-in-JS 注册）
void NaiveUI.NButton;
void NaiveUI.NDataTable;
void NaiveUI.NInput;
void NaiveUI.NSelect;
void NaiveUI.NForm;
void NaiveUI.NFormItem;
void NaiveUI.NModal;
void NaiveUI.NTag;
void NaiveUI.NCard;
void NaiveUI.NIcon;
void NaiveUI.NSpin;
void NaiveUI.NEmpty;
void NaiveUI.NTooltip;
void NaiveUI.NSpace;
void NaiveUI.NPagination;
void NaiveUI.NDrawer;
void NaiveUI.NDrawerContent;
void NaiveUI.NSwitch;
void NaiveUI.NBadge;
void NaiveUI.NAlert;
void NaiveUI.NTree;
void NaiveUI.NTreeSelect;
void NaiveUI.NInputNumber;
void NaiveUI.NDivider;
void NaiveUI.NTabs;
void NaiveUI.NTabPane;
void NaiveUI.NUpload;
void NaiveUI.NPopconfirm;
void NaiveUI.NResult;
void NaiveUI.NDescriptions;
void NaiveUI.NDescriptionsItem;
