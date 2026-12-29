package com.codeguard.common;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Redacts likely credentials and secrets before logging, persisting evidence, or sending context to AI providers.
 */
public final class SecretRedactor {
    private static final List<Pattern> SECRET_PATTERNS = List.of(
            Pattern.compile("(?i)(api[_-]?key|secret|token|password|passwd|pwd|client_secret)\\s*[:=]\\s*['\"][^'\"]{6,}['\"]"),
            Pattern.compile("AKIA[0-9A-Z]{16}"),
            Pattern.compile("ghp_[A-Za-z0-9]{30,}"),
            Pattern.compile("github_pat_[A-Za-z0-9_]{30,}"),
            Pattern.compile("sk-ant-[A-Za-z0-9_-]{20,}"),
            Pattern.compile("sk-[A-Za-z0-9_-]{20,}"),
            Pattern.compile("AIza[0-9A-Za-z_-]{35}"),
            Pattern.compile("xox[baprs]-[A-Za-z0-9-]{10,}"),
            Pattern.compile("Bearer\\s+[A-Za-z0-9._-]{25,}"),
            Pattern.compile("-----BEGIN (RSA |EC |DSA |OPENSSH )?PRIVATE KEY-----[\\s\\S]*?-----END (RSA |EC |DSA |OPENSSH )?PRIVATE KEY-----"),
            Pattern.compile("jdbc:(postgresql|mysql|mariadb|oracle|sqlserver)://[^\\s\"']*password=[^&\\s\"']+")
    );

    private SecretRedactor() {}

    public static String redact(String text) {
        if (text == null || text.isEmpty()) return text;
        String result = text;
        for (Pattern p : SECRET_PATTERNS) {
            result = p.matcher(result).replaceAll(m -> {
                String match = m.group();
                if (match.regionMatches(true, 0, "Bearer ", 0, 7)) {
                    return "Bearer [REDACTED]";
                }
                int eqIdx = Math.max(match.indexOf('='), match.indexOf(':'));
                if (eqIdx > 0 && eqIdx < 24 && !match.startsWith("jdbc:")) {
                    return match.substring(0, eqIdx + 1) + " \"[REDACTED]\"";
                }
                if (match.length() <= 10) return "[REDACTED]";
                return match.substring(0, 4) + "...[REDACTED]";
            });
        }
        return result;
    }
}
