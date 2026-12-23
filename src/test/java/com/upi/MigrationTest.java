package com.upi;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The other tests migrate an empty database. This one has accounts and payments from the first version. */
@Testcontainers(disabledWithoutDocker = true)
class MigrationTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @Test
    void existingAccountsAndPaymentsGetWhatTheNewVersionNeeds() throws Exception {
        migrateTo("1");
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    insert into accounts (vpa, holder_name, balance, pin_hash, device_public_key, created_at) values
                    ('alice@demo', 'Alice', 100, 'hash', 'key of alice', now()),
                    ('bob@demo', 'Bob', 0, 'hash', 'key of bob', now())""");
            statement.executeUpdate("""
                    insert into payments (payment_id, sender_vpa, receiver_vpa, amount, status, signed_at, processed_at,
                                          bridge_id, hops)
                    values (gen_random_uuid(), 'alice@demo', 'bob@demo', 1, 'SETTLED', now(), now(), 'bridge', 1)""");
        }

        migrateTo("latest");

        try (Connection connection = connect(); Statement statement = connection.createStatement();
             ResultSet payment = statement.executeQuery("select device_public_key from payments")) {
            payment.next();
            assertEquals("key of alice", payment.getString(1));
        }
        try (Connection connection = connect(); Statement statement = connection.createStatement();
             ResultSet entries = statement.executeQuery(
                     "select account_vpa || ' ' || entry_type || ' ' || amount from ledger_entries order by 1")) {
            List<String> openingBalances = new ArrayList<>();
            while (entries.next()) {
                openingBalances.add(entries.getString(1));
            }
            assertEquals(List.of("alice@demo OPENING 100.00", "bob@demo OPENING 0.00"), openingBalances);
        }
    }

    private static void migrateTo(String version) {
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .target(version).load().migrate();
    }

    private static Connection connect() throws Exception {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
