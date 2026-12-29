package com.codeguard.benchmark.insecure;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Map;

/**
 * Intentionally flawed benchmark fixture for CodeGuard AI static analysis evaluation.
 * DO NOT use in production. Contains no real credentials.
 */
@RestController
@RequestMapping("/benchmark/users")
public class InsecureUserController {

    // Benchmark flaw: hardcoded placeholder API key / secret
    private static final String DEMO_API_KEY = "DEMO_PLACEHOLDER_KEY_NOT_REAL_123456";
    private static final String DB_PASSWORD = "DEMO_PLACEHOLDER_PASSWORD_NOT_REAL";

    // Benchmark flaw: field injection instead of constructor injection
    @Autowired
    private BenchmarkUserRepository userRepository;

    // Benchmark flaw: controller calling repository directly, missing @Valid on request body
    @PostMapping("/lookup")
    public ResponseEntity<String> lookupUser(@RequestBody Map<String, String> payload) {
        String username = payload.get("username");

        // Benchmark flaw: potential NullPointerException without null check
        String normalized = username.trim().toLowerCase();
        System.out.println("Looking up user: " + normalized);

        // Benchmark flaw: SQL string concatenation with user input
        String query = "SELECT id, email FROM users WHERE username = '" + normalized + "'";
        try (Connection conn = DriverManager.getConnection("jdbc:h2:mem:bench", "sa", DB_PASSWORD);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(query)) {
            if (rs.next()) {
                return ResponseEntity.ok(rs.getString("email"));
            }
        } catch (Exception e) {
            // Benchmark flaw: empty catch block swallows errors silently
        }

        return ResponseEntity.notFound().build();
    }

    @PostMapping("/register")
    public ResponseEntity<String> register(@RequestBody BenchmarkUser user) {
        // Benchmark flaw: weak hashing algorithm (MD5) for password storage
        String hashed = hashWithMd5(user.password);
        System.out.println("Registering user with key=" + DEMO_API_KEY + " hash=" + hashed);

        user.password = hashed;
        userRepository.save(user);
        return ResponseEntity.ok("created");
    }

    private String hashWithMd5(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(input.getBytes());
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception ignored) {
            return "";
        }
    }

    interface BenchmarkUserRepository extends JpaRepository<BenchmarkUser, Long> {}

    static class BenchmarkUser {
        public Long id;
        public String username;
        public String password;
    }
}
