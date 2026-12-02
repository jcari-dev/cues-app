package dev.jcari.cues.ledger;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class LedgerRepository {

    /** Advisory lock id for the retention job, the bytes of "cues-ret". */
    private static final long RETENTION_LOCK_KEY = 0x637565732d726574L;

    private static final String STEP_COLUMNS = "account, seq, uid, source, kind, name, label, visit, visit_n, "
            + "status, request_id, detail, client_time, received_at, prev_hash, hash";

    private static final String HEAD_COLUMNS = "seq, hash, pruned_seq, pruned_hash, held_by, held_at";

    private static final RowMapper<Step> STEP = LedgerRepository::mapStep;
    private static final RowMapper<Head> HEAD = (rs, row) -> new Head(
            rs.getLong("seq"), rs.getBytes("hash"), rs.getLong("pruned_seq"), rs.getBytes("pruned_hash"),
            rs.getString("held_by") == null ? null : new Hold(rs.getString("held_by"), instant(rs, "held_at")));

    private final JdbcClient jdbc;

    LedgerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Takes the retention lock for the current transaction, or returns false if another server
     * already holds it. Postgres releases it when the transaction ends.
     */
    boolean tryRetentionLock() {
        return jdbc.sql("select pg_try_advisory_xact_lock(:key)")
                .param("key", RETENTION_LOCK_KEY)
                .query(Boolean.class)
                .single();
    }

    /** Returns the account's chain head, creating it if needed, and locks it until the transaction ends. */
    Head lockHead(String account) {
        jdbc.sql("""
                insert into chain_heads (account, seq, hash, pruned_seq, pruned_hash)
                values (:account, 0, :genesis, 0, :genesis)
                on conflict (account) do nothing
                """)
                .param("account", account)
                .param("genesis", HashChain.GENESIS)
                .update();
        return jdbc.sql("select " + HEAD_COLUMNS + " from chain_heads where account = :account for update")
                .param("account", account)
                .query(HEAD)
                .single();
    }

    Optional<Head> head(String account) {
        return jdbc.sql("select " + HEAD_COLUMNS + " from chain_heads where account = :account")
                .param("account", account)
                .query(HEAD)
                .optional();
    }

    Set<String> knownUids(String account, Collection<String> uids) {
        if (uids.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(jdbc.sql("select uid from steps where account = :account and uid in (:uids)")
                .param("account", account)
                .param("uids", uids)
                .query(String.class)
                .list());
    }

    void insert(Step step) {
        jdbc.sql("insert into steps (" + STEP_COLUMNS + ") values (:account, :seq, :uid, :source, :kind, :name, "
                        + ":label, :visit, :visitN, :status, :requestId, :detail, :clientTime, :receivedAt, "
                        + ":prevHash, :hash)")
                .param("account", step.account())
                .param("seq", step.seq())
                .param("uid", step.uid())
                .param("source", step.source().dbValue())
                .param("kind", step.kind().dbValue())
                .param("name", step.name())
                .param("label", step.label())
                .param("visit", step.visit())
                .param("visitN", step.visitN())
                .param("status", step.status())
                .param("requestId", step.requestId())
                .param("detail", step.detail())
                .param("clientTime", timestamp(step.clientTime()))
                .param("receivedAt", timestamp(step.receivedAt()))
                .param("prevHash", step.prevHash())
                .param("hash", step.hash())
                .update();
    }

    void moveHead(String account, long seq, byte[] hash) {
        jdbc.sql("update chain_heads set seq = :seq, hash = :hash where account = :account")
                .param("account", account)
                .param("seq", seq)
                .param("hash", hash)
                .update();
    }

    /** Puts the account on hold, or releases it when {@code hold} is null. */
    void setHold(String account, Hold hold) {
        jdbc.sql("update chain_heads set held_by = :by, held_at = :at where account = :account")
                .param("account", account)
                .param("by", hold == null ? null : hold.by(), Types.VARCHAR)
                .param("at", hold == null ? null : timestamp(hold.at()), Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
    }

    /** Every stored step in order, read in chunks. Close the stream, inside a transaction. */
    Stream<Step> allSteps(String account) {
        return jdbc.sql("select " + STEP_COLUMNS + " from steps where account = :account order by seq")
                .param("account", account)
                .query(STEP)
                .stream();
    }

    List<Step> steps(String account, Instant from, Instant to) {
        return jdbc.sql("select " + STEP_COLUMNS + " from steps where account = :account "
                        + "and received_at >= :from and received_at < :to order by seq")
                .param("account", account)
                .param("from", timestamp(from))
                .param("to", timestamp(to))
                .query(STEP)
                .list();
    }

    /** Sequence numbers of steps whose name or label contains {@code text}, ignoring case. */
    Set<Long> search(String account, Instant from, Instant to, String text) {
        return new HashSet<>(jdbc.sql("""
                        select seq from steps
                        where account = :account and received_at >= :from and received_at < :to
                          and (name || ' ' || coalesce(label, '')) ilike :pattern
                        """)
                .param("account", account)
                .param("from", timestamp(from))
                .param("to", timestamp(to))
                .param("pattern", "%" + escapeLike(text) + "%")
                .query(Long.class)
                .list());
    }

    Optional<Instant> lastAccess(String account, String rep, String label) {
        return jdbc.sql("select max(received_at) from steps where account = :account and kind = 'access' "
                        + "and name = :rep and label = :label")
                .param("label", label)
                .param("account", account)
                .param("rep", rep)
                .query((rs, row) -> Optional.ofNullable(instant(rs, 1)))
                .single();
    }

    /**
     * Failed responses since {@code since} across all accounts, grouped by tag, with no-answer
     * failures (status 0) kept apart from server errors. Most customers first.
     */
    List<FailureGroup> failures(Instant since, int limit) {
        return jdbc.sql("""
                        select name, count(distinct account) as accounts,
                               min(received_at) as first_at, max(received_at) as last_at,
                               (array_agg(account order by received_at desc))[1] as example,
                               (array_agg(status order by received_at desc))[1] as last_status
                        from steps
                        where kind = 'response' and (status = 0 or status >= 500) and received_at >= :since
                        group by name, status = 0
                        order by accounts desc, last_at desc
                        limit :limit
                        """)
                .param("since", timestamp(since))
                .param("limit", limit)
                .query((rs, row) -> new FailureGroup(rs.getString("name"), rs.getInt("last_status"),
                        rs.getInt("accounts"), instant(rs, "first_at"), instant(rs, "last_at"), rs.getString("example")))
                .list();
    }

    /** The visible text of the latest click on {@code tag} since {@code since}, if any. */
    Optional<String> lastClickLabel(String tag, Instant since) {
        return jdbc.sql("select label from steps where kind in ('click', 'change') and name = :tag and label is not null "
                        + "and received_at >= :since order by received_at desc limit 1")
                .param("tag", tag)
                .param("since", timestamp(since))
                .query(String.class)
                .optional();
    }

    /** The accounts {@code rep} opened, latest first, with when each was last opened. */
    List<Opened> openedBy(String rep, int limit) {
        return jdbc.sql("select account, max(received_at) as opened_at from steps where kind = 'access' and name = :rep "
                        + "group by account order by opened_at desc limit :limit")
                .param("rep", rep)
                .param("limit", limit)
                .query((rs, row) -> new Opened(rs.getString("account"), instant(rs, "opened_at")))
                .list();
    }

    /** Accounts whose oldest steps are older than {@code cutoff}. */
    List<String> accountsWithStepsBefore(Instant cutoff) {
        return jdbc.sql("select distinct account from steps where received_at < :cutoff")
                .param("cutoff", timestamp(cutoff))
                .query(String.class)
                .list();
    }

    /** The newest step older than {@code cutoff}. Steps are appended in time order, so all before it are older too. */
    Optional<Step> lastStepBefore(String account, Instant cutoff) {
        return jdbc.sql("select " + STEP_COLUMNS + " from steps where account = :account and received_at < :cutoff "
                        + "order by seq desc limit 1")
                .param("account", account)
                .param("cutoff", timestamp(cutoff))
                .query(STEP)
                .optional();
    }

    void prune(String account, long throughSeq, byte[] hash) {
        jdbc.sql("delete from steps where account = :account and seq <= :seq")
                .param("account", account)
                .param("seq", throughSeq)
                .update();
        jdbc.sql("update chain_heads set pruned_seq = :seq, pruned_hash = :hash where account = :account")
                .param("account", account)
                .param("seq", throughSeq)
                .param("hash", hash)
                .update();
    }

    private static Step mapStep(ResultSet rs, int row) throws SQLException {
        return new Step(
                rs.getString("account"),
                rs.getLong("seq"),
                rs.getString("uid"),
                Source.fromDb(rs.getString("source")),
                Kind.fromDb(rs.getString("kind")),
                rs.getString("name"),
                rs.getString("label"),
                rs.getString("visit"),
                rs.getObject("visit_n", Integer.class),
                rs.getObject("status", Integer.class),
                rs.getString("request_id"),
                rs.getString("detail"),
                instant(rs, "client_time"),
                instant(rs, "received_at"),
                rs.getBytes("prev_hash"),
                rs.getBytes("hash"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    private static Instant instant(ResultSet rs, int column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    private static OffsetDateTime timestamp(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }

    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    record Head(long seq, byte[] hash, long prunedSeq, byte[] prunedHash, Hold hold) {
    }
}
