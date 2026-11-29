package com.ceos24.autedi.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.ceos24.autedi.domain.academy.entity.Academy;
import com.ceos24.autedi.domain.academy.repository.AcademyRepository;
import com.ceos24.autedi.domain.academy.service.AcademySettingsService;
import com.ceos24.autedi.domain.correction.service.CorrectionService;
import com.ceos24.autedi.domain.student.entity.*;
import com.ceos24.autedi.domain.student.repository.*;
import com.ceos24.autedi.domain.user.entity.*;
import com.ceos24.autedi.domain.user.repository.UserRepository;
import com.ceos24.autedi.domain.worksheet.entity.*;
import com.ceos24.autedi.domain.worksheet.repository.*;
import com.ceos24.autedi.domain.worksheet.service.WorksheetSavedSnapshot;
import com.ceos24.autedi.global.security.JwtTokenProvider;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.*;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.*;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@Transactional
class StudentMutationApiTest {
    @Autowired
    WebApplicationContext context;

    @Autowired
    AcademyRepository academies;

    @Autowired
    AcademySettingsService settings;

    @Autowired
    StudentRepository students;

    @Autowired
    StudentMemoRepository memos;

    @Autowired
    UserRepository users;

    @Autowired
    JwtTokenProvider tokens;

    @Autowired
    WorksheetRepository worksheets;

    @Autowired
    WorksheetSavedResultRepository savedResults;

    @Autowired
    WorksheetSettingRepository worksheetSettings;

    @Autowired
    com.ceos24.autedi.domain.generation.repository.WorksheetGenerationRepository generations;

    @Autowired
    CorrectionService reviews;

