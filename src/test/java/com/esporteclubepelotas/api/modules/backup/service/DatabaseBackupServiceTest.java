package com.esporteclubepelotas.api.modules.backup.service;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseBackupServiceTest {

    @Test
    void parsePostgresJdbcUrl_extractsHostPortDbAndSslMode() {
        DatabaseBackupService.PostgresTarget target = DatabaseBackupService.parsePostgresJdbcUrl(
                "jdbc:postgresql://postgres:5432/ecpelotas_prod?sslmode=require&connectTimeout=10"
        );

        assertEquals("postgres", target.host());
        assertEquals(5432, target.port());
        assertEquals("ecpelotas_prod", target.database());
        assertEquals("require", target.sslMode());
    }

    @Test
    void parsePostgresJdbcUrl_rejectsNonPostgresUrl() {
        assertThrows(
                BusinessException.class,
                () -> DatabaseBackupService.parsePostgresJdbcUrl("jdbc:h2:mem:testdb")
        );
    }

    @Test
    void packageAsZip_createsValidSingleEntryArchive() throws Exception {
        byte[] content = "PGDMP-TEST-DATA".getBytes(StandardCharsets.UTF_8);
        byte[] zipBytes = DatabaseBackupService.packageAsZip("ecpelotas_db.dump", content);

        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry = zis.getNextEntry();
            assertNotNull(entry);
            assertEquals("ecpelotas_db.dump", entry.getName());
            assertArrayEquals(content, zis.readAllBytes());
            assertNull(zis.getNextEntry());
        }
    }

    @Test
    void validateAttachmentSize_rejectsOversizedArchive() {
        assertDoesNotThrow(() -> DatabaseBackupService.validateAttachmentSize(1024));
        assertThrows(
                BusinessException.class,
                () -> DatabaseBackupService.validateAttachmentSize(DatabaseBackupService.MAX_ATTACHMENT_BYTES + 1)
        );
    }

    @Test
    void resolveDefaultTargetEmail_prioritizesConfiguredBackupEmailOverOwnerEmail() {
        assertEquals(
                "esporteclubepelotasadmin@gmail.com",
                DatabaseBackupService.resolveDefaultTargetEmail(
                        "esporteclubepelotasadmin@gmail.com",
                        "rtgranada@gmail.com"
                )
        );

        assertEquals(
                "rtgranada@gmail.com",
                DatabaseBackupService.resolveDefaultTargetEmail(
                        "",
                        "rtgranada@gmail.com"
                )
        );
    }
}
