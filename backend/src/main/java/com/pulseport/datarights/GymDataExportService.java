package com.pulseport.datarights;

import com.pulseport.audit.Audited;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PlatformTime;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.GymStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * The Platform Admin's full export of one gym (spec 4.9 step 2, GET /platform/gyms/{id}/export): a
 * ZIP with one XLSX per table ({@code 00-gym.xlsx}, {@code 01-branches.xlsx}, ...) and a
 * README.txt with row counts. Password hashes and the branch QR secret are left out; session,
 * password-link and OTP tables are not exported. Taken before a deletion is scheduled; a gym whose
 * data was already purged has nothing left to export (422).
 */
@Service
@RequiredArgsConstructor
public class GymDataExportService {

    public record GymExport(Long gymId, String gymCode, String gymName, Instant exportedAt, String fileName) {}

    private final GymRepository gymRepository;
    private final TableReader tableReader;
    private final Clock clock;

    @Transactional
    @Audited(action = "GYM_DATA_EXPORTED", targetType = "GYM", targetId = "#gymId", gymId = "#gymId")
    public GymExport prepare(Long gymId) {
        Gym gym = gymRepository.findById(gymId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));
        if (gym.getStatus() == GymStatus.DELETED) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "The data of this gym has been deleted");
        }
        String scope = gym.getGymCode() != null ? gym.getGymCode() : "gym-" + gym.getId();
        String fileName = ("pulseport-" + scope + "-export-" + PlatformTime.today(clock) + ".zip").toLowerCase(Locale.ROOT);
        return new GymExport(gym.getId(), gym.getGymCode(), gym.getName(), Instant.now(clock), fileName);
    }

    /** Streams the ZIP to {@code out} (finished, not closed). */
    public void write(GymExport export, OutputStream out) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8);
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("gyms", table(zip, "00-gym.xlsx", "gyms", "id", "id", export.gymId()));
        List<TenantTables.TenantTable> tables = TenantTables.exportOrder();
        for (int i = 0; i < tables.size(); i++) {
            TenantTables.TenantTable t = tables.get(i);
            counts.put(t.name(), table(zip, "%02d-%s.xlsx".formatted(i + 1, t.name()), t.name(), t.key(), "gym_id", export.gymId()));
        }
        zip.putNextEntry(new ZipEntry("README.txt"));
        StringBuilder readme = new StringBuilder()
                .append("PulsePort data export\n")
                .append("Gym: ").append(export.gymName()).append(" (").append(export.gymCode()).append(")\n")
                .append("Exported at (UTC): ").append(export.exportedAt()).append("\n\n")
                .append("One spreadsheet per table; timestamps are UTC (ISO-8601). Password hashes and QR secrets are not included.\n\n")
                .append("Rows per table:\n");
        counts.forEach((name, n) -> readme.append("  ").append(name).append(": ").append(n).append('\n'));
        zip.write(readme.toString().getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
        zip.finish();
    }

    private long table(ZipOutputStream zip, String entry, String table, String key, String filterColumn, long gymId)
            throws IOException {
        zip.putNextEntry(new ZipEntry(entry));
        TableWorkbook workbook = new TableWorkbook(zip);
        TableWorkbook.Sheet sheet = workbook.sheet(table, tableReader.columns(table));
        long rows = tableReader.forEachRow(table, key, filterColumn, gymId, sheet::row);
        sheet.finish();
        workbook.finish();
        zip.closeEntry();
        return rows;
    }
}
