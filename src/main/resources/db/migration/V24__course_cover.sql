-- 课程封面：预设图或上传图片的可访问地址；NULL 时前端按课程名/ID 回退预设封面
ALTER TABLE edu_course
    ADD COLUMN cover VARCHAR(512) NULL COMMENT '课程封面图片地址（预设图或上传图片 URL）' AFTER description;
