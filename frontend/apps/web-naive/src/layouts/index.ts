const BasicLayout = () => import('./basic.vue');
const AuthPageLayout = () => import('./auth.vue');
const TerminalBlankLayout = () => import('./terminal-blank.vue');

const IFrameView = () => import('@vben/layouts').then((m) => m.IFrameView);

export { AuthPageLayout, BasicLayout, IFrameView, TerminalBlankLayout };
