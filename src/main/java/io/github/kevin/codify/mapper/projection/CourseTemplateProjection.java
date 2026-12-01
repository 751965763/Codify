package io.github.kevin.codify.mapper.projection;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** 课程案例模板的持久层投影。 */
public final class CourseTemplateProjection {

    private CourseTemplateProjection() {
    }

    /** 文件元数据（不含内容，供管理页列表）。 */
    @Getter
    @Setter
    public static class FileMetaRow {
        private Long id;
        private String filePath;
        private Integer sizeBytes;
        private Boolean isBinary;
        private LocalDateTime updatedAt;
    }

    /** 工作区播种行：启用模板的全部文件内容与路径。 */
    @Getter
    @Setter
    public static class SeedRow {
        private String filePath;
        private byte[] content;
        private Boolean isBinary;
    }
}
