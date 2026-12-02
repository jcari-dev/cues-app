package dev.jcari.cues.ledger;

import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Appends steps to per-account hash chains and checks that stored chains are unchanged. */
@Service
public class LedgerService {

    private final LedgerRepository repository;
    private final TransactionTemplate ownTransaction;

    LedgerService(LedgerRepository repository, PlatformTransactionManager transactions) {
        this.repository = repository;
        this.ownTransaction = new TransactionTemplate(transactions);
        this.ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * Appends {@code steps} in order. Steps whose uid is already stored are skipped, so a batch
     * that is sent twice is saved once.
     *
     * @return how many steps were added
     */
    @Transactional
    public int append(String account, List<NewStep> steps, Instant receivedAt) {
        LedgerRepository.Head head = repository.lockHead(account);
        Set<String> seen = new HashSet<>(repository.knownUids(account, steps.stream().map(NewStep::uid).toList()));
        Instant received = HashChain.truncate(receivedAt);
        long seq = head.seq();
        byte[] previous = head.hash();
        int added = 0;
        for (NewStep next : steps) {
            if (!seen.add(next.uid())) {
                continue;
            }
            seq++;
            Step step = new Step(account, seq, next.uid(), next.source(), next.kind(), next.name(), next.label(),
                    next.visit(), next.visitN(), next.status(), next.requestId(), next.detail(),
                    HashChain.truncate(next.clientTime()), received, previous, null);
            step = step.withHash(HashChain.hash(step));
            repository.insert(step);
            previous = step.hash();
            added++;
        }
        if (added > 0) {
            repository.moveHead(account, seq, previous);
        }
        return added;
    }

    /** Recomputes every stored hash for {@code account} and reports the first step that does not match. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ChainCheck verify(String account) {
        Optional<LedgerRepository.Head> found = repository.head(account);
        if (found.isEmpty()) {
            return ChainCheck.intact(0);
        }
        LedgerRepository.Head head = found.get();
        long expectedSeq = head.prunedSeq() + 1;
        byte[] previous = head.prunedHash();
        int checked = 0;
        try (Stream<Step> steps = repository.allSteps(account)) {
            for (Step step : (Iterable<Step>) steps::iterator) {
                if (step.seq() != expectedSeq) {
                    return ChainCheck.broken(checked, expectedSeq, "Step " + expectedSeq + " is missing.");
                }
                if (!Arrays.equals(step.prevHash(), previous)) {
                    return ChainCheck.broken(checked, step.seq(), "Step " + step.seq() + " no longer links to the step before it.");
                }
                if (!Arrays.equals(HashChain.hash(step), step.hash())) {
                    return ChainCheck.broken(checked, step.seq(), "Step " + step.seq() + " was changed after it was recorded.");
                }
                previous = step.hash();
                expectedSeq++;
                checked++;
            }
        }
        if (expectedSeq - 1 != head.seq() || !Arrays.equals(previous, head.hash())) {
            return ChainCheck.broken(checked, expectedSeq, "Steps after " + (expectedSeq - 1) + " were removed.");
        }
        return ChainCheck.intact(checked);
    }

    /**
     * Deletes steps received before {@code cutoff}, oldest first, and remembers the last deleted hash
     * so the remaining chain still verifies. Accounts on hold are skipped.
     *
     * Each account is pruned in its own transaction, so its customer is blocked only briefly.
     * When several servers run, only the one holding the retention lock prunes; the others skip.
     *
     * @return how many accounts were pruned
     */
    @Transactional
    public int prune(Instant cutoff) {
        if (!repository.tryRetentionLock()) {
            return 0;
        }
        int pruned = 0;
        for (String account : repository.accountsWithStepsBefore(cutoff)) {
            if (Boolean.TRUE.equals(ownTransaction.execute(status -> pruneAccount(account, cutoff)))) {
                pruned++;
            }
        }
        return pruned;
    }

    private boolean pruneAccount(String account, Instant cutoff) {
        if (repository.lockHead(account).hold() != null) {
            return false;
        }
        Optional<Step> last = repository.lastStepBefore(account, cutoff);
        last.ifPresent(step -> repository.prune(account, step.seq(), step.hash()));
        return last.isPresent();
    }

    /**
     * Puts an account's trail on hold, or releases it, and records who did it in the trail.
     * Nothing happens when it is already in that state.
     */
    @Transactional
    public void hold(String account, boolean held, NewStep record, Instant at) {
        if ((repository.lockHead(account).hold() != null) == held) {
            return;
        }
        repository.setHold(account, held ? new Hold(record.name(), at) : null);
        append(account, List.of(record), at);
    }

    @Transactional(readOnly = true)
    public Optional<Hold> holdOn(String account) {
        return repository.head(account).map(LedgerRepository.Head::hold);
    }

    @Transactional(readOnly = true)
    public List<Step> steps(String account, Instant from, Instant to) {
        return repository.steps(account, from, to);
    }

    @Transactional(readOnly = true)
    public Set<Long> search(String account, Instant from, Instant to, String text) {
        return repository.search(account, from, to, text);
    }

    @Transactional(readOnly = true)
    public Optional<Instant> lastAccess(String account, String rep, String label) {
        return repository.lastAccess(account, rep, label);
    }

    @Transactional(readOnly = true)
    public List<FailureGroup> failures(Instant since, int limit) {
        return repository.failures(since, limit);
    }

    @Transactional(readOnly = true)
    public Optional<String> lastClickLabel(String tag, Instant since) {
        return repository.lastClickLabel(tag, since);
    }

    @Transactional(readOnly = true)
    public List<Opened> openedBy(String rep, int limit) {
        return repository.openedBy(rep, limit);
    }

    @Transactional(readOnly = true)
    public boolean hasAccount(String account) {
        return repository.head(account).isPresent();
    }
}
