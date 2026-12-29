package com.codeguard.analysis;

import com.codeguard.analysis.AnalysisModels.SourceFile;
import com.codeguard.common.ApiException;
import com.codeguard.common.CodeGuardProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SafeZipExtractorTest {

    @TempDir
    Path tempDir;

    private CodeGuardProperties properties;
    private SafeZipExtractor extractor;

    @BeforeEach
    void setUp() {
        properties = new CodeGuardProperties();
        properties.getAnalysis().setTempDir(tempDir.toString());
        properties.getAnalysis().setMaxFileSizeKb(4); // 4 KB limit for testing oversized files
        properties.getAnalysis().setMaxFiles(100);
        properties.getAnalysis().setMaxUploadSizeMb(5);
        extractor = new SafeZipExtractor(properties, new LanguageDetector());
    }

    @Test
    void extractsValidZipWithSourceFiles() throws Exception {
        byte[] zip = createDeflatedZip(Map.of(
                "src/Main.java", "public class Main {\n  public static void main(String[] args) {}\n}\n",
                "app/helper.py", "def add(a, b):\n    return a + b\n"
        ));

        List<SourceFile> files = extractor.extractZipToWorkspace(new ByteArrayInputStream(zip), tempDir);

        assertThat(files).hasSize(2);
        assertThat(files).extracting(SourceFile::path)
                .containsExactlyInAnyOrder("src/Main.java", "app/helper.py");
        SourceFile javaFile = files.stream().filter(f -> f.path().equals("src/Main.java")).findFirst().orElseThrow();
        assertThat(javaFile.language()).isEqualTo("Java");
        assertThat(javaFile.lineCount()).isGreaterThanOrEqualTo(3);
    }

    @Test
    void rejectsZipSlipPathTraversal() throws Exception {
        byte[] zip = createDeflatedZip(Map.of(
                "../evil.txt", "malicious payload"
        ));

        assertThatThrownBy(() -> extractor.extractZipToWorkspace(new ByteArrayInputStream(zip), tempDir))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("unsafe path traversal");
    }

    @Test
    void rejectsNestedZipSlipPathTraversal() throws Exception {
        byte[] zip = createDeflatedZip(Map.of(
                "src/../../etc/passwd", "root:x:0:0"
        ));

        assertThatThrownBy(() -> extractor.extractZipToWorkspace(new ByteArrayInputStream(zip), tempDir))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("unsafe path traversal");
    }

    @Test
    void skipsMacOsMetadataEntries() throws Exception {
        byte[] zip = createDeflatedZip(Map.of(
                "__MACOSX/._Main.java", "metadata",
                ".DS_Store", "finder-data",
                "src/.DS_Store", "nested-finder-data",
                "src/Main.java", "class Main {}"
        ));

        List<SourceFile> files = extractor.extractZipToWorkspace(new ByteArrayInputStream(zip), tempDir);

        assertThat(files).hasSize(1);
        assertThat(files.get(0).path()).isEqualTo("src/Main.java");
    }

    @Test
    void skipsBinaryFilesByExtensionAndContent() throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            writeDeflatedEntry(zos, "assets/logo.png", "not-really-png".getBytes(StandardCharsets.UTF_8));
            writeDeflatedEntry(zos, "data/blob.dat", new byte[]{0x01, 0x00, 0x02, 0x00, 0x03});
            writeDeflatedEntry(zos, "src/Service.java", "class Service {}".getBytes(StandardCharsets.UTF_8));
        }

        List<SourceFile> files = extractor.extractZipToWorkspace(new ByteArrayInputStream(baos.toByteArray()), tempDir);

        assertThat(files).hasSize(1);
        assertThat(files.get(0).path()).isEqualTo("src/Service.java");
    }

    @Test
    void skipsOversizedSingleFileWithoutAbortingScan() throws Exception {
        String oversizedContent = "x".repeat(8 * 1024); // 8 KB > 4 KB limit
        byte[] zip = createDeflatedZip(Map.of(
                "src/HugeGenerated.java", oversizedContent,
                "src/Valid.java", "public class Valid {}"
        ));

        List<SourceFile> files = extractor.extractZipToWorkspace(new ByteArrayInputStream(zip), tempDir);

        assertThat(files).hasSize(1);
        assertThat(files.get(0).path()).isEqualTo("src/Valid.java");
    }

    @Test
    void rejectsEmptyArchive() throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            // No entries
        }

        assertThatThrownBy(() -> extractor.extractZipToWorkspace(new ByteArrayInputStream(baos.toByteArray()), tempDir))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("no analyzable text/source files");
    }

    @Test
    void supportsStoredEntryZipCompatibility() throws Exception {
        byte[] storedContent = "public class StoredClass {\n  int x = 42;\n}\n".getBytes(StandardCharsets.UTF_8);
        CRC32 crc = new CRC32();
        crc.update(storedContent);

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            ZipEntry storedEntry = new ZipEntry("src/StoredClass.java");
            storedEntry.setMethod(ZipEntry.STORED);
            storedEntry.setSize(storedContent.length);
            storedEntry.setCompressedSize(storedContent.length);
            storedEntry.setCrc(crc.getValue());
            zos.putNextEntry(storedEntry);
            zos.write(storedContent);
            zos.closeEntry();
        }

        List<SourceFile> files = extractor.extractZipToWorkspace(new ByteArrayInputStream(baos.toByteArray()), tempDir);

        assertThat(files).hasSize(1);
        assertThat(files.get(0).path()).isEqualTo("src/StoredClass.java");
        assertThat(files.get(0).content()).contains("int x = 42;");
    }

    private byte[] createDeflatedZip(Map<String, String> entries) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            for (Map.Entry<String, String> e : entries.entrySet()) {
                writeDeflatedEntry(zos, e.getKey(), e.getValue().getBytes(StandardCharsets.UTF_8));
            }
        }
        return baos.toByteArray();
    }

    private void writeDeflatedEntry(ZipOutputStream zos, String name, byte[] data) throws Exception {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(data);
        zos.closeEntry();
    }
}
