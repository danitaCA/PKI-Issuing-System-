package com.pki.ca;

import org.springframework.test.context.DynamicPropertyRegistry;

public final class MySqlSupport {
    private MySqlSupport() {}
    public static String password() {
        String value = System.getenv("PKI_MYSQL_PASSWORD");
        if (value == null || value.isBlank()) throw new IllegalStateException("Run verify-mysql.ps1 with a disposable MySQL instance");
        return value;
    }
    public static String url(String schema) {
        int port = Integer.parseInt(System.getenv().getOrDefault("PKI_MYSQL_PORT","33951"));
        return "jdbc:mysql://127.0.0.1:"+port+"/"+schema+"?serverTimezone=UTC&connectTimeout=5000&allowPublicKeyRetrieval=true&sslMode=DISABLED";
    }
    public static void configure(DynamicPropertyRegistry registry, String schema) {
        registry.add("spring.datasource.url", () -> url(schema));
        registry.add("spring.datasource.username", () -> "pki_test");
        registry.add("spring.datasource.password", MySqlSupport::password);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.MySQLDialect");
        registry.add("spring.flyway.baseline-on-migrate", () -> "false");
        registry.add("spring.datasource.hikari.transaction-isolation", () -> "TRANSACTION_READ_COMMITTED");
    }
}
