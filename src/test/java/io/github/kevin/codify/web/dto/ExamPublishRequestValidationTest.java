package io.github.kevin.codify.web.dto;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.kevin.codify.web.dto.req.ExamPublishRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("考试发布请求校验")
class ExamPublishRequestValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    @DisplayName("发布组织必须非空且不能包含空元素")
    void publishRequiresOrganizationIds() {
        ExamPublishRequest request = new ExamPublishRequest();
        assertThat(validator.validate(request)).isNotEmpty();

        request.setOrgIds(Collections.emptyList());
        assertThat(validator.validate(request)).isNotEmpty();

        request.setOrgIds(Collections.singletonList(null));
        assertThat(validator.validate(request)).isNotEmpty();
    }

    @Test
    @DisplayName("有效发布组织通过校验")
    void publishAcceptsOrganizationIds() {
        ExamPublishRequest request = new ExamPublishRequest();
        request.setOrgIds(List.of(1L, 2L));

        assertThat(validator.validate(request)).isEmpty();
    }
}
