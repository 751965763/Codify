package io.github.kevin.codify.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class MybatisPlusConfigTest {

    @Test
    void transactionTemplateUsesConfiguredTransactionManager() {
        PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);

        TransactionTemplate template = new MybatisPlusConfig().transactionTemplate(transactionManager);

        assertThat(template.getTransactionManager()).isSameAs(transactionManager);
    }

    @Test
    void paginationMustRejectUnboundedPageSizes() {
        var interceptors = new MybatisPlusConfig().mybatisPlusInterceptor().getInterceptors();

        assertThat(interceptors).hasSize(1);
        assertThat(interceptors.getFirst()).isInstanceOf(PaginationInnerInterceptor.class);
        assertThat(((PaginationInnerInterceptor) interceptors.getFirst()).getMaxLimit()).isEqualTo(100L);
    }
}
