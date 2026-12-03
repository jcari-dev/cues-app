package dev.jcari.cues.ledger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.jcari.cues.IntegrationTest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Edits stored rows directly in Postgres, the way someone with database access could, and checks
 * that verification catches every edit. Each edit is rolled back before the next one.
 */
class TamperTest extends IntegrationTest {

    private static final String ACCOUNT = "tamper-1";
    private static final int STEPS = 40;

    private static final List<String> EDITS = List.of(
            "update steps set name = name || 'x' where account = :account and seq = :seq",
            "update steps set label = coalesce(label, '') || 'x' where account = :account and seq = :seq",
            "update steps set status = coalesce(status, 0) + 1 where account = :account and seq = :seq",
            "update steps set received_at = received_at + interval '1 second' where account = :account and seq = :seq",
            "update steps set client_time = client_time - interval '1 minute' where account = :account and seq = :seq",
            "update steps set kind = case when kind = 'view' then 'click' else 'view' end where account = :account and seq = :seq",
            "update steps set uid = uid || 'x' where account = :account and seq = :seq",
            "update steps set source = 'server' where account = :account and seq = :seq",
            "update steps set visit = visit || 'x' where account = :account and seq = :seq",
            "update steps set visit_n = visit_n + 100 where account = :account and seq = :seq",
            "update steps set request_id = 'req_x' where account = :account and seq = :seq",
            "update steps set detail = 'a=b' where account = :account and seq = :seq",
            "delete from steps where account = :account and seq = :seq");

    @Autowired
    private LedgerService ledger;

    @Autowired
    private TransactionTemplate transactions;

    @BeforeEach
    void appendSteps() {
        if (ledger.hasAccount(ACCOUNT)) {
            return;
        }
        List<NewStep> steps = new ArrayList<>();
        for (int n = 1; n <= STEPS; n++) {
            Kind kind = n % 3 == 0 ? Kind.RESPONSE : (n % 2 == 0 ? Kind.CLICK : Kind.VIEW);
            steps.add(new NewStep("visit1:" + n, Source.BROWSER, kind, kind == Kind.VIEW ? "/page/" + n : "tag-" + n,
                    kind == Kind.CLICK ? "Button " + n : null, "visit1", n, kind == Kind.RESPONSE ? 200 : null, null,
                    null, Instant.now()));
        }
        ledger.append(ACCOUNT, steps, Instant.now());
    }

    @Test
    void untouchedChainIsIntact() {
        ChainCheck check = ledger.verify(ACCOUNT);

        assertTrue(check.intact());
        assertEquals(STEPS, check.checked());
    }

    @Test
    void everyDirectEditIsDetected() {
        for (String sql : EDITS) {
            for (int seq = 1; seq <= STEPS; seq++) {
                assertFalse(editAndVerify(sql, seq).intact(), "Not detected: " + sql + " at step " + seq);
            }
        }
    }

    @Test
    void rewritingTheHeadIsDetected() {
        assertFalse(editAndVerify("update chain_heads set hash = older.hash "
                + "from (select hash from steps where account = :account and seq = :seq) as older "
                + "where chain_heads.account = :account", STEPS - 1).intact());
    }

    @Test
    void removingTheHeadIsDetected() {
        assertFalse(editAndVerify("delete from chain_heads where account = :account and :seq > 0", 1).intact());
    }

    private ChainCheck editAndVerify(String sql, long seq) {
        return transactions.execute(status -> {
            jdbc.sql(sql).param("account", ACCOUNT).param("seq", seq).update();
            ChainCheck check = ledger.verify(ACCOUNT);
            status.setRollbackOnly();
            return check;
        });
    }
}
