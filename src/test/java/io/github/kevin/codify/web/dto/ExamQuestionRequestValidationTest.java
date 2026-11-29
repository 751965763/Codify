package io.github.kevin.codify.web.dto;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.kevin.codify.web.dto.req.ExamQuestionCreateRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("上机题目创建请求校验")
class ExamQuestionRequestValidationTest {

    @Test
    @DisplayName("名称、题目要求、难度和分值在进入数据库前完成校验")
    void requiredFieldsAndNameLengthAreValidated() {
        ExamQuestionCreateRequest request = validRequest();
        request.setName("A".repeat(257));

        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            assertThat(validator.validate(request))
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .containsExactly("name");

            request.setName("Linux 基础练习");
            request.setTitle(" ");
            request.setDifficulty(null);
            request.setScore(0);
            assertThat(validator.validate(request))
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .containsExactlyInAnyOrder("title", "difficulty", "score");

            request.setTitle("查看当前目录");
            request.setDifficulty("EASY");
            request.setScore(100);
            assertThat(validator.validate(request)).isEmpty();
        }
    }

    private static ExamQuestionCreateRequest validRequest() {
        ExamQuestionCreateRequest request = new ExamQuestionCreateRequest();
        request.setName("Linux 基础练习");
        request.setTitle("查看当前目录");
        request.setReferenceAnswer("pwd");
        request.setDifficulty("EASY");
        request.setScore(100);
        return request;
    }
}
