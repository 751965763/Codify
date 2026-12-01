package io.github.kevin.codify.service;

import io.github.kevin.codify.web.dto.req.CourseTemplateFileSaveRequest;
import io.github.kevin.codify.web.dto.req.CourseTemplateUpdateRequest;
import io.github.kevin.codify.web.dto.resp.CourseTemplateDTO;
import io.github.kevin.codify.web.dto.resp.CourseTemplateFileContentDTO;
import io.github.kevin.codify.web.dto.resp.CourseTemplateFileDownloadDTO;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

/**
 * 课程案例模板服务（一课一套）。
 *
 * <p>教师维护课程的首套默认代码文件；学生首次进入工作区时按 {@link #seedFiles(Long)}
 * 落盘。模板更新不会下发到已存在的工作区目录。
 */
public interface CourseTemplateService {

    /** 播种文件：路径 + 字节；课程未配置或已停用模板时返回空列表。 */
    record SeedFile(String path, byte[] content) {
    }

    /** 模板详情（文件元数据，不含内容）。 */
    CourseTemplateDTO detail(Long courseId);

    /** 设置入口文件与启用状态。 */
    void update(Long courseId, CourseTemplateUpdateRequest request);

    /** 上传多个模板文件（平铺在模板根目录）。 */
    void uploadFiles(Long courseId, List<MultipartFile> files, boolean overwrite);

    /** 导入 zip 包（保留目录结构，自动剥离唯一顶层目录）。 */
    void importArchive(Long courseId, MultipartFile archive, boolean overwrite);

    /** 读取单个文件内容（二进制文件只回元数据，走下载接口）。 */
    CourseTemplateFileContentDTO readFile(Long courseId, Long fileId);

    /** 下载单个文件原始字节（图片等二进制资源）。 */
    CourseTemplateFileDownloadDTO downloadFile(Long courseId, Long fileId);

    /** 保存网页编辑器中的文本文件。 */
    void saveFile(Long courseId, Long fileId, CourseTemplateFileSaveRequest request);

    /** 删除单个模板文件。 */
    void deleteFile(Long courseId, Long fileId);

    /** 删除整套模板（课程回退内置模板）。 */
    void delete(Long courseId);

    /** 工作区首次进入时的播种文件集（调用方已完成课程访问校验）。 */
    List<SeedFile> seedFiles(Long courseId);

    /** 启用模板的入口文件路径（只读，不含模板内容）；无模板或模板停用时返回 null。 */
    String entryPathOfCourse(Long courseId);
}
