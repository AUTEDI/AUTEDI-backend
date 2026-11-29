package com.ceos24.autedi.domain.student;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ceos24.autedi.domain.student.dto.response.StudentSummaryResponse;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

class StudentSummaryResponseJsonTest {
    private final JsonMapper json = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private Map<String, Object> legacyStudent() {
        return new LinkedHashMap<>(Map.of("studentId", 17L, "name", "학생", "grade", "초3", "className", "A반"));
    }

    @Test
    void missingDeletedDefaultsToFalseWithoutRequiringNewSelectionIds() {
        var student = json.convertValue(legacyStudent(), StudentSummaryResponse.class);
        assertThat(student.deleted()).isFalse();
        assertThat(student.studentId()).isEqualTo(17L);
        assertThat(student.className()).isEqualTo("A반");
        assertThat(student.gradeId()).isNull();
        assertThat(student.classId()).isNull();
    }

    @Test
    void nullDeletedAlsoDefaultsToFalse() {
        var input = legacyStudent();
        input.put("deleted", null);
        assertThat(json.convertValue(input, StudentSummaryResponse.class).deleted())
                .isFalse();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void explicitFlagIsPreservedAndWrittenAsJsonBoolean(boolean deleted) {
        var input = legacyStudent();
        input.put("deleted", deleted);
        var student = json.convertValue(input, StudentSummaryResponse.class);
        assertThat(student.deleted()).isEqualTo(deleted);
        var serialized = json.readTree(json.writeValueAsString(student));
        assertThat(serialized.get("deleted").isBoolean()).isTrue();
        assertThat(serialized.get("deleted").asBoolean()).isEqualTo(deleted);
    }

    @Test
    void unknownFieldsAreStillRejected() {
        var input = legacyStudent();
        input.put("deleted", false);
        input.put("unexpected", true);
        assertThatThrownBy(() -> json.convertValue(input, StudentSummaryResponse.class))
                .hasMessageContaining("unexpected");
    }
}
