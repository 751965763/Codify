package io.github.kevin.codify.web.dto.req;

import lombok.Getter;
import lombok.Setter;

/**
 * V15 远程文件管理：写操作通用请求体。
 *
 * <p>各操作复用方式：
 * <ul>
 *   <li>mkdir：{@code path} = 父目录绝对路径，{@code name} = 新文件夹名；</li>
 *   <li>rename：{@code path} = 待重命名的条目绝对路径，{@code name} = 新名字；</li>
 *   <li>delete：{@code path} = 待删除条目绝对路径，{@code name} 不用；{@code isDir} 可选，
 *       不传时由 Service 用 {@code ch.stat} 自行判断是目录 / 文件 / 符号链接。</li>
 * </ul>
 */
@Getter
@Setter
public class FileOperationRequest {

    /** 目标主机 ID（必须属于当前登录用户且处于启用状态） */
    private Long hostId;

    /** 远端绝对路径 */
    private String path;

    /** mkdir 的新文件夹名 / rename 的新名字；delete 时可为空 */
    private String name;

    /** delete 时可选：true 表示目录；不传或 false 时由 Service 用 SFTP stat 自动判断 */
    private Boolean isDir;
}
