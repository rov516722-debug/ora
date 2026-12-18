package com.ytclone.service;

import com.ytclone.dto.ApiDtos.ExternalLobInfoDto;
import com.ytclone.entity.Video;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.Types;

/**
 * Oracle Database External LOB (BFILE) integration service.
 *
 * Uses Oracle DIRECTORY objects (YT_VIDEOS_DIR, YT_THUMBS_DIR), BFILENAME(),
 * and DBMS_LOB (FILEEXISTS, GETLENGTH, FILEOPEN, READ, FILECLOSE) when connected
 * to Oracle Database, with automatic local filesystem fallback on H2 (dev/test).
 */
@Service
public class OracleExternalLobService {

    private static final Logger log = LoggerFactory.getLogger(OracleExternalLobService.class);

    public static final String VIDEOS_DIR_ALIAS = "YT_VIDEOS_DIR";
    public static final String THUMBS_DIR_ALIAS = "YT_THUMBS_DIR";

    private final DataSource dataSource;
    private final JdbcTemplate jdbcTemplate;
    private final FileStorageService fileStorageService;

    @Value("${app.oracle.bfile.videos-dir:/opt/oracle/ytclone_lobs/videos}")
    private String oracleVideosOsPath;

    @Value("${app.oracle.bfile.thumbs-dir:/opt/oracle/ytclone_lobs/thumbnails}")
    private String oracleThumbsOsPath;

    private boolean oracleDatabase = false;
    private String databaseEngine = "Unknown";

    public OracleExternalLobService(
            DataSource dataSource,
            JdbcTemplate jdbcTemplate,
            FileStorageService fileStorageService
    ) {
        this.dataSource = dataSource;
        this.jdbcTemplate = jdbcTemplate;
        this.fileStorageService = fileStorageService;
    }

    @PostConstruct
    public void initialize() {
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            String product = meta.getDatabaseProductName();
            String version = meta.getDatabaseProductVersion();
            this.databaseEngine = product + (version != null && !version.isBlank() ? " (" + version.split("\\R")[0] + ")" : "");
            this.oracleDatabase = product != null && product.toLowerCase().contains("oracle");
        } catch (Exception ex) {
            log.warn("Could not inspect database metadata: {}", ex.getMessage());
        }

