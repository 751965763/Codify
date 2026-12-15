/**
 * Codify icon definitions using Iconify via @vben/icons.
 *
 * Maps commonly-used ant-design icon semantics to lucide icon names,
 * usable with naive-ui's NIcon wrapper.
 */
import { createIconifyIcon } from '@vben/icons';

export const AddIcon = createIconifyIcon('lucide:plus');
export const EditIcon = createIconifyIcon('lucide:pencil');
export const DeleteIcon = createIconifyIcon('lucide:trash-2');
export const SearchIcon = createIconifyIcon('lucide:search');
export const TerminalIcon = createIconifyIcon('lucide:terminal');
export const PlayCircleIcon = createIconifyIcon('lucide:play-circle');
export const CheckCircleIcon = createIconifyIcon('lucide:check-circle');
export const CloseCircleIcon = createIconifyIcon('lucide:x-circle');
export const EyeIcon = createIconifyIcon('lucide:eye');
export const BotIcon = createIconifyIcon('lucide:bot');
export const DownloadIcon = createIconifyIcon('lucide:download');
export const ExportIcon = createIconifyIcon('lucide:file-down');
export const ChevronLeftIcon = createIconifyIcon('lucide:chevron-left');
export const ChevronRightIcon = createIconifyIcon('lucide:chevron-right');
export const ChevronUpIcon = createIconifyIcon('lucide:chevron-up');
export const ChevronDownIcon = createIconifyIcon('lucide:chevron-down');
export const ImageIcon = createIconifyIcon('lucide:image');
export const StopIcon = createIconifyIcon('lucide:circle-stop');
export const SendIcon = createIconifyIcon('lucide:send');
export const LoadingIcon = createIconifyIcon('lucide:loader-2');
export const PlayIcon = createIconifyIcon('lucide:play');
export const WarningIcon = createIconifyIcon('lucide:triangle-alert');
export const RefreshIcon = createIconifyIcon('lucide:refresh-cw');
export const GridIcon = createIconifyIcon('lucide:layout-grid');
export const FolderIcon = createIconifyIcon('lucide:folder');
export const CodeIcon = createIconifyIcon('lucide:code');
export const MonitorIcon = createIconifyIcon('lucide:monitor');
export const UnlinkIcon = createIconifyIcon('lucide:unlink');
export const UsersIcon = createIconifyIcon('lucide:users');
export const UserIcon = createIconifyIcon('lucide:user');
export const ListIcon = createIconifyIcon('lucide:list');
export const MenuIcon = createIconifyIcon('lucide:menu');

// ---- V10.1: 别名 & 新增图标（替代 @ant-design/icons-vue） ----
// 已有别名
export const DesktopIcon = MonitorIcon;
export const AppstoreIcon = GridIcon;
export const PictureIcon = ImageIcon;
export const RobotIcon = BotIcon;
export const LoadingOutlinedIcon = LoadingIcon;
export const WarningOutlinedIcon = WarningIcon;  // ExclamationCircleOutlined → WarningIcon
export const ConsoleSqlIcon = TerminalIcon;
export const ApiIcon = createIconifyIcon('lucide:code-2');
export const DisconnectIcon = createIconifyIcon('lucide:unplug');
export const UngroupIcon = createIconifyIcon('lucide:ungroup');

// 状态
export const CheckCircleFilledIcon = CheckCircleIcon;
export const CloseCircleFilledIcon = CloseCircleIcon;

// 通用
export const LockIcon = createIconifyIcon('lucide:lock');
export const UnlockIcon = createIconifyIcon('lucide:unlock');
export const KeyIcon = createIconifyIcon('lucide:key');
export const CameraIcon = createIconifyIcon('lucide:camera');
export const SaveIcon = createIconifyIcon('lucide:save');
export const LinkIcon = createIconifyIcon('lucide:link');
export const SafetyIcon = createIconifyIcon('lucide:shield-check');
export const SecurityScanIcon = createIconifyIcon('lucide:shield');
export const SwitcherIcon = createIconifyIcon('lucide:columns');
export const SettingIcon = createIconifyIcon('lucide:settings');
export const ToolIcon = createIconifyIcon('lucide:wrench');
export const ControlIcon = createIconifyIcon('lucide:sliders-horizontal');
export const BuildIcon = createIconifyIcon('lucide:hammer');
export const ExperimentIcon = createIconifyIcon('lucide:flask-conical');
export const ClusterIcon = createIconifyIcon('lucide:network');

