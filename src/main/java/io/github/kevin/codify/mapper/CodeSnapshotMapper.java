package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.CodeSnapshot;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** CodeSnapshot Mapper。 */
@Mapper
public interface CodeSnapshotMapper extends BaseMapper<CodeSnapshot> {

    /** 查询待归档的 MANUAL/SUBMIT 快照，保留原查询的无排序语义。 */
    List<CodeSnapshot> selectPending(@Param("archiveStatus") String archiveStatus,
                                     @Param("types") List<String> types,
                                     @Param("limit") int limit);
}
