package com.remosens.geospatials.service.v2.impl;

import com.remosens.geospatials.dto.v2.request.RegistrationRequest;
import com.remosens.geospatials.email.v2.EmailService;
import com.remosens.geospatials.email.v2.VerificationEmailContentBuilder;
import com.remosens.geospatials.enums.v2.AccountType;
import com.remosens.geospatials.exception.v2.EmailDeliveryException;
import com.remosens.geospatials.repository.v2.EmailDeliveryOutboxRepository;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Real PostgreSQL coverage for the V2 identity/email-verification transaction
 * and durable outbox boundaries. Docker is required; ordinary unit tests do not
 * depend on this class. No test here connects to a real SMTP server.
 */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class VerificationPostgresIntegrationTest {

    private static final String DATABASE_USER = "app_test";
    private static final String DATABASE_PASSWORD =
            "integration-test-db-password-not-a-default";
    private static final String TEST_ADMIN_USERNAME = "test-admin";
    private static final String TEST_ADMIN_PASSWORD =
            "test-only-admin-password-not-for-deployment";
    private static final String TEST_OTP_SECRET =
            "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=";
    private static final Pattern OTP_PATTERN =
            Pattern.compile("(?m)^\\s*(\\d{6})\\s*$");

    @Container
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:18-alpine")
                    .withDatabaseName("geospatials")
                    .withUsername(DATABASE_USER)
                    .withPassword(DATABASE_PASSWORD);

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("app.storage.location",
                () -> System.getProperty("java.io.tmpdir")
                        + "/geospatials-v2-integration-uploads");
        registry.add("app.map.demo-data.enabled", () -> "false");
        registry.add("app.map.import.enabled", () -> "false");
        registry.add("app.security.admin.username", () -> TEST_ADMIN_USERNAME);
        registry.add("app.security.admin.password", () -> TEST_ADMIN_PASSWORD);
        registry.add("app.email.v2.enabled", () -> "false");
        registry.add("app.email.v2.outbox.scheduler-enabled", () -> "false");
        registry.add("app.verification.otp-hash-secret", () -> TEST_OTP_SECRET);
    }

    @Autowired
    private VerificationTransactionService transactionService;

    @Autowired
    private VerificationOutboxTransactionService outboxTransactionService;

    @Autowired
    private EmailDeliveryOutboxRepository outboxRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @BeforeEach
    void resetV2Tables() {
        jdbcTemplate.execute("delete from user_profiles");
        jdbcTemplate.execute("delete from email_delivery_outbox");
        jdbcTemplate.execute("delete from email_verification_tokens");
        jdbcTemplate.execute("delete from users");
    }

    @Test
    void freshFlywayThroughV10ValidatesWithHibernateAndRequiredConstraints() {
        assertNotNull(entityManagerFactory);
        Integer latestVersion = jdbcTemplate.queryForObject(
                "select max(cast(version as integer)) "
                        + "from flyway_schema_history "
                        + "where success = true and version is not null",
                Integer.class
        );
        assertEquals(10, latestVersion);
        assertTrue(tableExists("email_delivery_outbox"));
        assertTrue(indexExists("uk_email_delivery_outbox_token"));
        assertTrue(indexExists("idx_email_delivery_outbox_due"));
        assertTrue(constraintExists("fk_email_delivery_outbox_token"));
        assertTrue(constraintExists("ck_email_delivery_outbox_status"));
        assertTrue(constraintExists("ck_email_delivery_outbox_claim"));

        String indexDefinition = jdbcTemplate.queryForObject(
                "select indexdef from pg_indexes "
                        + "where schemaname = 'public' "
                        + "and indexname = "
                        + "'uk_email_verification_tokens_one_active_per_user'",
                String.class
        );
        String lower = indexDefinition.toLowerCase(Locale.ROOT);
        assertTrue(lower.contains("unique"));
        assertTrue(lower.contains("used_at is null"));
        assertTrue(lower.contains("revoked_at is null"));
        assertTrue(lower.contains("where"));
    }

    @Test
    void partialUniqueIndexRejectsDuplicateActiveTokenButAllowsHistory() {
        RegisteredUser user = registerOnly("active-index");

        assertThrows(DataIntegrityViolationException.class, () ->
                jdbcTemplate.update(
                        "insert into email_verification_tokens "
                                + "(id, user_id, token_hash, expires_at, "
                                + "attempt_count, created_at) "
                                + "values (?, ?, ?, now() + interval '10 minutes', "
                                + "0, now())",
                        UUID.randomUUID(),
                        user.userId(),
                        randomHash()
                )
        );
        assertEquals(1, activeTokenCount(user.userId()));

        jdbcTemplate.update(
                "update email_verification_tokens "
                        + "set revoked_at = now() where id = ?",
                user.tokenId()
        );
        jdbcTemplate.update(
                "insert into email_verification_tokens "
                        + "(id, user_id, token_hash, expires_at, "
                        + "attempt_count, created_at) "
                        + "values (?, ?, ?, now() + interval '10 minutes', "
                        + "0, now())",
                UUID.randomUUID(),
                user.userId(),
                randomHash()
        );
        assertEquals(1, activeTokenCount(user.userId()));
        assertEquals(2, totalTokenCount(user.userId()));
    }

    @Test
    void concurrentVerificationAllowsOnlyOneSuccessfulOutcome() throws Exception {
        RegisteredUser user = registerAndDeliver("verify-race");

        Callable<VerificationTransactionService.VerificationOutcome> verify =
                () -> transactionService.verifyEmail(
                        user.email(),
                        user.otp()
                );
        List<Object> results = runConcurrently(repeat(verify, 6));

        long successes = results.stream()
                .map(VerificationTransactionService.VerificationOutcome.class::cast)
                .filter(VerificationTransactionService.VerificationOutcome::verified)
                .count();
        assertEquals(1, successes);
        assertTrue(userVerified(user.userId()));
        assertEquals(0, activeTokenCount(user.userId()));
        assertNotNull(tokenTimestamp(user.tokenId(), "used_at"));
        assertEquals("SENT", outboxStatus(user.tokenId()));
    }

    @Test
    void concurrentResendPreservesHistoryAndSingleActiveToken() throws Exception {
        RegisteredUser user = registerOnly("resend-race");

        Callable<Boolean> resend =
                () -> transactionService.prepareResend(user.email());
        List<Object> results = runConcurrently(repeat(resend, 2));

        assertTrue(results.stream().allMatch(Boolean.class::cast));
        UUID activeTokenId = jdbcTemplate.queryForObject(
                "select id from email_verification_tokens "
                        + "where user_id = ? "
                        + "and used_at is null and revoked_at is null",
                UUID.class,
                user.userId()
        );
        assertNotEquals(user.tokenId(), activeTokenId);
        assertEquals(1, activeTokenCount(user.userId()));
        assertEquals(3, totalTokenCount(user.userId()));
        assertEquals(2, jdbcTemplate.queryForObject(
                "select count(*) from email_verification_tokens "
                        + "where user_id = ? and revoked_at is not null",
                Long.class,
                user.userId()
        ));
        assertEquals(2, jdbcTemplate.queryForObject(
                "select count(*) from email_delivery_outbox "
                        + "where status = 'CANCELLED'",
                Long.class
        ));
        assertEquals(1, jdbcTemplate.queryForObject(
                "select count(*) from email_delivery_outbox "
                        + "where status = 'PENDING' and token_id = ?",
                Long.class,
                activeTokenId
        ));
    }

    @Test
    void verifyAndResendRaceLeavesConsistentState() throws Exception {
        RegisteredUser user = registerAndDeliver("verify-resend-race");

        List<Object> results = runConcurrently(
                () -> transactionService.verifyEmail(
                        user.email(),
                        user.otp()
                ),
                () -> transactionService.prepareResend(user.email())
        );
        VerificationTransactionService.VerificationOutcome verification =
                (VerificationTransactionService.VerificationOutcome) results.get(0);
        boolean resendCreatedToken = (Boolean) results.get(1);

        if (verification.verified()) {
            // Verification won the user lock; resend must not issue a new token.
            assertFalse(resendCreatedToken);
            assertTrue(userVerified(user.userId()));
            assertEquals(0, activeTokenCount(user.userId()));
            assertEquals(1, totalTokenCount(user.userId()));
            assertNotNull(tokenTimestamp(user.tokenId(), "used_at"));
            assertNull(tokenTimestamp(user.tokenId(), "revoked_at"));
            assertEquals("SENT", outboxStatus(user.tokenId()));
        } else {
            // Resend won the user lock; verification cannot accept the old code
            // against the newly issued token.
            assertTrue(resendCreatedToken);
            assertFalse(userVerified(user.userId()));
            assertEquals(1, activeTokenCount(user.userId()));
            assertEquals(2, totalTokenCount(user.userId()));
            assertNull(tokenTimestamp(user.tokenId(), "used_at"));
            assertNotNull(tokenTimestamp(user.tokenId(), "revoked_at"));
            assertEquals("CANCELLED", outboxStatus(user.tokenId()));
            UUID activeTokenId = jdbcTemplate.queryForObject(
                    "select id from email_verification_tokens "
                            + "where user_id = ? "
                            + "and used_at is null and revoked_at is null",
                    UUID.class,
                    user.userId()
            );
            assertNotEquals(user.tokenId(), activeTokenId);
            assertEquals("PENDING", outboxStatus(activeTokenId));
            Integer activeAttempts = jdbcTemplate.queryForObject(
                    "select attempt_count from email_verification_tokens "
                            + "where id = ?",
                    Integer.class,
                    activeTokenId
            );
            assertTrue(activeAttempts >= 0 && activeAttempts <= 1);
        }
    }

    @Test
    void fiveFailedAttemptsAreEnforcedAtomicallyUnderConcurrency()
            throws Exception {
        RegisteredUser user = registerAndDeliver("attempts-race");
        String wrongOtp = "000000".equals(user.otp())
                ? "000001"
                : "000000";

        Callable<VerificationTransactionService.VerificationOutcome> verify =
                () -> transactionService.verifyEmail(
                        user.email(),
                        wrongOtp
                );
        List<Object> results = runConcurrently(repeat(verify, 8));

        assertTrue(results.stream()
                .map(VerificationTransactionService.VerificationOutcome.class::cast)
                .noneMatch(VerificationTransactionService.VerificationOutcome::verified));
        assertFalse(userVerified(user.userId()));
        assertEquals(5, jdbcTemplate.queryForObject(
                "select attempt_count from email_verification_tokens where id = ?",
                Integer.class,
                user.tokenId()
        ));
        assertNotNull(tokenTimestamp(user.tokenId(), "revoked_at"));
        assertNull(tokenTimestamp(user.tokenId(), "used_at"));
        assertEquals(0, activeTokenCount(user.userId()));
    }

    @Test
    void registrationAndOutboxAreCommittedBeforeSmtpDispatch() {
        String email = uniqueEmail("commit-before-smtp");
        assertTrue(transactionService.registerUser(registration(email)));
        UUID userId = userIdFor(email);
        UUID tokenId = activeTokenId(userId);

        AtomicBoolean visibleFromAnotherConnection = new AtomicBoolean();
        AtomicReference<String> emailBody = new AtomicReference<>();
        EmailService observingEmailService = (recipient, subject, body) -> {
            assertEquals(email, recipient);
            emailBody.set(body);
            try {
                visibleFromAnotherConnection.set(
                        committedAccountTokenAndProcessingOutboxVisible(
                                email
                        )
                );
            } catch (Exception exception) {
                throw new IllegalStateException(exception);
            }
        };

        assertEquals(1, worker(observingEmailService).processDueMessages());

        assertTrue(visibleFromAnotherConnection.get());
        assertFalse(userVerified(userId));
        assertEquals(1, activeTokenCount(userId));
        assertEquals("SENT", outboxStatus(tokenId));
        assertTrue(transactionService.verifyEmail(
                email,
                extractOtp(emailBody.get())
        ).verified());
        assertTrue(userVerified(userId));
    }

    @Test
    void smtpFailureKeepsTokenRetryableAndAccountRecoversByResend() {
        RegisteredUser first = registerOnly("smtp-fail-a");
        RegisteredUser second = registerOnly("smtp-fail-b");

        EmailService failingEmailService = (recipient, subject, body) -> {
            throw new EmailDeliveryException();
        };
        assertEquals(0, worker(failingEmailService).processDueMessages());

        assertEquals(1, activeTokenCount(first.userId()));
        assertEquals(1, activeTokenCount(second.userId()));
        assertFalse(userVerified(first.userId()));
        assertFalse(userVerified(second.userId()));
        assertEquals("PENDING", outboxStatus(first.tokenId()));
        assertEquals("PENDING", outboxStatus(second.tokenId()));
        assertEquals(1, outboxAttempts(first.tokenId()));
        assertEquals(1, outboxAttempts(second.tokenId()));
        assertTrue(outboxRetryIsInFuture(first.tokenId()));
        assertNull(tokenTimestamp(first.tokenId(), "revoked_at"));
        assertNull(tokenTimestamp(second.tokenId(), "revoked_at"));

        // Account remains unverified and recoverable once delivery is available.
        assertTrue(transactionService.prepareResend(first.email()));
        assertEquals("CANCELLED", outboxStatus(first.tokenId()));
        assertNotNull(tokenTimestamp(first.tokenId(), "revoked_at"));
        UUID replacementTokenId = activeTokenId(first.userId());
        assertNotEquals(first.tokenId(), replacementTokenId);
        assertEquals("PENDING", outboxStatus(replacementTokenId));

        CapturingEmailService workingEmailService =
                new CapturingEmailService();
        assertEquals(1, worker(workingEmailService).processDueMessages());

        assertEquals("SENT", outboxStatus(replacementTokenId));
        assertEquals(1, activeTokenCount(first.userId()));
        // The second account's failed row is still waiting for its retry time.
        assertEquals("PENDING", outboxStatus(second.tokenId()));

        String recoveredOtp = workingEmailService.otpFor(first.email());
        assertNotNull(recoveredOtp);
        assertTrue(transactionService.verifyEmail(
                first.email(),
                recoveredOtp
        ).verified());
        assertTrue(userVerified(first.userId()));
    }

    private RegisteredUser registerOnly(String prefix) {
        String email = uniqueEmail(prefix);
        assertTrue(transactionService.registerUser(registration(email)));
        UUID userId = userIdFor(email);
        return new RegisteredUser(
                userId,
                email,
                activeTokenId(userId),
                null
        );
    }

    private RegisteredUser registerAndDeliver(String prefix) {
        RegisteredUser registered = registerOnly(prefix);
        CapturingEmailService emailService = new CapturingEmailService();
        assertEquals(1, worker(emailService).processDueMessages());
        String otp = emailService.otpFor(registered.email());
        assertNotNull(otp);
        assertEquals("SENT", outboxStatus(registered.tokenId()));
        return new RegisteredUser(
                registered.userId(),
                registered.email(),
                registered.tokenId(),
                otp
        );
    }

    private VerificationOutboxWorker worker(EmailService emailService) {
        return new VerificationOutboxWorker(
                outboxRepository,
                outboxTransactionService,
                new VerificationEmailDispatcher(
                        emailService,
                        new VerificationEmailContentBuilder()
                ),
                Clock.systemUTC(),
                20,
                false
        );
    }

    private static RegistrationRequest registration(String email) {
        return new RegistrationRequest(
                "Integration Test",
                email,
                "test-password-123",
                "+919876543210",
                AccountType.LEARNER
        );
    }

    private static String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@example.com";
    }

    private static String randomHash() {
        return (UUID.randomUUID().toString().replace("-", "")
                + UUID.randomUUID().toString().replace("-", ""))
                .substring(0, 64);
    }

    private static String extractOtp(String body) {
        Matcher matcher = OTP_PATTERN.matcher(body);
        assertTrue(matcher.find(), "verification email must contain a 6-digit OTP");
        return matcher.group(1);
    }

    private boolean tableExists(String tableName) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "select exists (select 1 from information_schema.tables "
                        + "where table_schema = 'public' and table_name = ?)",
                Boolean.class,
                tableName
        ));
    }

    private boolean indexExists(String indexName) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "select exists (select 1 from pg_indexes "
                        + "where schemaname = 'public' and indexname = ?)",
                Boolean.class,
                indexName
        ));
    }

    private boolean constraintExists(String constraintName) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "select exists (select 1 from pg_constraint "
                        + "where conname = ?)",
                Boolean.class,
                constraintName
        ));
    }

    private UUID userIdFor(String email) {
        return jdbcTemplate.queryForObject(
                "select id from users where email = ?",
                UUID.class,
                email
        );
    }

    private UUID activeTokenId(UUID userId) {
        return jdbcTemplate.queryForObject(
                "select id from email_verification_tokens "
                        + "where user_id = ? "
                        + "and used_at is null and revoked_at is null",
                UUID.class,
                userId
        );
    }

    private long activeTokenCount(UUID userId) {
        return jdbcTemplate.queryForObject(
                "select count(*) from email_verification_tokens "
                        + "where user_id = ? "
                        + "and used_at is null and revoked_at is null",
                Long.class,
                userId
        );
    }

    private long totalTokenCount(UUID userId) {
        return jdbcTemplate.queryForObject(
                "select count(*) from email_verification_tokens "
                        + "where user_id = ?",
                Long.class,
                userId
        );
    }

    private boolean userVerified(UUID userId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "select email_verified from users where id = ?",
                Boolean.class,
                userId
        ));
    }

    private String outboxStatus(UUID tokenId) {
        return jdbcTemplate.queryForObject(
                "select status from email_delivery_outbox where token_id = ?",
                String.class,
                tokenId
        );
    }

    private int outboxAttempts(UUID tokenId) {
        return jdbcTemplate.queryForObject(
                "select attempt_count from email_delivery_outbox "
                        + "where token_id = ?",
                Integer.class,
                tokenId
        );
    }

    private boolean outboxRetryIsInFuture(UUID tokenId) {
        Boolean future = jdbcTemplate.queryForObject(
                "select next_attempt_at > now() from email_delivery_outbox "
                        + "where token_id = ?",
                Boolean.class,
                tokenId
        );
        return Boolean.TRUE.equals(future);
    }

    private Instant tokenTimestamp(UUID tokenId, String column) {
        return jdbcTemplate.queryForObject(
                "select " + column
                        + " from email_verification_tokens where id = ?",
                (resultSet, rowNumber) -> {
                    Timestamp timestamp = resultSet.getTimestamp(1);
                    return timestamp == null ? null : timestamp.toInstant();
                },
                tokenId
        );
    }

    private boolean committedAccountTokenAndProcessingOutboxVisible(
            String email
    ) throws Exception {
        try (Connection connection = DriverManager.getConnection(
                postgres.getJdbcUrl(),
                postgres.getUsername(),
                postgres.getPassword()
        );
             PreparedStatement statement = connection.prepareStatement(
                     "select "
                             + "(select count(*) from users where email = ?) as user_count, "
                             + "(select count(*) from email_verification_tokens t "
                             + " join users u on u.id = t.user_id "
                             + " where u.email = ? "
                             + " and t.used_at is null and t.revoked_at is null) "
                             + "as active_token_count, "
                             + "(select count(*) from email_delivery_outbox o "
                             + " join email_verification_tokens t on t.id = o.token_id "
                             + " join users u on u.id = t.user_id "
                             + " where u.email = ? and o.status = 'PROCESSING') "
                             + "as processing_outbox_count"
             )) {
            statement.setString(1, email);
            statement.setString(2, email);
            statement.setString(3, email);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getLong("user_count") == 1L
                        && resultSet.getLong("active_token_count") == 1L
                        && resultSet.getLong("processing_outbox_count") == 1L;
            }
        }
    }

    private static <T> List<Callable<T>> repeat(
            Callable<T> action,
            int count
    ) {
        List<Callable<T>> actions = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            actions.add(action);
        }
        return actions;
    }

    private static List<Object> runConcurrently(
            Callable<?>... actions
    ) throws Exception {
        return runConcurrently(Arrays.asList(actions));
    }

    private static List<Object> runConcurrently(
            List<? extends Callable<?>> actions
    ) throws Exception {
        ExecutorService executor =
                Executors.newFixedThreadPool(actions.size());
        CountDownLatch ready = new CountDownLatch(actions.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Object>> futures = new ArrayList<>();
        for (Callable<?> action : actions) {
            futures.add(executor.submit(() -> {
                ready.countDown();
                start.await();
                return action.call();
            }));
        }

        try {
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            List<Object> results = new ArrayList<>();
            for (Future<Object> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    private record RegisteredUser(
            UUID userId,
            String email,
            UUID tokenId,
            String otp
    ) {
    }

    private static final class CapturingEmailService implements EmailService {

        private final Map<String, String> otpsByRecipient =
                new ConcurrentHashMap<>();

        @Override
        public void sendEmail(String recipient, String subject, String body) {
            otpsByRecipient.put(recipient, extractOtp(body));
        }

        private String otpFor(String recipient) {
            return otpsByRecipient.get(recipient);
        }
    }
}
