package com.codeguard.analysis;

import com.codeguard.analysis.AnalysisModels.SourceFile;
import com.codeguard.common.ApiException;
import com.codeguard.common.CodeGuardProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

@Component
public class SafeZipExtractor {

    private static final Logger log = LoggerFactory.getLogger(SafeZipExtractor.class);

    private final CodeGuardProperties properties;
    private final LanguageDetector languageDetector;

    public SafeZipExtractor(CodeGuardProperties properties, LanguageDetector languageDetector) {
        this.properties = properties;
        this.languageDetector = languageDetector;
    }

    public Path createTempWorkspace() {
        try {
            Path baseDir = Path.of(properties.getAnalysis().getTempDir()).toAbsolutePath().normalize();
            Files.createDirectories(baseDir);
            Path workspace = baseDir.resolve("scan-" + UUID.randomUUID());
            Files.createDirectories(workspace);
            return workspace;
        } catch (IOException e) {
            throw ApiException.badRequest("Failed to create analysis workspace: " + e.getMessage());
        }
    }

    public List<SourceFile> extractZipToWorkspace(InputStream zipInputStream, Path targetDir) {
        int maxFiles = Math.max(1, properties.getAnalysis().getMaxFiles());
        long maxSingleFileBytes = Math.max(1024L, properties.getAnalysis().getMaxFileSizeKb() * 1024L);
        long maxUploadBytes = Math.max(1024L * 1024L, properties.getAnalysis().getMaxUploadSizeMb() * 1024L * 1024L);
        long maxTotalBytes = Math.max(1024L * 1024L, maxUploadBytes * 4L);

        Path normalizedTarget = targetDir.toAbsolutePath().normalize();
        List<SourceFile> extractedFiles = new ArrayList<>();
        long totalBytesRead = 0L;
        int fileCount = 0;

        Path tempZip = null;
        try {
            // Spool to a temp file so we can read via ZipFile (central directory),
            // avoiding ZipInputStream's "only DEFLATED entries can have EXT descriptor" error.
            tempZip = Files.createTempFile(normalizedTarget, "upload-", ".zip");
            copyBounded(zipInputStream, tempZip, maxUploadBytes);

            try (ZipFile zipFile = new ZipFile(tempZip.toFile(), StandardCharsets.UTF_8)) {
                Enumeration<? extends ZipEntry> entries = zipFile.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    String rawName = entry.getName();
                    if (rawName == null || rawName.isBlank()) {
                        continue;
                    }

                    // Normalize separators and reject absolute paths or traversal segments
                    String cleanName = rawName.replace('\\', '/');
                    if (cleanName.startsWith("/") || cleanName.contains("../") || cleanName.equals("..")) {
                        throw ApiException.badRequest("ZIP archive contains unsafe path traversal entry: " + rawName);
                    }

                    // Skip macOS Finder metadata entries
                    if (cleanName.startsWith("__MACOSX/") || cleanName.endsWith("/.DS_Store") || cleanName.equals(".DS_Store")) {
                        continue;
                    }

                    Path resolved = normalizedTarget.resolve(cleanName).normalize();
                    if (!resolved.startsWith(normalizedTarget)) {
                        throw ApiException.badRequest("ZIP Slip detected for entry: " + rawName);
                    }

                    // Reject symlink-like entries if the resolved path already exists as a symlink
                    if (Files.exists(resolved) && Files.isSymbolicLink(resolved)) {
                        throw ApiException.badRequest("ZIP archive contains disallowed symlink entry: " + rawName);
                    }

                    if (entry.isDirectory()) {
                        continue;
                    }

                    if (languageDetector.isExcludedPath(cleanName)) {
                        continue;
                    }

                    // Skip oversized single text files instead of aborting the entire repository scan
                    if (entry.getSize() > maxSingleFileBytes) {
                        log.debug("Skipping oversized file {} ({} bytes > {} bytes)", cleanName, entry.getSize(), maxSingleFileBytes);
                        continue;
                    }

                    if (fileCount >= maxFiles) {
                        log.warn("Reached max analyzable file limit ({}); skipping remaining entries in archive", maxFiles);
                        break;
                    }

                    byte[] contentBytes;
                    try (InputStream entryStream = zipFile.getInputStream(entry)) {
                        contentBytes = readEntryBoundedOrSkip(entryStream, maxSingleFileBytes);
                    }
                    if (contentBytes == null) {
                        log.debug("Skipping file exceeding single-file size limit: {}", cleanName);
                        continue;
                    }

                    totalBytesRead += contentBytes.length;
                    if (totalBytesRead > maxTotalBytes) {
                        throw ApiException.badRequest("ZIP archive exceeds maximum uncompressed size limit");
                    }

                    if (languageDetector.isBinaryContent(contentBytes)) {
                        continue;
                    }

                    String content = new String(contentBytes, StandardCharsets.UTF_8);
                    String language = languageDetector.detect(cleanName);
                    int lineCount = countLines(content);

                    Files.createDirectories(resolved.getParent());
                    if (Files.exists(resolved.getParent()) && Files.isSymbolicLink(resolved.getParent())) {
                        throw ApiException.badRequest("Unsafe symlink parent directory detected for: " + rawName);
                    }
                    Files.write(resolved, contentBytes);

                    extractedFiles.add(new SourceFile(cleanName, content, language, lineCount));
                    fileCount++;
                }
            }
        } catch (ApiException e) {
            throw e;
        } catch (IOException e) {
            throw ApiException.badRequest("Invalid or unreadable ZIP archive: " + e.getMessage());
        } finally {
            if (tempZip != null) {
                try {
                    Files.deleteIfExists(tempZip);
                } catch (IOException ignored) {
                }
            }
        }

        if (extractedFiles.isEmpty()) {
            throw ApiException.badRequest("ZIP archive contained no analyzable text/source files");
        }
        return extractedFiles;
    }

    public List<SourceFile> extractAndLoad(InputStream zipInputStream) {
        Path workspace = createTempWorkspace();
        try {
            return extractZipToWorkspace(zipInputStream, workspace);
        } finally {
            cleanup(workspace);
        }
    }

    public void cleanup(Path directory) {
        if (directory == null || !Files.exists(directory)) {
            return;
        }
        try {
            Files.walkFileTree(directory, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    Files.deleteIfExists(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                    Files.deleteIfExists(dir);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            log.warn("Failed to clean up temp directory {}: {}", directory, e.getMessage());
        }
    }

    private void copyBounded(InputStream in, Path target, long maxBytes) throws IOException {
        try (OutputStream out = Files.newOutputStream(target)) {
            byte[] buffer = new byte[8192];
            long total = 0L;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw ApiException.badRequest("ZIP archive exceeds maximum upload size limit");
                }
                out.write(buffer, 0, read);
            }
        }
    }

    private byte[] readEntryBoundedOrSkip(InputStream is, long maxBytes) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        long total = 0L;
        int read;
        while ((read = is.read(buffer)) != -1) {
            total += read;
            if (total > maxBytes) {
                return null;
            }
            baos.write(buffer, 0, read);
        }
        return baos.toByteArray();
    }

    public static int countLines(String content) {
        if (content == null || content.isEmpty()) {
            return 0;
        }
        int lines = 1;
        for (int i = 0; i < content.length(); i++) {
            if (content.charAt(i) == '\n') {
                lines++;
            }
        }
        return lines;
    }
}
