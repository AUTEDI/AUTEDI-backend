package com.ceos24.autedi.domain.insight;

import static org.assertj.core.api.Assertions.*;

import com.ceos24.autedi.domain.correction.entity.FeedbackType;
import com.ceos24.autedi.domain.insight.dto.InsightDocument.Evidence;
import com.ceos24.autedi.domain.insight.service.InsightContract;
import com.ceos24.autedi.domain.worksheet.entity.CorrectionArea;
import com.ceos24.autedi.global.exception.CustomException;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

class InsightContractTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String COACHING = "주어에 맞는 동사 사용: 주어가 한 명인지 확인한 뒤 알맞은 동사 형태를 쓰도록 지도하세요.";

    private final List<Evidence> evidence = List.of(
            e("a", 1, FeedbackType.CORRECTION),
            e("b", 2, FeedbackType.CORRECTION),
            e("same", 1, FeedbackType.CORRECTION),
            e("suggestion", 3, FeedbackType.SUGGESTION),
            e("teacher", 3, FeedbackType.CORRECTION, "TEACHER", null),
            e("blank", 3, FeedbackType.CORRECTION, "AI", " "));

    @Test
    void acceptsGroundedItemsAndCoachingAndPreservesEvidence() {
        var result = InsightContract.parse(body("ERROR_PATTERN", "[\"a\",\"b\"]"), evidence);
        assertThat(result.insights()).hasSize(1);
        assertThat(result.coachingPoints()).hasSize(1);
        assertThat(result.evidence()).containsExactly(evidence.get(0), evidence.get(1));
    }

    @Test
    void singleWorksheetCanSupportAnObservationWithOptionalTeacherContext() {
        var result = InsightContract.parse(body("IMPROVEMENT", "[\"a\",\"teacher\"]"), evidence);
        assertThat(result.insights()).hasSize(1);
        assertThat(result.coachingPoints().getFirst().content()).isEqualTo(COACHING);
        assertThat(result.evidence()).extracting(Evidence::id).containsExactly("a", "teacher");
    }

    @ParameterizedTest
    @ValueSource(strings = {"suggestion", "teacher", "blank", "unknown"})
    void bothListsRequireAiCorrectionWithOriginal(String id) {
        String ids = "[\"" + id + "\"]";
        assertThatThrownBy(() -> InsightContract.parse(body("IMPROVEMENT", ids), evidence))
                .isInstanceOf(CustomException.class);
        assertThatThrownBy(() ->
                        InsightContract.parse(document(item("IMPROVEMENT", "[\"a\"]"), point(COACHING, ids)), evidence))
                .isInstanceOf(CustomException.class);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "동사를 쓰도록 지도하세요.",
                " : 동사를 쓰도록 지도하세요.",
                "동사: ",
                "동사: 도록 지도하세요.",
                "동사: 수정한 문장을 다시 써 보세요.",
                "동사: 확인하고\n쓰도록 지도하세요."
            })
    void rejectsMalformedCoaching(String content) {
        String raw = document(item("IMPROVEMENT", "[\"a\"]"), point(content, "[\"a\"]"));
        assertThatThrownBy(() -> InsightContract.parse(raw, evidence)).isInstanceOf(CustomException.class);
    }

    @Test
    void rejectsCoachingInAnInsightAndDuplicateTitlesWithinEachList() {
        String item = item("IMPROVEMENT", "[\"a\"]");
        String point = point(COACHING, "[\"a\"]");
        for (String raw : List.of(
                document(item.replace("설명", COACHING), point),
                document(item + "," + item, point),
                document(item, point + "," + point),
                body("IMPROVEMENT", "[\"a\",\"b\"]")))
            assertThatThrownBy(() -> InsightContract.parse(raw, evidence)).isInstanceOf(CustomException.class);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "[\"a\"]",
                "[\"a\",\"same\"]",
                "[\"a\",\"suggestion\"]",
                "[\"a\",\"teacher\"]",
                "[\"a\",\"blank\"]",
                "[\"a\",\"unknown\"]",
                "[\"a\",\"a\"]",
                "[]",
                "null",
                "[null]"
            })
    void rejectsUnsupportedOrUnjustifiedRepeatedErrorEvidence(String ids) {
        assertThatThrownBy(() -> InsightContract.parse(body("ERROR_PATTERN", ids), evidence))
                .isInstanceOfSatisfying(
                        CustomException.class,
                        e -> assertThat(e.getErrorCode().getCode()).isEqualTo("INSIGHT_004"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{}",
                "null",
                "[]",
                "{\"insights\":[],\"coachingPoints\":[]}",
                "{\"insights\":[],\"coachingPoints\":null}",
                "{\"insights\":[],\"insights\":[],\"coachingPoints\":[]}"
            })
    void rejectsInvalidShapes(String raw) {
        assertThatThrownBy(() -> InsightContract.parse(raw, evidence)).isInstanceOf(CustomException.class);
    }

    @Test
    void rejectsTrailingDataUnknownFieldsAreaMismatchAndOversizedText() {
        String valid = body("ERROR_PATTERN", "[\"a\",\"b\"]");
        for (String raw : List.of(
                valid + " {}",
                valid.replace("\"title\":", "\"extra\":true,\"title\":"),
                valid.replace("GRAMMAR_SPELLING", "CONTENT_SUMMARY"),
                valid.replace("\"문법\"", "\"" + "x".repeat(61) + "\""),
                valid.replace("\"설명\"", "\"" + "x".repeat(301) + "\"")))
            assertThatThrownBy(() -> InsightContract.parse(raw, evidence)).isInstanceOf(CustomException.class);
    }

    private String body(String kind, String ids) {
        return document(item(kind, ids), point(COACHING, "[\"a\"]"));
    }

    private String document(String items, String points) {
        return "{\"insights\":[" + items + "],\"coachingPoints\":[" + points + "]}";
    }

    private String item(String kind, String ids) {
        return "{\"title\":\"문법\",\"description\":\"설명\",\"area\":\"GRAMMAR_SPELLING\",\"kind\":\"" + kind
                + "\",\"evidenceIds\":" + ids + "}";
    }

    private String point(String content, String ids) {
        return "{\"content\":" + JSON.writeValueAsString(content) + ",\"evidenceIds\":" + ids + "}";
    }

    private Evidence e(String id, long worksheet, FeedbackType type) {
        return e(id, worksheet, type, "AI", "He go");
    }

    private Evidence e(String id, long worksheet, FeedbackType type, String source, String original) {
        return new Evidence(
                id,
                worksheet,
                1L,
                source,
                type,
                CorrectionArea.GRAMMAR_SPELLING,
                LocalDateTime.of(2026, 11, 1, 0, 0),
                original,
                "He goes",
                null);
    }
}