    @Autowired
    EntityManager em;

    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private MockMvc mvc;
    private Academy academy;
    private User author, peer, director;
    private Student student;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
        academy = academies.saveAndFlush(Academy.builder().name("학생 변경 테스트").build());
        author = user(academy, Role.TEACHER);
        peer = user(academy, Role.TEACHER);
        director = user(academy, Role.DIRECTOR);
        var grade = settings.createGrade(academy.getId(), "고1");
        var schoolClass = settings.createClass(academy.getId(), "A반");
        student = students.saveAndFlush(Student.builder()
                .academy(academy)
                .name("김학생")
                .grade("고1")
                .className("A반")
                .build());
        student.select(
                settings.requireGrade(academy.getId(), grade.gradeId()),
                settings.requireClass(academy.getId(), schoolClass.classId()));
        students.flush();
    }

    private User user(Academy academy, Role role) {
        return users.saveAndFlush(User.builder()
                .academy(academy)
                .name(role.name())
                .email(UUID.randomUUID() + "@student-mutation.test")
                .passwordHash("hash")
                .role(role)
                .status(UserStatus.ACTIVE)
                .build());
    }

    private String token(User user) {
        return "Bearer "
                + tokens.createAccessToken(
                        user.getId(),
                        user.getAcademy().getId(),
                        user.getEmail(),
                        user.getRole().name());
    }

    private ResultActions call(MockHttpServletRequestBuilder request, User viewer, Object body) throws Exception {
        request.header(HttpHeaders.AUTHORIZATION, token(viewer));
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        return mvc.perform(request);
    }

    private JsonNode result(ResultActions action) throws Exception {
        return json.readTree(action.andReturn().getResponse().getContentAsByteArray())
                .get("result");
    }

    private StudentMemo memo(Student target, User user) {
        return memos.saveAndFlush(StudentMemo.builder()
                .student(target)
                .author(user)
                .content("원래 메모")
                .build());
    }

    private String path(Long studentId, Long memoId) {
        return "/api/v1/students/" + studentId + "/memos/" + memoId;
    }

    private String path(StudentMemo memo) {
        return path(memo.getStudent().getId(), memo.getId());
    }

    @Test
    void authorCanEditContentWhileOriginalAuthorAndCreationTimeArePreserved() throws Exception {
        var memo = memo(student, author);
        em.flush();
        em.clear();
        memo = memos.findById(memo.getId()).orElseThrow();
        LocalDateTime created = memo.getCreatedAt();
        var response = result(
                call(patch(path(memo)), author, Map.of("content", "  새 메모  ")).andExpect(status().isOk()));
        assertThat(response.get("content").asText()).isEqualTo("새 메모");
        assertThat(response.get("canEdit").asBoolean()).isTrue();
        assertThat(response.get("canDelete").asBoolean()).isTrue();
        em.flush();
        em.clear();
        var saved = memos.findById(memo.getId()).orElseThrow();
        assertThat(saved.getAuthor().getId()).isEqualTo(author.getId());
        assertThat(saved.getCreatedAt()).isEqualTo(created);
        assertThat(saved.getUpdatedAt()).isAfterOrEqualTo(created);
        assertThat(saved.getContent()).isEqualTo("새 메모");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void peerAndDirectorCannotRewriteAnotherAuthorsMemo(boolean isDirector) throws Exception {
        var memo = memo(student, author);
        call(patch(path(memo)), isDirector ? director : peer, Map.of("content", "수정 시도"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH_002"));
        assertThat(memo.getContent()).isEqualTo("원래 메모");
    }

    @Test
    void directorCanEditOwnMemo() throws Exception {
        var memo = memo(student, director);
        call(patch(path(memo)), director, Map.of("content", "원장 메모 수정")).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"author", "peer", "director"})
    void memoFlagsReflectActualViewerPermissions(String viewer) throws Exception {
        memo(student, author);
        User user =
                switch (viewer) {
                    case "author" -> author;
                    case "director" -> director;
                    default -> peer;
                };
        var item = result(call(get("/api/v1/students/{id}/memos", student.getId()), user, null)
                        .andExpect(status().isOk()))
                .at("/items/0");
        assertThat(item.get("canEdit").asBoolean()).isEqualTo(viewer.equals("author"));
        assertThat(item.get("canDelete").asBoolean()).isEqualTo(!viewer.equals("peer"));
        assertThat(item.get("updatedAt")).isEqualTo(item.get("createdAt"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void authorOrDirectorCanSoftDeleteMemoAndDeletedMemoCannotBeEditedOrDeletedAgain(boolean isDirector)
            throws Exception {
        var memo = memo(student, author);
        call(delete(path(memo)), isDirector ? director : author, null)
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        call(get("/api/v1/students/{id}/memos", student.getId()), author, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.total").value(0));
        call(patch(path(memo)), author, Map.of("content", "삭제 후 변경"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STUDENT_003"));
        call(delete(path(memo)), director, null).andExpect(status().isNotFound());
        em.flush();
        em.clear();
        var saved = memos.findById(memo.getId()).orElseThrow();
        assertThat(saved.getDeletedAt()).isNotNull();
        assertThat(saved.getContent()).isEqualTo("원래 메모");
    }

    @Test
    void peerCannotDeleteMemoAndDeletedRowsDoNotAffectListTotalOrPagination() throws Exception {
        var one = memo(student, author);
        var two = memo(student, author);
        call(delete(path(one)), peer, null).andExpect(status().isForbidden());
        call(delete(path(one)), director, null).andExpect(status().isNoContent());
        var page =
                result(call(get("/api/v1/students/{id}/memos", student.getId()).param("size", "1"), peer, null)
                        .andExpect(status().isOk()));
        assertThat(page.get("total").asInt()).isEqualTo(1);
        assertThat(page.at("/items/0/memoId").asLong()).isEqualTo(two.getId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"content\":null}", "{\"content\":\"\"}", "{\"content\":\"  \\t \"}", "{"})
    void invalidMemoEditDoesNotChangeContent(String body) throws Exception {
        var memo = memo(student, author);
        mvc.perform(patch(path(memo))
                        .header(HttpHeaders.AUTHORIZATION, token(author))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
        assertThat(memo.getContent()).isEqualTo("원래 메모");
    }

    @Test
    void memoEditUsesExistingMaximumLength() throws Exception {
        var memo = memo(student, author);
        call(patch(path(memo)), author, Map.of("content", "가".repeat(1001))).andExpect(status().isBadRequest());
        call(patch(path(memo)), author, Map.of("content", "가".repeat(1000))).andExpect(status().isOk());
    }

    @Test
    void memoIdMustBelongToTheStudentAndAcademyInTheRoute() throws Exception {
        var memo = memo(student, author);
        var second = students.saveAndFlush(
                Student.builder().academy(academy).name("다른 학생").grade("고1").build());
        for (Long id : List.of(memo.getId(), Long.MAX_VALUE)) {
            call(patch(path(second.getId(), id)), author, Map.of("content", "변경"))
                    .andExpect(status().isNotFound());
            call(delete(path(second.getId(), id)), director, null).andExpect(status().isNotFound());
        }
        var foreignAcademy =
                academies.saveAndFlush(Academy.builder().name("다른 학원").build());
        var foreign = user(foreignAcademy, Role.DIRECTOR);
        call(patch(path(memo)), foreign, Map.of("content", "침범"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STUDENT_001"));
        call(delete(path(memo)), foreign, null).andExpect(status().isNotFound());
        call(delete("/api/v1/students/{id}", student.getId()), foreign, null).andExpect(status().isNotFound());
    }

    @Test
    void mutationsRequireAuthenticationAndOnlyDirectorMayDeleteStudent() throws Exception {
        var memo = memo(student, author);
        mvc.perform(delete("/api/v1/students/{id}", student.getId())).andExpect(status().isUnauthorized());
        mvc.perform(patch(path(memo)).contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"수정\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete(path(memo))).andExpect(status().isUnauthorized());
        call(delete("/api/v1/students/{id}", student.getId()), author, null).andExpect(status().isForbidden());
        assertThat(student.isDeleted()).isFalse();
    }

    @Test
    void studentDeletionHidesStudentAndAllStudentScopedRoutesAndReleasesClassAssignment() throws Exception {
        var memo = memo(student, author);
        Long id = student.getId(), classId = student.getClassId(), gradeId = student.getGradeId();
        call(delete("/api/v1/students/{id}", id), director, null).andExpect(status().isNoContent());
        for (String suffix : List.of("", "/memos", "/worksheets", "/growth-report", "/insights"))
            call(get("/api/v1/students/" + id + suffix), author, null)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("STUDENT_001"));
        call(patch("/api/v1/students/{id}", id), author, Map.of("studentPhone", "010-1234-5678"))
                .andExpect(status().isNotFound());
        call(post("/api/v1/students/{id}/memos", id), author, Map.of("content", "삭제 후 메모"))
                .andExpect(status().isNotFound());
        call(patch(path(memo)), author, Map.of("content", "삭제 후 수정")).andExpect(status().isNotFound());
        call(delete(path(memo)), director, null).andExpect(status().isNotFound());
        call(post("/api/v1/students/{id}/insights/generations", id), author, null)
                .andExpect(status().isNotFound());
        call(get("/api/v1/students"), author, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.total").value(0));
        call(delete("/api/v1/students/{id}", id), director, null).andExpect(status().isNotFound());
        call(delete("/api/v1/academies/me/classes/{id}", classId), director, null)
                .andExpect(status().isNoContent());
        em.flush();
        em.clear();
        var archived = students.findById(id).orElseThrow();
        assertThat(archived.isDeleted()).isTrue();
        assertThat(archived.getClassId()).isNull();
        assertThat(archived.getClassName()).isEqualTo("A반");
        assertThat(memos.findById(memo.getId())).isPresent();
        call(post("/api/v1/students"), author, Map.of("name", "김학생", "gradeId", gradeId))
                .andExpect(status().isCreated());
    }

    private Worksheet saved(WorksheetSaveStatus state) {
        var worksheet = worksheets.saveAndFlush(Worksheet.builder()
                .academy(academy)
                .user(author)
                .originalFilename("test.png")
                .fileUrl("/test.png")
                .fileType(FileType.PNG)
                .fileSize(1L)
                .fileHash("a".repeat(64))
                .build());
        worksheet.updateMetadata("기존 첨삭", student);
        worksheet.updateStatus(WorksheetStatus.READY);
        if (state == WorksheetSaveStatus.COMPLETED) worksheet.complete(author, LocalDateTime.now());
        else worksheet.saveDraft(author, LocalDateTime.now());
        worksheets.flush();
        var snapshot =
                new WorksheetSavedSnapshot(reviews.getReview(academy.getId(), worksheet.getId()), List.of(), List.of());
        var saved = new WorksheetSavedResult(worksheet);
        saved.replace(
                null,
                author,
                worksheet.getLastSavedAt(),
                json.convertValue(snapshot, new TypeReference<Map<String, Object>>() {}));
        savedResults.saveAndFlush(saved);
        return worksheet;
    }

    @Test
    void deletedStudentCannotStartAnotherAiGeneration() throws Exception {
        var worksheet = worksheets.saveAndFlush(Worksheet.builder()
                .academy(academy)
                .user(author)
                .originalFilename("new.png")
                .fileUrl("/new.png")
                .fileType(FileType.PNG)
                .fileSize(1L)
                .fileHash("c".repeat(64))
                .build());
        worksheet.updateMetadata("새 AI 요청", student);
        worksheetSettings.saveAndFlush(WorksheetSetting.builder()
                .worksheet(worksheet)
                .area(CorrectionArea.GRAMMAR_SPELLING)
                .level(CorrectionLevel.STANDARD)
                .build());
        long before = generations.count();
        call(delete("/api/v1/students/{id}", student.getId()), director, null).andExpect(status().isNoContent());
        call(
                        post("/api/v1/worksheets/{id}/generations", worksheet.getId())
                                .header("Idempotency-Key", UUID.randomUUID().toString()),
                        author,
                        null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STUDENT_001"));
        assertThat(generations.count()).isEqualTo(before);
    }

    @Test
    void historicalResultsAndCountsRemainReadableButNewBindingAndSavingAreBlocked() throws Exception {
        var completed = saved(WorksheetSaveStatus.COMPLETED);
        var draft = saved(WorksheetSaveStatus.TEMP_SAVED);
        var before = savedResults.findById(completed.getId()).orElseThrow().getSnapshot();
        call(delete("/api/v1/students/{id}", student.getId()), director, null).andExpect(status().isNoContent());
        call(get("/api/v1/worksheets/recent"), author, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.total").value(2))
                .andExpect(jsonPath("$.result.items[0].canResume").value(false))
                .andExpect(jsonPath("$.result.items[0].student.deleted").value(true));
        call(get("/api/v1/teachers/{id}/worksheets", author.getId()), director, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.total").value(2))
                .andExpect(jsonPath("$.result.items[0].studentDeleted").value(true));
        call(get("/api/v1/worksheets/{id}", completed.getId()), author, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.student.deleted").value(true));
        call(get("/api/v1/worksheets/{id}/saved-result", completed.getId()), author, null)
                .andExpect(status().isOk());
        call(post("/api/v1/worksheets/{id}/save-draft", draft.getId()), author, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STUDENT_001"));
        call(
                        post("/api/v1/worksheets/{id}/complete", draft.getId())
                                .header(HttpHeaders.IF_MATCH, draft.getEtag()),
                        author,
                        null)
                .andExpect(status().isNotFound());
        call(
                        post("/api/v1/worksheets/{id}/resume", draft.getId())
                                .header(HttpHeaders.IF_MATCH, draft.getEtag()),
                        author,
                        null)
                .andExpect(status().isNotFound());
        var newWork = worksheets.saveAndFlush(Worksheet.builder()
                .academy(academy)
                .user(author)
                .originalFilename("new.png")
                .fileUrl("/new.png")
                .fileType(FileType.PNG)
                .fileSize(1L)
                .fileHash("b".repeat(64))
                .build());
        call(
                        patch("/api/v1/worksheets/{id}", newWork.getId()),
                        author,
                        Map.of("title", "새 연결", "studentId", student.getId()))
                .andExpect(status().isNotFound());
        assertThat(savedResults.findById(completed.getId()).orElseThrow().getSnapshot())
                .isEqualTo(before);
        assertThat(worksheets
                        .findById(completed.getId())
                        .orElseThrow()
                        .getStudent()
                        .getId())
                .isEqualTo(student.getId());
    }
}
