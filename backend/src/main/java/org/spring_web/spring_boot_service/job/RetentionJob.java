package org.spring_web.spring_boot_service.job;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.spring_web.spring_boot_service.config.SssProperties;
import org.spring_web.spring_boot_service.entity.AsyncTask;
import org.spring_web.spring_boot_service.entity.AuditLog;
import org.spring_web.spring_boot_service.entity.FileObject;
import org.spring_web.spring_boot_service.mapper.AsyncTaskMapper;
import org.spring_web.spring_boot_service.mapper.AuditLogMapper;
import org.spring_web.spring_boot_service.mapper.FileObjectMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 数据保留期清理：把会无限增长的数据压到有界，防止库和磁盘被写满。
 *
 * <p>默认每天凌晨 03:17（Asia/Shanghai）执行，做四件事：</p>
 * <ol>
 *   <li>{@code audit_log}：超期的行先压缩归档成 gzip JSONL，再从库里删除——留痕不丢，但不再占库；</li>
 *   <li>{@code async_task}：AI 任务结果同样归档后删除；</li>
 *   <li>{@code notification}：超期通知直接清理；</li>
 *   <li>上传目录：删除不再被引用的文件（已删除版本 / 孤儿文件），并清掉文件已丢失的悬空记录。</li>
 * </ol>
 *
 * <p>删除一律走 JdbcTemplate 的物理删除：带 {@code @TableLogic} 的表用 Mapper 删只会把
 * {@code deleted} 置 1，行还留在表里，空间并不会释放。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RetentionJob {

    /** 一次归档最多取多少行，避免单次事务过大。 */
    private static final int BATCH_SIZE = 2000;
    /** 单次任务最多处理几个批次，避免长时间持锁。 */
    private static final int MAX_ROUNDS = 5;

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    /**
     * 仍被业务引用的文件：有效版本的提交物（单文件列 + 多文件清单）、题目附件、
     * 用户头像、答辩录音、答辩录像。少保护一处就会把还在用的文件删掉。
     */
    private static final String PROTECTED_FILE_SQL = """
            SELECT file_id FROM submission_version
             WHERE deleted = 0 AND status <> 'DELETED' AND file_id IS NOT NULL
            UNION SELECT svf.file_id FROM submission_version_file svf
              JOIN submission_version sv ON sv.id = svf.version_id
             WHERE svf.deleted = 0 AND sv.deleted = 0 AND sv.status <> 'DELETED'
            UNION SELECT file_id FROM topic_attachment WHERE file_id IS NOT NULL
            UNION SELECT avatar_file_id FROM sys_user WHERE avatar_file_id IS NOT NULL
            UNION SELECT audio_file_id FROM defense_answer WHERE audio_file_id IS NOT NULL
            UNION SELECT video_file_id FROM defense_session WHERE video_file_id IS NOT NULL
            """;

    private final AuditLogMapper auditLogMapper;
    private final AsyncTaskMapper asyncTaskMapper;
    private final FileObjectMapper fileObjectMapper;
    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final SssProperties properties;

    @Scheduled(cron = "${sss.retention.cron:0 17 3 * * *}", zone = "${sss.retention.zone:Asia/Shanghai}")
    public void run() {
        SssProperties.Retention retention = properties.getRetention();
        if (!retention.isEnabled()) {
            log.info("保留期清理已关闭，跳过");
            return;
        }
        try {
            int audits = archiveAuditLogs(retention.getAuditDays());
            int tasks = archiveAsyncTasks(retention.getTaskDays());
            int notices = deleteOldNotifications(retention.getNotificationDays());
            int files = cleanupFiles(retention.getFileDays(), retention.getMinFileAgeDays());
            int archives = pruneArchives(retention.getArchiveDays());
            log.info("保留期清理完成：审计归档 {} 条、任务归档 {} 条、通知清理 {} 条、文件清理 {} 个、归档文件清理 {} 个",
                    audits, tasks, notices, files, archives);
        } catch (Exception ex) {
            // 清理失败不影响主流程，明天还会再跑
            log.warn("保留期清理任务执行失败：{}", ex.getMessage(), ex);
        }
    }

    /** 审计日志：归档成 gzip 后物理删除。 */
    private int archiveAuditLogs(int keepDays) {
        LocalDateTime cutoff = cutoff(keepDays);
        int total = 0;
        for (int round = 0; round < MAX_ROUNDS; round++) {
            List<AuditLog> rows = auditLogMapper.selectList(new LambdaQueryWrapper<AuditLog>()
                    .lt(AuditLog::getCreatedAt, cutoff)
                    .orderByAsc(AuditLog::getId)
                    .last("limit " + BATCH_SIZE));
            if (rows.isEmpty()) {
                break;
            }
            List<Long> ids = new ArrayList<>(rows.size());
            for (AuditLog row : rows) {
                ids.add(row.getId());
            }
            writeArchive("audit-log", rows);
            jdbc.update("DELETE FROM audit_log WHERE id IN (:ids)", new MapSqlParameterSource("ids", ids));
            total += rows.size();
            if (rows.size() < BATCH_SIZE) {
                break;
            }
        }
        return total;
    }

    /** AI 任务结果：归档成 gzip 后物理删除。 */
    private int archiveAsyncTasks(int keepDays) {
        LocalDateTime cutoff = cutoff(keepDays);
        int total = 0;
        for (int round = 0; round < MAX_ROUNDS; round++) {
            List<AsyncTask> rows = asyncTaskMapper.selectList(new LambdaQueryWrapper<AsyncTask>()
                    .lt(AsyncTask::getCreatedAt, cutoff)
                    .orderByAsc(AsyncTask::getId)
                    .last("limit " + BATCH_SIZE));
            if (rows.isEmpty()) {
                break;
            }
            List<Long> ids = new ArrayList<>(rows.size());
            for (AsyncTask row : rows) {
                ids.add(row.getId());
            }
            writeArchive("async-task", rows);
            jdbc.update("DELETE FROM async_task WHERE id IN (:ids)", new MapSqlParameterSource("ids", ids));
            total += rows.size();
            if (rows.size() < BATCH_SIZE) {
                break;
            }
        }
        return total;
    }

    /** 站内通知不是留痕数据，超期直接清理。 */
    private int deleteOldNotifications(int keepDays) {
        return jdbc.update("DELETE FROM notification WHERE created_at < :cutoff",
                new MapSqlParameterSource("cutoff", cutoff(keepDays)));
    }

    /**
     * 上传文件回收：
     * <ul>
     *   <li>还被有效版本 / 附件 / 头像 / 录音引用的一律保留；</li>
     *   <li>超过保留期且无人引用的，删文件并删记录；</li>
     *   <li>盘上有、库里没有的孤儿文件，超过最短存活天数后删除；</li>
     *   <li>库里有、盘上已经没有的悬空记录，一并清掉。</li>
     * </ul>
     */
    private int cleanupFiles(int keepDays, int minAgeDays) {
        Path root = Paths.get(properties.getStorage().getLocalDir()).toAbsolutePath().normalize();
        if (!Files.isDirectory(root)) {
            return 0;
        }
        Set<Long> protectedIds = new HashSet<>(jdbc.queryForList(
                PROTECTED_FILE_SQL, new MapSqlParameterSource(), Long.class));
        LocalDateTime fileCutoff = cutoff(keepDays);
        Instant orphanCutoff = cutoff(minAgeDays).atZone(ZoneId.systemDefault()).toInstant();

        int removed = 0;
        Set<String> knownKeys = new HashSet<>();
        List<Long> dangling = new ArrayList<>();

        for (FileObject object : fileObjectMapper.selectList(new LambdaQueryWrapper<FileObject>())) {
            if (object.getObjectKey() == null) {
                continue;
            }
            knownKeys.add(object.getObjectKey());
            Path path = root.resolve(object.getObjectKey()).normalize();
            if (!path.startsWith(root)) {
                continue;
            }
            if (!Files.isRegularFile(path)) {
                // 文件已丢失：记录留着没有任何意义，超过最短存活期就清掉
                if (object.getCreatedAt() != null && object.getCreatedAt().isBefore(cutoff(minAgeDays))) {
                    dangling.add(object.getId());
                }
                continue;
            }
            if (protectedIds.contains(object.getId())) {
                continue;
            }
            if (object.getCreatedAt() == null || !object.getCreatedAt().isBefore(fileCutoff)) {
                continue;
            }
            try {
                Files.deleteIfExists(path);
                jdbc.update("DELETE FROM file_object WHERE id = :id", new MapSqlParameterSource("id", object.getId()));
                removed++;
            } catch (IOException ex) {
                log.warn("删除文件失败 {}：{}", path, ex.getMessage());
            }
        }

        // 盘上有、库里没有的孤儿文件
        try (Stream<Path> walk = Files.walk(root)) {
            List<Path> orphans = walk.filter(Files::isRegularFile)
                    .filter(path -> !knownKeys.contains(relativeKey(root, path)))
                    .toList();
            for (Path orphan : orphans) {
                try {
                    if (Files.getLastModifiedTime(orphan).toInstant().isBefore(orphanCutoff)) {
                        Files.deleteIfExists(orphan);
                        removed++;
                    }
                } catch (IOException ex) {
                    log.warn("删除孤儿文件失败 {}：{}", orphan, ex.getMessage());
                }
            }
        } catch (IOException ex) {
            log.warn("扫描上传目录失败：{}", ex.getMessage());
        }

        if (!dangling.isEmpty()) {
            jdbc.update("DELETE FROM file_object WHERE id IN (:ids)", new MapSqlParameterSource("ids", dangling));
        }
        return removed;
    }

    /** 归档文件本身也要有保留期，否则只是把问题从库里搬到磁盘。 */
    private int pruneArchives(int keepDays) {
        Path dir = Paths.get(properties.getRetention().getArchiveDir()).toAbsolutePath().normalize();
        if (!Files.isDirectory(dir)) {
            return 0;
        }
        Instant cutoff = cutoff(keepDays).atZone(ZoneId.systemDefault()).toInstant();
        int removed = 0;
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                try {
                    if (Files.getLastModifiedTime(file).toInstant().isBefore(cutoff)) {
                        Files.deleteIfExists(file);
                        removed++;
                    }
                } catch (IOException ex) {
                    log.warn("删除归档文件失败 {}：{}", file, ex.getMessage());
                }
            }
        } catch (IOException ex) {
            log.warn("扫描归档目录失败：{}", ex.getMessage());
        }
        return removed;
    }

    /** 把一批行写成 gzip JSONL 归档文件。 */
    private void writeArchive(String prefix, List<?> rows) {
        Path dir = Paths.get(properties.getRetention().getArchiveDir()).toAbsolutePath().normalize();
        Path file = dir.resolve(prefix + "-" + LocalDateTime.now().format(STAMP) + ".jsonl.gz");
        try {
            Files.createDirectories(dir);
            try (OutputStream out = new java.util.zip.GZIPOutputStream(Files.newOutputStream(file))) {
                for (Object row : rows) {
                    out.write(objectMapper.writeValueAsString(row).getBytes(StandardCharsets.UTF_8));
                    out.write('\n');
                }
            }
        } catch (IOException ex) {
            throw new IllegalStateException("写归档文件失败：" + file, ex);
        }
    }

    private LocalDateTime cutoff(int keepDays) {
        return LocalDateTime.now().minusDays(Math.max(keepDays, 0));
    }

    private String relativeKey(Path root, Path file) {
        return root.relativize(file).toString().replace('\\', '/');
    }
}
