package com.codeguard.benchmark.insecure;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.List;
import java.util.Objects;

/**
 * Intentionally flawed benchmark fixture for CodeGuard AI static analysis evaluation.
 * Demonstrates equals/hashCode mismatch, high cyclomatic complexity, resource leak,
 * and Thread.sleep inside synchronized / request-handling flow.
 */
public class OrderProcessorService {

    private final Object lock = new Object();

    // Benchmark flaw: overrides equals without overriding hashCode
    public static class OrderKey {
        private final String tenantId;
        private final String orderId;

        public OrderKey(String tenantId, String orderId) {
            this.tenantId = tenantId;
            this.orderId = orderId;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof OrderKey other)) return false;
            return Objects.equals(tenantId, other.tenantId)
                    && Objects.equals(orderId, other.orderId);
        }
    }

    // Benchmark flaw: unclosed resource (BufferedReader not in try-with-resources)
    public String readAuditHeader(String path) throws IOException {
        BufferedReader reader = new BufferedReader(new FileReader(path));
        return reader.readLine();
    }

    // Benchmark flaw: Thread.sleep while holding a monitor lock (concurrency bottleneck)
    public void processWithBackoff(List<String> orderIds) {
        synchronized (lock) {
            for (String orderId : orderIds) {
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    // Benchmark flaw: swallowed InterruptedException without restoring interrupt flag
                }
                System.out.println("Processed order " + orderId);
            }
        }
    }

    // Benchmark flaw: excessively complex nested branching logic
    public int calculateDiscountTier(
            String customerType,
            int yearsActive,
            double orderTotal,
            boolean hasCoupon,
            boolean isHoliday,
            boolean isFirstOrder,
            String region) {
        int discount = 0;
        if ("VIP".equals(customerType)) {
            if (yearsActive > 5) {
                if (orderTotal > 1000) {
                    discount = hasCoupon ? 30 : 25;
                } else if (orderTotal > 500) {
                    discount = isHoliday ? 20 : 15;
                } else {
                    discount = 10;
                }
            } else if (yearsActive > 2) {
                if (orderTotal > 500) {
                    discount = 12;
                } else if (hasCoupon) {
                    discount = 10;
                } else {
                    discount = 7;
                }
            } else {
                discount = isFirstOrder ? 15 : 5;
            }
        } else if ("ENTERPRISE".equals(customerType)) {
            if ("US".equals(region) || "EU".equals(region)) {
                if (orderTotal > 5000) {
                    discount = hasCoupon ? 28 : 22;
                } else if (orderTotal > 1000) {
                    discount = isHoliday ? 18 : 14;
                } else {
                    discount = 8;
                }
            } else {
                discount = orderTotal > 2000 ? 12 : 6;
            }
        } else if (hasCoupon) {
            if (isFirstOrder) {
                discount = 10;
            } else if (isHoliday) {
                discount = 8;
            } else {
                discount = 5;
            }
        } else if (isFirstOrder && orderTotal > 100) {
            discount = 5;
        }
        return discount;
    }
}