// 业务
export const BookIcon = createIconifyIcon('lucide:book-open');
export const TrophyIcon = createIconifyIcon('lucide:trophy');
export const StarIcon = createIconifyIcon('lucide:star');
export const FireIcon = createIconifyIcon('lucide:flame');
export const CrownIcon = createIconifyIcon('lucide:crown');
export const CompassIcon = createIconifyIcon('lucide:compass');
export const FlagIcon = createIconifyIcon('lucide:flag');
export const GiftIcon = createIconifyIcon('lucide:gift');
export const HeartIcon = createIconifyIcon('lucide:heart');
export const LikeIcon = createIconifyIcon('lucide:thumbs-up');
export const SmileIcon = createIconifyIcon('lucide:smile');
export const FrownIcon = createIconifyIcon('lucide:frown');
export const SkinIcon = createIconifyIcon('lucide:palette');
export const ReadIcon = createIconifyIcon('lucide:book-marked');

// Dashboard
export const DashboardIcon = createIconifyIcon('lucide:layout-dashboard');
export const HomeIcon = createIconifyIcon('lucide:home');
export const BarChartIcon = createIconifyIcon('lucide:bar-chart-3');
export const LineChartIcon = createIconifyIcon('lucide:line-chart');
export const PieChartIcon = createIconifyIcon('lucide:pie-chart');
export const TableIcon = createIconifyIcon('lucide:table');

// 设备
export const LaptopIcon = createIconifyIcon('lucide:laptop');
export const MobileIcon = createIconifyIcon('lucide:smartphone');

// 对象
export const CloudIcon = createIconifyIcon('lucide:cloud');
export const DatabaseIcon = createIconifyIcon('lucide:database');
export const FileIcon = createIconifyIcon('lucide:file');
export const TagIcon = createIconifyIcon('lucide:tag');
export const ShopIcon = createIconifyIcon('lucide:store');
export const WalletIcon = createIconifyIcon('lucide:wallet');
export const CarIcon = createIconifyIcon('lucide:car');
export const BankIcon = createIconifyIcon('lucide:landmark');
export const RocketIcon = createIconifyIcon('lucide:rocket');

// 通讯
export const MailIcon = createIconifyIcon('lucide:mail');
export const MessageIcon = createIconifyIcon('lucide:message-circle');
export const BellIcon = createIconifyIcon('lucide:bell');
export const NotificationIcon = createIconifyIcon('lucide:bell-dot');
export const CustomerServiceIcon = createIconifyIcon('lucide:headphones');
export const ProfileIcon = createIconifyIcon('lucide:user-circle');

// 其他
export const GlobalIcon = createIconifyIcon('lucide:globe');
export const ProjectIcon = createIconifyIcon('lucide:folder-kanban');
export const SolutionIcon = createIconifyIcon('lucide:lightbulb');
export const BulbIcon = createIconifyIcon('lucide:lightbulb');
export const WindowsIcon = createIconifyIcon('lucide:app-window');
export const CalendarIcon = createIconifyIcon('lucide:calendar');
export const ThunderboltIcon = createIconifyIcon('lucide:zap');
export const ZapIcon = createIconifyIcon('lucide:zap');
export const ExternalLinkIcon = createIconifyIcon('lucide:external-link');
export const LayoutIcon = createIconifyIcon('lucide:layout');
export const WifiIcon = createIconifyIcon('lucide:wifi');
export const VideoCameraIcon = createIconifyIcon('lucide:video');

// ---- V1.3.17：操作按钮图标化（tooltip 提示） ----
export const UploadIcon = createIconifyIcon('lucide:upload');
export const UserPlusIcon = createIconifyIcon('lucide:user-plus');
export const UserMinusIcon = createIconifyIcon('lucide:user-minus');
export const ArchiveIcon = createIconifyIcon('lucide:archive');
export const GitBranchIcon = createIconifyIcon('lucide:git-branch');
export const PaperclipIcon = createIconifyIcon('lucide:paperclip');
export const CompareIcon = createIconifyIcon('lucide:git-compare');
export const HistoryIcon = createIconifyIcon('lucide:history');
export const HelpIcon = createIconifyIcon('lucide:life-buoy');
export const CommandIcon = createIconifyIcon('lucide:command');
export const GraduationCapIcon = createIconifyIcon('lucide:graduation-cap');
