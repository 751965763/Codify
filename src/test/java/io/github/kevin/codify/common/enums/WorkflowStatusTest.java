package io.github.kevin.codify.common.enums;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class WorkflowStatusTest {

    @Test
    void examStatusUsesStableDatabaseValues() {
        assertThat(ExamStatus.fromValue(" published ")).isEqualTo(ExamStatus.PUBLISHED);
        assertThat(ExamStatus.DRAFT.getValue()).isEqualTo("DRAFT");
        assertThat(ExamStatus.fromValue(null)).isNull();
        assertThatThrownBy(() -> ExamStatus.fromValue("UNKNOWN"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void helpRequestStatusRejectsUnknownValues() {
        assertThat(HelpRequestStatus.fromValue("resolved")).isEqualTo(HelpRequestStatus.RESOLVED);
        assertThat(HelpRequestStatus.CLOSED.getValue()).isEqualTo("CLOSED");
        assertThat(HelpRequestStatus.fromValue(" ")).isNull();
        assertThatThrownBy(() -> HelpRequestStatus.fromValue("UNKNOWN"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("UNKNOWN");
    }
}
