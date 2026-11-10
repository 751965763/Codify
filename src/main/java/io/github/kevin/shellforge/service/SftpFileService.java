package io.github.kevin.shellforge.service;

import io.github.kevin.shellforge.web.dto.HostDTO;
import io.github.kevin.shellforge.web.vo.FileEntryVO;
import io.github.kevin.shellforge.web.vo.FileListVO;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

/**
 * V15 远程文件管理：通过 SSH/SFTP 浏览与操作已登记 Linux 主机上的文件。
 *
 * <p>安全口径：所有操作先校验主机归属（仅当前登录用户可见且启用的主机）；
 * 读操作（list/download）仅做路径规范化防穿越，可浏览系统目录；
 * 写操作（mkdir/rename/upload/delete）额外受 {@code writable-roots} 路径沙箱约束。
 */
public interface SftpFileService {

    /** 当前登录用户可见且启用的主机（不含任何凭据字段）。 */
    List<HostDTO> visibleHosts();

    /** 列出远端目录，内存分页与排序（目录恒在最前）。 */
    FileListVO list(Long hostId, String path, long page, long size, String sortBy, String sortOrder);

    /** 新建文件夹。 */
    FileEntryVO mkdir(Long hostId, String path, String name);

    /** 重命名文件 / 目录。 */
    FileEntryVO rename(Long hostId, String path, String newName);

    /** 删除文件 / 目录（目录递归删除，符号链接按文件 rm 绝不跟随）。 */
    void delete(Long hostId, String path, boolean isDir);

    /** 上传文件。 */
    FileEntryVO upload(Long hostId, String path, MultipartFile file);

    /** 下载：返回文件名 + 字节内容，由 Controller 负责写 {@code HttpServletResponse}；Service 不依赖 web 响应层。 */
    FileDownload download(Long hostId, String path);

    /** 下载结果值对象（Service 层自包含，避免反向依赖 web 层）。 */
    record FileDownload(String filename, byte[] content, String contentType) {
    }
}
