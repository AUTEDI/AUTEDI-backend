package com.ceos24.autedi.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.ceos24.autedi.domain.academy.entity.Academy;
import com.ceos24.autedi.domain.academy.repository.AcademyRepository;
import com.ceos24.autedi.domain.academy.service.AcademySettingsService;
import com.ceos24.autedi.domain.student.entity.*;
import com.ceos24.autedi.domain.student.repository.*;
import com.ceos24.autedi.domain.user.entity.*;
import com.ceos24.autedi.domain.user.repository.UserRepository;
import com.ceos24.autedi.global.security.JwtTokenProvider;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@Timeout(40)
class StudentMutationConcurrencyTest {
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
    JdbcTemplate jdbc;

    private MockMvc mvc;
    private Academy academy;
    private Student student;
    private User author, director;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
        academy = academies.saveAndFlush(Academy.builder().name("학생 변경 동시성").build());
        author = user(Role.TEACHER);
        director = user(Role.DIRECTOR);
        student = students.saveAndFlush(Student.builder()
                .academy(academy)
                .name("학생")
                .grade("고1")
                .className("A반")
                .build());
        settings.get(academy.getId());
        student = students.findById(student.getId()).orElseThrow();
    }

    private User user(Role role) {
        return users.saveAndFlush(User.builder()
                .academy(academy)
                .name(role.name())
                .email(UUID.randomUUID() + "@mutation-race.test")
                .passwordHash("hash")
                .role(role)
                .status(UserStatus.ACTIVE)
                .build());
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, User user) {
        return request.header(
                HttpHeaders.AUTHORIZATION,
                "Bearer "
                        + tokens.createAccessToken(
                                user.getId(),
                                academy.getId(),
                                user.getEmail(),
                                user.getRole().name()));
    }

    private List<Integer> race(MockHttpServletRequestBuilder first, MockHttpServletRequestBuilder second)
            throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try {
            var one = pool.submit(() -> invoke(first, ready, start));
            var two = pool.submit(() -> invoke(second, ready, start));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            return List.of(one.get(15, TimeUnit.SECONDS), two.get(15, TimeUnit.SECONDS));
        } finally {
            start.countDown();
            pool.shutdownNow();
            assertThat(pool.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
        }
    }

    private int invoke(MockHttpServletRequestBuilder request, CountDownLatch ready, CountDownLatch start)
            throws Exception {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("동시 요청 시작 시간 초과");
        return mvc.perform(request).andReturn().getResponse().getStatus();
    }

    private String studentPath() {
        return "/api/v1/students/" + student.getId();
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("delete from student_memos where student_id=?", student.getId());
        jdbc.update("delete from students where academy_id=?", academy.getId());
        for (String table : List.of("academy_classes", "academy_grades", "users"))
            jdbc.update("delete from " + table + " where academy_id=?", academy.getId());
        academies.deleteById(academy.getId());
    }

    @Test
    void studentDeletionAndMemoCreationAreSerialized() throws Exception {
        var result = race(
                auth(delete(studentPath()), director),
                auth(
                        post(studentPath() + "/memos")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"content\":\"새 메모\"}"),
                        author));
        assertThat(result.get(0)).isEqualTo(204);
        assertThat(result.get(1)).isIn(201, 404);
        assertThat(students.findById(student.getId()).orElseThrow().isDeleted()).isTrue();
        assertThat(memos.findPageByStudentId(student.getId(), org.springframework.data.domain.PageRequest.of(0, 20)))
                .isEmpty();
        assertThat(jdbc.queryForObject(
                        "select count(*) from student_memos where student_id=?", Long.class, student.getId()))
                .isEqualTo(result.get(1) == 201 ? 1 : 0);
    }

    @Test
    void memoDeletionAndEditingCannotResurrectADeletedMemo() throws Exception {
        var memo = memos.saveAndFlush(StudentMemo.builder()
                .student(student)
                .author(author)
                .content("원본")
                .build());
        String path = studentPath() + "/memos/" + memo.getId();
        var result = race(
                auth(delete(path), director),
                auth(patch(path).contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"수정\"}"), author));
        assertThat(result.get(0)).isEqualTo(204);
        assertThat(result.get(1)).isIn(200, 404);
        var saved = memos.findById(memo.getId()).orElseThrow();
        assertThat(saved.getDeletedAt()).isNotNull();
        assertThat(saved.getContent()).isEqualTo(result.get(1) == 200 ? "수정" : "원본");
    }

    @Test
    void twoStudentDeletionRequestsReturnOneSuccessAndOneNotFound() throws Exception {
        assertThat(race(auth(delete(studentPath()), director), auth(delete(studentPath()), director)))
                .containsExactlyInAnyOrder(204, 404);
    }

    @Test
    void studentDeletionAndClassDeletionCannotViolateTheClassForeignKey() throws Exception {
        Long classId = student.getClassId();
        var result = race(
                auth(delete(studentPath()), director),
                auth(delete("/api/v1/academies/me/classes/" + classId), director));
        assertThat(result.get(0)).isEqualTo(204);
        assertThat(result.get(1)).isIn(204, 409);
        assertThat(students.findById(student.getId()).orElseThrow().getClassId())
                .isNull();
    }
}
