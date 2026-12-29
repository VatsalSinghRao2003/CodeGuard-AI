package com.codeguard.analysis;

import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
public class LanguageDetector {

    private static final Map<String, String> EXTENSION_MAP = Map.ofEntries(
            Map.entry(".java", "Java"),
            Map.entry(".kt", "Kotlin"),
            Map.entry(".kts", "Kotlin"),
            Map.entry(".py", "Python"),
            Map.entry(".js", "JavaScript"),
            Map.entry(".jsx", "JavaScript"),
            Map.entry(".mjs", "JavaScript"),
            Map.entry(".cjs", "JavaScript"),
            Map.entry(".ts", "TypeScript"),
            Map.entry(".tsx", "TypeScript"),
            Map.entry(".sql", "SQL"),
            Map.entry(".yaml", "YAML"),
            Map.entry(".yml", "YAML"),
            Map.entry(".properties", "Properties"),
            Map.entry(".json", "JSON"),
            Map.entry(".xml", "XML"),
            Map.entry(".go", "Go"),
            Map.entry(".rs", "Rust"),
            Map.entry(".rb", "Ruby"),
            Map.entry(".php", "PHP"),
            Map.entry(".cs", "C#"),
            Map.entry(".c", "C"),
            Map.entry(".h", "C"),
            Map.entry(".cpp", "C++"),
            Map.entry(".hpp", "C++"),
            Map.entry(".sh", "Shell"),
            Map.entry(".bash", "Shell"),
            Map.entry(".md", "Markdown"),
            Map.entry(".html", "HTML"),
            Map.entry(".htm", "HTML"),
            Map.entry(".css", "CSS"),
            Map.entry(".scss", "CSS"),
            Map.entry(".tf", "Terraform"),
            Map.entry(".toml", "TOML"),
            Map.entry(".env", "Properties"),
            Map.entry(".ini", "Properties"),
            Map.entry(".conf", "Config")
    );

    private static final Set<String> EXCLUDED_SEGMENTS = Set.of(
            "node_modules", "target", "dist", "build", ".git", ".svn", ".hg",
            "coverage", "__pycache__", ".venv", "venv", ".idea", ".vscode",
            ".gradle", ".mvn", "out", "bin", "obj", "vendor", ".next", ".nuxt"
    );

    private static final Set<String> BINARY_EXTENSIONS = Set.of(
            ".png", ".jpg", ".jpeg", ".gif", ".bmp", ".ico", ".webp", ".svg",
            ".pdf", ".zip", ".tar", ".gz", ".7z", ".rar", ".jar", ".war", ".ear",
            ".class", ".pyc", ".pyo", ".so", ".dll", ".dylib", ".exe", ".bin",
            ".woff", ".woff2", ".ttf", ".eot", ".otf", ".mp3", ".mp4", ".wav",
            ".avi", ".mov", ".db", ".sqlite", ".sqlite3", ".lock", ".p12", ".jks"
    );

    private static final Set<String> EXCLUDED_FILENAMES = Set.of(
            "package-lock.json", "yarn.lock", "pnpm-lock.yaml", "poetry.lock",
            "cargo.lock", "gemfile.lock", "composer.lock"
    );

    public String detect(String path) {
        if (path == null || path.isBlank()) {
            return "Unknown";
        }
        String normalized = path.replace('\\', '/');
        String lower = normalized.toLowerCase(Locale.ROOT);
        int lastSlash = lower.lastIndexOf('/');
        String fileName = lastSlash >= 0 ? lower.substring(lastSlash + 1) : lower;

        if (fileName.equals("dockerfile") || fileName.startsWith("dockerfile.")) {
            return "Dockerfile";
        }
        if (fileName.equals("makefile")) {
            return "Makefile";
        }
        if (fileName.equals(".env") || fileName.startsWith(".env.")) {
            return "Properties";
        }

        int dot = fileName.lastIndexOf('.');
        if (dot >= 0) {
            String ext = fileName.substring(dot);
            String lang = EXTENSION_MAP.get(ext);
            if (lang != null) {
                return lang;
            }
        }
        return "Other";
    }

    public boolean isExcludedPath(String path) {
        if (path == null || path.isBlank()) {
            return true;
        }
        String normalized = path.replace('\\', '/');
        String lower = normalized.toLowerCase(Locale.ROOT);

        String[] segments = lower.split("/");
        for (String segment : segments) {
            if (EXCLUDED_SEGMENTS.contains(segment)) {
                return true;
            }
        }

        String fileName = segments.length > 0 ? segments[segments.length - 1] : lower;
        if (EXCLUDED_FILENAMES.contains(fileName) || fileName.endsWith(".min.js") || fileName.endsWith(".min.css") || fileName.endsWith(".map")) {
            return true;
        }

        int dot = fileName.lastIndexOf('.');
        if (dot >= 0) {
            String ext = fileName.substring(dot);
            if (BINARY_EXTENSIONS.contains(ext)) {
                return true;
            }
        }
        return false;
    }

    public boolean isSupportedSourceLanguage(String language) {
        return switch (language) {
            case "Java", "Kotlin", "Python", "JavaScript", "TypeScript",
                 "SQL", "YAML", "Properties", "JSON", "XML", "Go",
                 "Rust", "Ruby", "PHP", "C#", "Shell", "Dockerfile",
                 "Terraform", "TOML", "Config" -> true;
            default -> false;
        };
    }

    public boolean isBinaryContent(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return false;
        }
        int checkLen = Math.min(bytes.length, 4096);
        for (int i = 0; i < checkLen; i++) {
            if (bytes[i] == 0) {
                return true;
            }
        }
        return false;
    }
}
