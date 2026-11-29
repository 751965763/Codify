package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;

import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;
import com.jcraft.jsch.SftpATTRS;
import com.jcraft.jsch.SftpException;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.common.FileManagerPathUtils;
import io.github.kevin.codify.config.FileManagerProperties;
import io.github.kevin.codify.entity.Host;
import io.github.kevin.codify.service.HostService;
import io.github.kevin.codify.service.SftpFileService;
import io.github.kevin.codify.service.internal.HostServiceInternal;
import io.github.kevin.codify.service.internal.HostServiceInternal.Connection;
import io.github.kevin.codify.ssh.DatabaseHostKeyRepository;
import io.github.kevin.codify.ssh.SshHostKeyErrors;
import io.github.kevin.codify.web.dto.resp.HostDTO;
import io.github.kevin.codify.web.vo.FileEntryVO;
import io.github.kevin.codify.web.vo.FileListVO;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * V15 远程文件管理 Service 实现。
 *
 * <p>连接范式与 {@code SshSessionManager} 保持一致：JSch → Session（StrictHostKeyChecking /
 * PreferredAuthentications）→ ChannelSftp；每次操作独立建连、finally 中显式断开。
 *
 * <p>权限 / 路径沙箱口径：
 * <ul>
 *   <li>每次操作先 {@link #assertHostVisible(Long)} 校验主机必须属于当前登录用户且启用
 *       （文件操作仅允许机主，考试共享主机不得绕过该限制；建连时再次校验考试范围）；</li>
 *   <li>读操作（list/download）只 {@code normalize} 防穿越，可浏览系统目录查看配置；</li>
 *   <li>写操作（mkdir/rename/upload/delete）额外 {@link #requireWritable(String)}，
 *       要求目标落在 {@code writable-roots} 下，并对已存在父目录做 realpath 防 symlink 逃逸。</li>
 * </ul>
 */
@Slf4j
@Service
public class SftpFileServiceImpl implements SftpFileService {

    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private final HostService hostService;
    private final HostServiceInternal hostServiceInternal;
    private final FileManagerProperties props;
    private final String strictHostKeyChecking;
    private final DatabaseHostKeyRepository hostKeyRepository;

    /**
     * 显式构造器：{@code @Value} 需标注在构造器参数上（与 {@code SshSessionManager} 写法一致）。
     * 故此处不使用 {@code @RequiredArgsConstructor}——Lombok 生成的构造器无法携带参数级 {@code @Value}。
     */
    public SftpFileServiceImpl(
            HostService hostService,
            HostServiceInternal hostServiceInternal,
            FileManagerProperties props,
            DatabaseHostKeyRepository hostKeyRepository,
            @Value("${codify.ssh.strict-host-key-checking:yes}") String strictHostKeyChecking) {
        this.hostService = hostService;
        this.hostServiceInternal = hostServiceInternal;
        this.props = props;
        this.hostKeyRepository = hostKeyRepository;
        this.strictHostKeyChecking = strictHostKeyChecking;
    }

    /** SFTP 回调，允许抛出 SFTP / IO 异常，由 {@link #withSftp} 统一转成 {@link BusinessException}。 */
    @FunctionalInterface
    private interface SftpCallback<T> {
        T apply(ChannelSftp ch) throws SftpException, IOException;
    }

    @Override
    public List<HostDTO> visibleHosts() {
        // HostService.list(null) 已按当前登录用户过滤；此处再过滤掉停用主机
        return hostService.list(null).stream()
                .filter(h -> h.isEnabled())
                .toList();
    }

    @Override
    public FileListVO list(Long hostId, String path, long page, long size, String sortBy, String sortOrder) {
        // 读操作权限口径：只做规范化防穿越，不限制 writable-roots，便于浏览系统目录
        final String dir = FileManagerPathUtils.normalize(path);
        final String by = (sortBy == null || sortBy.isBlank()) ? "name" : sortBy;
        final String order = (sortOrder == null || sortOrder.isBlank()) ? "asc" : sortOrder;

        List<FileEntryVO> all = withSftp(hostId, ch -> {
            List<FileEntryVO> entries = new ArrayList<>();
            for (Object o : ch.ls(dir)) {
                ChannelSftp.LsEntry e = (ChannelSftp.LsEntry) o;
                String name = e.getFilename();
                if (".".equals(name) || "..".equals(name)) {
                    continue;
                }
                entries.add(toEntry(dir, name, e.getAttrs()));
            }
            // 排序：目录恒在最前（不受 desc 影响）；同组内按 sortBy + sortOrder 比较
            boolean desc = "desc".equalsIgnoreCase(order);
            entries.sort((a, b) -> {
                int da = "DIR".equals(a.getType()) ? 0 : 1;
                int db = "DIR".equals(b.getType()) ? 0 : 1;
                if (da != db) {
                    return Integer.compare(da, db);
                }
                int r;
                switch (by) {
                    case "size":
                        r = Long.compare(a.getSize(), b.getSize());
                        break;
                    case "type":
                        r = nullSafe(a.getType()).compareTo(nullSafe(b.getType()));
                        break;
                    case "lastModified":
                        r = nullSafe(a.getLastModified()).compareTo(nullSafe(b.getLastModified()));
                        break;
                    default:
                        r = String.CASE_INSENSITIVE_ORDER.compare(
                                nullSafe(a.getName()), nullSafe(b.getName()));
                        break;
                }
                return desc ? -r : r;
            });
            return entries;
        });

        // 内存分页：size 钳制 1..100，page 从 1 开始，越界返回空列表
        long pageSize = Math.max(1, Math.min(size, 100));
        long current = Math.max(1, page);
        long total = all.size();
        long from = (current - 1) * pageSize;
        List<FileEntryVO> records;
        if (from < 0 || from >= total) {
            records = List.of();
        } else {
            int start = (int) from;
            int end = (int) Math.min(total, from + pageSize);
            records = new ArrayList<>(all.subList(start, end));
        }

        FileListVO vo = new FileListVO();
        vo.setRecords(records);
        vo.setTotal(total);
        vo.setCurrent(current);
        vo.setSize(pageSize);
        return vo;
    }

    @Override
    public FileEntryVO mkdir(Long hostId, String path, String name) {
        final String dir = FileManagerPathUtils.normalize(path);
        final String newName = FileManagerPathUtils.validateName(name);
        final String target = FileManagerPathUtils.join(dir, newName);
        requireWritable(target); // 写操作路径沙箱
        return withSftp(hostId, ch -> {
            assertNoSymlinkEscape(ch, target);
            ch.mkdir(target);
            return toEntry(dir, newName, ch.stat(target));
        });
    }

    @Override
    public FileEntryVO rename(Long hostId, String path, String newName) {
        final String src = FileManagerPathUtils.normalize(path);
        requireWritable(src);
        final String name = FileManagerPathUtils.validateName(newName);
        final String parent = parentOf(src);
        final String dst = FileManagerPathUtils.join(parent, name);
        requireWritable(dst);
        return withSftp(hostId, ch -> {
            assertNoSymlinkEscape(ch, src);
            // 目标已存在则拒绝；stat 抛 SftpException 视为不存在
            try {
                ch.stat(dst);
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "目标名称已存在");
            } catch (SftpException ignored) {
                // 不存在，允许重命名
            }
            ch.rename(src, dst);
            return toEntry(parent, name, ch.stat(dst));
        });
    }

    @Override
    public void delete(Long hostId, String path, boolean isDir) {
        final String target = FileManagerPathUtils.normalize(path);
        requireWritable(target);
        withSftp(hostId, ch -> {
            assertNoSymlinkEscape(ch, target);
            // 必须用 lstat（不跟随符号链接）：stat 会跟随链接，把「指向目录的链接」
            // 误判成目录，进而递归删除链接目标里的真实文件。
            SftpATTRS attrs = ch.lstat(target);
            // 以远端真实属性为准；isDir 仅作调用方提示，前端不传时也能正确删除目录
            boolean directory = (isDir || attrs.isDir()) && !attrs.isLink();
            if (directory) {
                deleteRecursively(ch, target, 0, new int[1]);
            } else {
                // 文件与符号链接一律 rm，绝不跟随
                ch.rm(target);
            }
            return null;
        });
    }

    @Override
    public FileEntryVO upload(Long hostId, String path, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "上传文件不能为空");
        }
        if (file.getSize() > props.getMaxUploadSize()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "文件过大，无法上传");
        }
        if (file.getSize() > Integer.MAX_VALUE) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "文件过大，无法上传");
        }
        final String dir = FileManagerPathUtils.normalize(path);

        String original = file.getOriginalFilename();
        if (original == null || original.isBlank()) {
            original = "upload-" + UUID.randomUUID();
        }
        // 浏览器可能带客户端路径，取最后一段（兼容 / 与 \ 分隔）
        int slash = Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\'));
        String rawName = slash >= 0 ? original.substring(slash + 1) : original;
        final String filename = FileManagerPathUtils.validateName(rawName);
        final String target = FileManagerPathUtils.join(dir, filename);
        requireWritable(target);

        return withSftp(hostId, ch -> {
            assertNoSymlinkEscape(ch, target);
            try (InputStream in = file.getInputStream()) {
                // 直接写绝对路径，避免 cd 改变连接状态
                ch.put(in, target);
            }
            return toEntry(dir, filename, ch.stat(target));
        });
    }

    @Override
    public SftpFileService.FileDownload download(Long hostId, String path) {
        // 读操作权限口径：只做规范化防穿越，不做 writable-roots 限制
        final String target = FileManagerPathUtils.normalize(path);
        return withSftp(hostId, ch -> {
            SftpATTRS attrs = ch.stat(target);
            if (attrs.isDir()) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "不能下载目录");
            }
            if (attrs.getSize() > props.getMaxDownloadSize()) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "文件过大，无法下载");
            }
            byte[] content;
            try (InputStream in = ch.get(target)) {
                content = in.readAllBytes();
            }
            return new SftpFileService.FileDownload(
                    filenameOf(target), content, "application/octet-stream");
        });
    }

    // ==================== 私有方法 ====================

    /**
     * 建立 SFTP 连接并执行回调，统一异常转换与资源清理。
     *
     * <p>catch 顺序：{@link BusinessException} 必须置于最前，避免 requireWritable 等业务异常被吞掉。
     */
    private <T> T withSftp(Long hostId, SftpCallback<T> cb) {
        // 文件操作仅允许机主访问；考试共享主机不得通过 SFTP 绕过该限制。
        assertHostVisible(hostId);
        Connection host = hostServiceInternal.loadDecrypted(StpUtil.getLoginIdAsLong(), hostId);

        Session session = null;
        ChannelSftp ch = null;
        try {
            JSch jsch = new JSch();
            jsch.setHostKeyRepository(hostKeyRepository);
            session = jsch.getSession(host.username(), host.ip(), host.port());
            if ("KEY".equals(host.authType())) {
                byte[] keyBytes = host.privateKey() == null
                        ? new byte[0]
                        : host.privateKey().getBytes(StandardCharsets.UTF_8);
                byte[] passBytes = host.passphrase() == null
                        ? null
                        : host.passphrase().getBytes(StandardCharsets.UTF_8);
                jsch.addIdentity("codify-key", keyBytes, null, passBytes);
            } else {
                session.setPassword(host.password());
            }
            session.setConfig("StrictHostKeyChecking", strictHostKeyChecking);
            session.setConfig("PreferredAuthentications", "publickey,password");
            session.connect(props.getConnectTimeout());
            ch = (ChannelSftp) session.openChannel("sftp");
            ch.connect(props.getChannelTimeout());
            log.debug("SFTP 已连接 {}@{}:{} hostId={}",
                    host.username(), host.ip(), host.port(), hostId);
            return cb.apply(ch);
        } catch (BusinessException e) {
            throw e;
        } catch (SftpException e) {
            throw new BusinessException(ApiCode.INTERNAL, "SFTP 操作失败: " + e.getMessage());
        } catch (JSchException e) {
            throw SshHostKeyErrors.fromJSch(e, session, host.ip(), host.port());
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "文件读写失败: " + e.getMessage());
        } finally {
            if (ch != null) {
                try {
                    ch.disconnect();
                } catch (Exception ignored) {
                    // 忽略断开异常
                }
            }
            if (session != null) {
                try {
                    session.disconnect();
                } catch (Exception ignored) {
                    // 忽略断开异常
                }
            }
        }
    }

    /** 主机归属校验：必须出现在当前登录用户可见列表且处于启用状态。 */
    private void assertHostVisible(Long hostId) {
        if (hostId == null) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权访问该主机或主机已停用");
        }
        boolean visible = hostService.list(null).stream()
                .anyMatch(h -> hostId.equals(h.getId()) && h.isEnabled());
        if (!visible) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权访问该主机或主机已停用");
        }
    }

    /** 写操作路径沙箱：目标必须落在 writable-roots 下；读操作不调用本方法。 */
    private void requireWritable(String normalizedPath) {
        if (!FileManagerPathUtils.isUnder(normalizedPath, props.getWritableRoots())) {
            throw new BusinessException(ApiCode.FORBIDDEN,
                    "该路径禁止写操作，仅允许在 " + props.getWritableRoots() + " 下操作");
        }
    }

    /**
     * 可选增强：对已存在父目录调用 realpath 解析符号链接并再次 isUnder 检查，防 symlink 逃逸。
     * 父目录为根或 root 的祖先（isUnder=false）时跳过：此时目标本身已通过 requireWritable 校验。
     */
    private void assertNoSymlinkEscape(ChannelSftp ch, String normalizedPath) throws SftpException {
        String parent = parentOf(normalizedPath);
        if (!FileManagerPathUtils.isUnder(parent, props.getWritableRoots())) {
            return;
        }
        String real;
        try {
            real = ch.realpath(parent);
        } catch (SftpException e) {
            return; // 父目录不存在，交给后续 SFTP 操作自身报错
        }
        if (!FileManagerPathUtils.isUnder(
                FileManagerPathUtils.normalize(real), props.getWritableRoots())) {
            throw new BusinessException(ApiCode.FORBIDDEN,
                    "该路径禁止写操作，仅允许在 " + props.getWritableRoots() + " 下操作");
        }
    }

    /** 递归删除目录：深度 / 条目数受配置上限约束；符号链接按文件 rm，绝不跟随。 */
    private void deleteRecursively(ChannelSftp ch, String dir, int depth, int[] counter)
            throws SftpException {
        if (depth > props.getMaxDeleteDepth()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "目录层级过深，无法删除");
        }
        for (Object o : ch.ls(dir)) {
            ChannelSftp.LsEntry e = (ChannelSftp.LsEntry) o;
            String name = e.getFilename();
            if (".".equals(name) || "..".equals(name)) {
                continue;
            }
            counter[0]++;
            if (counter[0] > props.getMaxDeleteEntries()) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "目录内容过多，请先清理后再删除");
            }
            String child = concatPath(dir, name);
            // 用 ls 返回的（lstat 语义）属性判断，符号链接按文件 rm，绝不跟随
            SftpATTRS attrs = e.getAttrs();
            if (attrs.isDir() && !attrs.isLink()) {
                deleteRecursively(ch, child, depth + 1, counter);
            } else {
                ch.rm(child);
            }
        }
        ch.rmdir(dir);
    }

    /** 把 SFTP 条目转成 VO。name 来自服务端目录项（可信），path 直接拼接，避免 validateName 拒绝 Linux 合法文件名。 */
    private static FileEntryVO toEntry(String parent, String name, SftpATTRS attrs) {
        FileEntryVO vo = new FileEntryVO();
        vo.setName(name);
        vo.setPath(concatPath(parent, name));
        vo.setType(attrs.isDir() ? "DIR" : (attrs.isLink() ? "LINK" : "FILE"));
        vo.setSize(attrs.getSize());
        vo.setPermissions(attrs.getPermissionsString());
        vo.setLastModified(formatTime(attrs.getMTime()));
        return vo;
    }

    /** Unix 秒（int，用 & 0xFFFFFFFFL 防符号扩展）转 Asia/Shanghai 时间字符串；失败返回空串。 */
    private static String formatTime(int mtime) {
        try {
            long seconds = mtime & 0xFFFFFFFFL;
            return Instant.ofEpochSecond(seconds).atZone(ZONE).toLocalDateTime().format(TIME_FORMATTER);
        } catch (Exception e) {
            return "";
        }
    }

    /** 直接拼子路径（父路径已规范化），不校验 name——用于浏览与递归删除中的服务端返回名称。 */
    private static String concatPath(String parent, String name) {
        return "/".equals(parent) ? "/" + name : parent + "/" + name;
    }

    /** 取规范化路径的父目录。 */
    private static String parentOf(String normalized) {
        int idx = normalized.lastIndexOf('/');
        return idx <= 0 ? "/" : normalized.substring(0, idx);
    }

    /** 取规范化路径最后一段作为文件名。 */
    private static String filenameOf(String normalized) {
        int idx = normalized.lastIndexOf('/');
        return idx >= 0 ? normalized.substring(idx + 1) : normalized;
    }

    private static String nullSafe(String s) {
        return s == null ? "" : s;
    }
}
