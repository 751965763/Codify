package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.HelpRequest;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** HelpRequest Mapper。 */
@Mapper
public interface HelpRequestMapper extends BaseMapper<HelpRequest> {

    List<HelpRequest> listVisible(@Param("scope") String scope,
                                  @Param("courseIds") List<Long> courseIds,
                                  @Param("studentId") Long studentId,
                                  @Param("courseId") Long courseId,
                                  @Param("status") String status,
                                  @Param("limit") int limit);
}
