package com.ceos24.autedi.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.*;
import java.sql.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StudentMutationMigrationTest {
    @Test
    void addsNullableMutationFieldsWithoutRewritingExistingStudentsOrMemos() throws Exception {
        try (var db = DriverManager.getConnection(
                        "jdbc:h2:mem:student_mutations_" + UUID.randomUUID() + ";MODE=MySQL");
                var sql = db.createStatement()) {
            sql.execute("create table students(id bigint primary key,name varchar(50))");
            sql.execute(
                    "create table student_memos(id bigint primary key,student_id bigint,content varchar(1000),created_at timestamp)");
            sql.execute("insert into students values(1,'existing')");
            sql.execute("insert into student_memos values(1,1,'existing memo',timestamp '2026-11-01 12:00:00')");
            var ddl = Files.readString(Path.of("infra/db/2026-11-29_student_memo_mutations.sql"))
                    .replaceAll("(?m)^\\s*--.*$", "");
            for (String command : ddl.split(";")) if (!command.isBlank()) sql.execute(command);
            try (var rows = sql.executeQuery("select name,deleted_at from students where id=1")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).isEqualTo("existing");
                assertThat(rows.getObject(2)).isNull();
            }
            try (var rows =
                    sql.executeQuery("select content,created_at,updated_at,deleted_at from student_memos where id=1")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).isEqualTo("existing memo");
                assertThat(rows.getTimestamp(2)).isEqualTo(Timestamp.valueOf("2026-11-01 12:00:00"));
                assertThat(rows.getObject(3)).isNull();
                assertThat(rows.getObject(4)).isNull();
            }
        }
    }
}
