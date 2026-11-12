package com.pulseport.datarights;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseport.audit.Audited;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PlatformTime;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.OutputStream;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * The member's copy of their own data (spec 12.1, GET /me/data-export): account, profile and
 * consents, memberships, every log, badges, visits, transfers, Buddy chats, recaps and usage,
 * notifications and deletion requests, as JSON or one XLSX sheet per table, with the body parts and
 * exercises of the workouts (D91). Sleep times are included in full: this is the member's own data
 * (D14 limits only what staff see).
 *
 * <p>Rows are selected by the member's own id from the JWT only (D4). Password hashes are never
 * exported. {@link #prepare} audits the download before the file is written.</p>
 */
@Service
@RequiredArgsConstructor
public class MemberDataExportService {

    /** A table of the member's data and the column that holds the member's id. */
    record MemberTable(String name, String key, String memberColumn) {}

    static final List<MemberTable> TABLES = List.of(
            new MemberTable("users", "id", "id"),
            new MemberTable("member_profiles", "user_id", "user_id"),
            new MemberTable("member_memberships", "id", "member_id"),
            new MemberTable("daily_health_logs", "id", "member_id"),
            new MemberTable("workout_logs", "id", "member_id"),
            new MemberTable("weight_logs", "id", "member_id"),
            new MemberTable("member_badges", "id", "member_id"),
            new MemberTable("attendance", "id", "member_id"),
            new MemberTable("member_branch_transfers", "id", "member_id"),
            new MemberTable("ai_messages", "id", "member_id"),
            new MemberTable("ai_weekly_recaps", "id", "member_id"),
            new MemberTable("member_reports", "id", "member_id"),
            new MemberTable("ai_usage_daily", "id", "member_id"),
            new MemberTable("notifications", "id", "user_id"),
            new MemberTable("account_deletion_requests", "id", "member_id"));

    /** Rows without a member column of their own, read through the member's rows of another table. */
    record JoinedTable(String name, List<String> columns, String sql) {}

    /** The body parts and exercises of the member's workouts (D91); effort is a column of workout_logs. */
    static final List<JoinedTable> JOINED = List.of(
            new JoinedTable("workout_log_body_parts", List.of("workout_log_id", "body_part"),
                    "SELECT b.workout_log_id, b.body_part FROM workout_log_body_parts b JOIN workout_logs w ON w.id = b.workout_log_id "
                            + "WHERE w.member_id = ? ORDER BY b.workout_log_id, b.body_part"),
            new JoinedTable("workout_log_exercises",
                    List.of("workout_log_id", "position", "exercise_id", "exercise_name", "sets", "reps", "weight_kg"),
                    "SELECT e.workout_log_id, e.position, e.exercise_id, x.name, e.sets, e.reps, e.weight_kg FROM workout_log_exercises e "
                            + "JOIN workout_logs w ON w.id = e.workout_log_id JOIN exercises x ON x.id = e.exercise_id "
                            + "WHERE w.member_id = ? ORDER BY e.workout_log_id, e.position"));

    public record MemberExport(Long memberId, Long gymId, String memberCode, String gymName, ExportFormat format,
                               Instant exportedAt, String fileName) {}

    private final UserRepository userRepository;
    private final GymRepository gymRepository;
    private final TableReader tableReader;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Transactional
    @Audited(action = "MEMBER_DATA_EXPORTED", targetType = "USER", targetId = "#result.memberId()", gymId = "#result.gymId()",
            details = "{format: #result.format().name()}")
    public MemberExport prepare(ExportFormat format) {
        User member = userRepository.findById(TenantContext.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Member not found"));
        String gymName = gymRepository.findById(member.getGymId()).map(Gym::getName).orElse("");
        String code = member.getUserCode() != null ? member.getUserCode() : "member-" + member.getId();
        String fileName = ("syno-" + code + "-my-data-" + PlatformTime.today(clock) + "." + format.extension())
                .toLowerCase(Locale.ROOT);
        return new MemberExport(member.getId(), member.getGymId(), member.getUserCode(), gymName, format,
                Instant.now(clock), fileName);
    }

    /** Writes the file to {@code out} (not closed here). */
    public void write(MemberExport export, OutputStream out) throws IOException {
        if (export.format() == ExportFormat.XLSX) {
            TableWorkbook workbook = new TableWorkbook(out);
            for (MemberTable table : TABLES) {
                TableWorkbook.Sheet sheet = workbook.sheet(table.name(), tableReader.columns(table.name()));
                tableReader.forEachRow(table.name(), table.key(), table.memberColumn(), export.memberId(), sheet::row);
                sheet.finish();
            }
            for (JoinedTable table : JOINED) {
                TableWorkbook.Sheet sheet = workbook.sheet(table.name(), table.columns());
                tableReader.forEachQueryRow(table.sql(), table.columns().size(), sheet::row, export.memberId());
                sheet.finish();
            }
            workbook.finish();
            return;
        }
        try (JsonGenerator json = objectMapper.getFactory().createGenerator(out)) {
            json.disable(JsonGenerator.Feature.AUTO_CLOSE_TARGET);
            json.useDefaultPrettyPrinter();
            json.writeStartObject();
            json.writeStringField("exportedAt", export.exportedAt().toString());
            json.writeStringField("gym", export.gymName());
            json.writeStringField("memberCode", export.memberCode());
            json.writeObjectFieldStart("tables");
            for (MemberTable table : TABLES) {
                List<String> columns = tableReader.columns(table.name());
                json.writeArrayFieldStart(table.name());
                tableReader.forEachRow(table.name(), table.key(), table.memberColumn(), export.memberId(),
                        values -> object(json, columns, values));
                json.writeEndArray();
            }
            for (JoinedTable table : JOINED) {
                json.writeArrayFieldStart(table.name());
                tableReader.forEachQueryRow(table.sql(), table.columns().size(), values -> object(json, table.columns(), values),
                        export.memberId());
                json.writeEndArray();
            }
            json.writeEndObject();
            json.writeEndObject();
        }
    }

    private static void object(JsonGenerator json, List<String> columns, List<Object> values) throws IOException {
        json.writeStartObject();
        for (int i = 0; i < columns.size(); i++) {
            json.writeFieldName(columns.get(i));
            json.writePOJO(values.get(i));
        }
        json.writeEndObject();
    }
}