        if (oracleDatabase) {
            ensureOracleBfileColumns();
            ensureOracleDirectories();
            log.info("Oracle External LOB (BFILE) mode ACTIVE — directories: {}, {}", VIDEOS_DIR_ALIAS, THUMBS_DIR_ALIAS);
        } else {
            log.info("Non-Oracle database detected ({}). External LOB metadata tracked with local filesystem fallback.", databaseEngine);
        }
    }

    public boolean isOracleDatabase() {
        return oracleDatabase;
    }

    public String getDatabaseEngine() {
        return databaseEngine;
    }

    /**
     * Attaches an Oracle External LOB (BFILE) locator to VIDEOS.VIDEO_BFILE via BFILENAME().
     */
    public void attachVideoBfile(Long videoId, String fileName) {
        if (!oracleDatabase || videoId == null || fileName == null || fileName.isBlank()) {
            return;
        }
        try {
            jdbcTemplate.update(
                    "UPDATE VIDEOS SET VIDEO_BFILE = BFILENAME(?, ?) WHERE ID = ?",
                    VIDEOS_DIR_ALIAS, fileName, videoId
            );
        } catch (Exception ex) {
            log.warn("Failed to attach VIDEO_BFILE for video {}: {}", videoId, ex.getMessage());
        }
    }

    /**
     * Attaches an Oracle External LOB (BFILE) locator to VIDEOS.THUMBNAIL_BFILE via BFILENAME().
     */
    public void attachThumbnailBfile(Long videoId, String fileName) {
        if (!oracleDatabase || videoId == null || fileName == null || fileName.isBlank()) {
            return;
        }
        try {
            jdbcTemplate.update(
                    "UPDATE VIDEOS SET THUMBNAIL_BFILE = BFILENAME(?, ?) WHERE ID = ?",
                    THUMBS_DIR_ALIAS, fileName, videoId
            );
        } catch (Exception ex) {
            log.warn("Failed to attach THUMBNAIL_BFILE for video {}: {}", videoId, ex.getMessage());
        }
    }

    /**
     * Inspects External LOB metadata using Oracle DBMS_LOB.FILEEXISTS and DBMS_LOB.GETLENGTH
     * when running on Oracle, or local FileStorageService metadata when on H2.
     */
    public ExternalLobInfoDto inspectVideoLob(Video video) {
        if (!video.isLocalFile()) {
            return new ExternalLobInfoDto(
                    video.getId(),
                    video.getTitle(),
                    "EXTERNAL_URL",
                    oracleDatabase,
                    null,
                    video.getVideoSource(),
                    true,
                    0L
            );
        }

        String dirAlias = video.getLobDirectory() != null ? video.getLobDirectory() : VIDEOS_DIR_ALIAS;
        String fileName = video.getVideoSource();
        boolean exists = false;
        long size = video.getLobFileSize();

        if (oracleDatabase) {
            try {
                BfileStats stats = queryOracleBfileStats(video.getId());
                if (stats != null) {
                    exists = stats.exists();
                    if (stats.length() > 0) {
                        size = stats.length();
                    }
                }
            } catch (Exception ex) {
                log.debug("DBMS_LOB inspection fallback for video {}: {}", video.getId(), ex.getMessage());
            }
        }

        if (!exists || size <= 0) {
            try {
                Path path = fileStorageService.resolveVideo(fileName);
                if (Files.exists(path)) {
                    exists = true;
                    size = Files.size(path);
                }
            } catch (Exception ignored) {
            }
        }

        return new ExternalLobInfoDto(
                video.getId(),
                video.getTitle(),
                video.getStorageType() != null ? video.getStorageType() : "ORACLE_BFILE",
                oracleDatabase,
                dirAlias,
                fileName,
                exists,
                size
        );
    }

    /**
     * Reads a byte chunk directly from Oracle VIDEO_BFILE via DBMS_LOB.FILEOPEN / READ / FILECLOSE.
     */
    public byte[] readVideoBfileChunk(Long videoId, long offsetZeroBased, int length) {
        if (!oracleDatabase || length <= 0 || length > 32767) {
            return null;
        }
        String plsql = """
                DECLARE
                    v_bfile  BFILE;
                    v_amt    INTEGER := ?;
                    v_offset INTEGER := ?;
                    v_buf    RAW(32767);
                BEGIN
                    SELECT VIDEO_BFILE INTO v_bfile FROM VIDEOS WHERE ID = ?;
                    IF v_bfile IS NOT NULL AND DBMS_LOB.FILEEXISTS(v_bfile) = 1 THEN
                        DBMS_LOB.FILEOPEN(v_bfile, DBMS_LOB.FILE_READONLY);
                        BEGIN
                            DBMS_LOB.READ(v_bfile, v_amt, v_offset, v_buf);
                        EXCEPTION
                            WHEN NO_DATA_FOUND THEN v_buf := NULL;
                        END;
                        DBMS_LOB.FILECLOSE(v_bfile);
                        ? := v_buf;
                    ELSE
                        ? := NULL;
                    END IF;
                END;
                """;
        try (Connection conn = dataSource.getConnection();
             CallableStatement cs = conn.prepareCall(plsql)) {
            cs.setInt(1, length);
            cs.setLong(2, offsetZeroBased + 1);
            cs.setLong(3, videoId);
            cs.registerOutParameter(4, Types.VARBINARY);
            cs.registerOutParameter(5, Types.VARBINARY);
            cs.execute();
            return cs.getBytes(4);
        } catch (Exception ex) {
            log.debug("Oracle BFILE chunk read fallback for video {}: {}", videoId, ex.getMessage());
            return null;
        }
    }

    private BfileStats queryOracleBfileStats(Long videoId) {
        String sql = """
                SELECT
                    CASE WHEN VIDEO_BFILE IS NOT NULL THEN DBMS_LOB.FILEEXISTS(VIDEO_BFILE) ELSE 0 END AS FILE_EXISTS,
                    CASE WHEN VIDEO_BFILE IS NOT NULL AND DBMS_LOB.FILEEXISTS(VIDEO_BFILE) = 1 THEN DBMS_LOB.GETLENGTH(VIDEO_BFILE) ELSE 0 END AS FILE_LEN
                FROM VIDEOS
                WHERE ID = ?
                """;
        return jdbcTemplate.query(sql, rs -> {
            if (rs.next()) {
                return new BfileStats(rs.getInt("FILE_EXISTS") == 1, rs.getLong("FILE_LEN"));
            }
            return null;
        }, videoId);
    }

    private void ensureOracleBfileColumns() {
        addOracleColumnIfMissing("VIDEO_BFILE", "BFILE");
        addOracleColumnIfMissing("THUMBNAIL_BFILE", "BFILE");
    }

    private void addOracleColumnIfMissing(String columnName, String columnType) {
        try {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM USER_TAB_COLUMNS WHERE TABLE_NAME = 'VIDEOS' AND COLUMN_NAME = ?",
                    Integer.class,
                    columnName
            );
            if (count != null && count == 0) {
                jdbcTemplate.execute("ALTER TABLE VIDEOS ADD (" + columnName + " " + columnType + ")");
                log.info("Added Oracle External LOB column VIDEOS.{} ({})", columnName, columnType);
            }
        } catch (Exception ex) {
            log.warn("Could not verify/add Oracle BFILE column {}: {}", columnName, ex.getMessage());
        }
    }

    private void ensureOracleDirectories() {
        createDirectorySafely(VIDEOS_DIR_ALIAS, oracleVideosOsPath);
        createDirectorySafely(THUMBS_DIR_ALIAS, oracleThumbsOsPath);
    }

    private void createDirectorySafely(String alias, String osPath) {
        try {
            String safePath = osPath.replace("'", "''");
            jdbcTemplate.execute("CREATE OR REPLACE DIRECTORY " + alias + " AS '" + safePath + "'");
        } catch (Exception ex) {
            log.info("Skipped auto-creating Oracle DIRECTORY {} (create via DBA using oracle-schema.sql if needed): {}",
                    alias, ex.getMessage());
        }
    }

    private record BfileStats(boolean exists, long length) {}
}
