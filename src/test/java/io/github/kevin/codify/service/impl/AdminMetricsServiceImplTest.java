package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import io.github.kevin.codify.entity.BrowserError;
import io.github.kevin.codify.entity.CodeSnapshot;
import io.github.kevin.codify.entity.HelpRequest;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.mapper.BrowserErrorMapper;
import io.github.kevin.codify.mapper.CodeSnapshotMapper;
import io.github.kevin.codify.mapper.HelpRequestMapper;
import io.github.kevin.codify.mapper.ShareLinkMapper;
import io.github.kevin.codify.mapper.WorkspaceMapper;
import java.util.List;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AdminMetricsServiceImplTest {

    @BeforeAll
    static void initTableInfo() {
        for (Class<?> entity : List.of(Workspace.class, CodeSnapshot.class,
                BrowserError.class, HelpRequest.class)) {
            TableInfoHelper.initTableInfo(
                    new MapperBuilderAssistant(new MybatisConfiguration(), ""), entity);
        }
    }

    @Test
    void shareViewsAreAggregatedByDatabase() {
        ShareLinkMapper shareLinkMapper = mock(ShareLinkMapper.class);
        when(shareLinkMapper.sumViewCount()).thenReturn(42L);
        var service = new AdminMetricsServiceImpl(mock(WorkspaceMapper.class),
                mock(CodeSnapshotMapper.class), mock(BrowserErrorMapper.class),
                shareLinkMapper, mock(HelpRequestMapper.class));

        assertThat(service.metrics()).containsEntry("shareViewCount", 42L);

        verify(shareLinkMapper).sumViewCount();
    }
}
