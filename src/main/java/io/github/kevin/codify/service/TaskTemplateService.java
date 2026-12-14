package io.github.kevin.codify.service;

import io.github.kevin.codify.web.dto.req.TaskTemplateFileSaveRequest;
import io.github.kevin.codify.web.dto.req.TaskTemplateUpdateRequest;
import io.github.kevin.codify.web.dto.resp.TaskTemplateAvailableDTO;
import io.github.kevin.codify.web.dto.resp.TaskTemplateDTO;
import io.github.kevin.codify.web.dto.resp.TaskTemplateFileContentDTO;
import io.github.kevin.codify.web.dto.resp.TaskTemplateFileDownloadDTO;
import io.github.kevin.codify.web.dto.resp.TaskTemplateQuestionOptionDTO;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

/**
 * 作业 / 上机题代码模板服务（一个对象一套）。
 *
 * <p>教师维护 ASSIGNMENT（作业）或 QUESTION（上机题）的默认代码文件；学生进入工作区时
 * 按需播种到 {@code assignments/a{id}/} 或 {@code practices/q{id}/} 子目录。
 * 模板更新不会下发到已存在的工作区子目录。
 */
public interface TaskTemplateService {

    /** 对象类型：作业。 */
    String OWNER_ASSIGNMENT = "ASSIGNMENT";
    /** 对象类型：上机题。 */
    String OWNER_QUESTION = "QUESTION";

    /** 播种文件：路径 + 字节；对象未配置或已停用模板时返回空列表。 */
    record SeedFile(String path, byte[] content) {
    }

    /** 模板详情（文件元数据，不含内容）。 */
    TaskTemplateDTO detail(String ownerType, Long ownerId);

    /** 设置入口文件与启用状态。 */
    void update(String ownerType, Long ownerId, TaskTemplateUpdateRequest request);

    /** 上传多个模板文件（平铺在模板根目录）。 */
    void uploadFiles(String ownerType, Long ownerId, List<MultipartFile> files, boolean overwrite);

    /** 导入 zip 包（保留目录结构，自动剥离唯一顶层目录）。 */
    void importArchive(String ownerType, Long ownerId, MultipartFile archive, boolean overwrite);

    /** 读取单个文件内容（二进制文件只回元数据，走下载接口）。 */
    TaskTemplateFileContentDTO readFile(String ownerType, Long ownerId, Long fileId);

    /** 下载单个文件原始字节（图片等二进制资源）。 */
    TaskTemplateFileDownloadDTO downloadFile(String ownerType, Long ownerId, Long fileId);

    /** 保存网页编辑器中的文本文件。 */
    void saveFile(String ownerType, Long ownerId, Long fileId, TaskTemplateFileSaveRequest request);

    /** 删除单个模板文件。 */
    void deleteFile(String ownerType, Long ownerId, Long fileId);

    /** 删除整套模板。 */
    void delete(String ownerType, Long ownerId);

    /** 工作区播种文件集（读方法，不做教师管理权校验）。 */
    List<SeedFile> seedFiles(String ownerType, Long ownerId);

    /** 启用模板的入口文件路径（只读）；无模板或模板停用时返回 null。 */
    String entryPathOf(String ownerType, Long ownerId);

    /** 课程下有启用模板的作业与上机题，供工作区活动下拉使用。 */
    List<TaskTemplateAvailableDTO> available(Long courseId);

    /** 教师为「上机题」配置模板时的题目下拉选项（只含 id / 名称 / 要求摘要）。 */
    List<TaskTemplateQuestionOptionDTO> questionOptions();
}
