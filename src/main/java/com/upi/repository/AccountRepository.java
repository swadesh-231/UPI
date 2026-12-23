package com.upi.repository;

import com.upi.entity.Account;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface AccountRepository extends JpaRepository<Account, String> {

    /**
     * SELECT ... FOR UPDATE. Always locks in the same order, so two people paying each other at the same moment
     * wait for one another instead of deadlocking.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.vpa in ?1 order by a.vpa")
    List<Account> lockAll(Collection<String> vpas);

    /**
     * A real INSERT. {@code save()} would not do: the id is set by us, so it merges and can overwrite an account
     * that another request has just created. The caller needs a transaction, because the opening balance also needs
     * its ledger entry.
     *
     * @return 1 if the account was created, 0 if the VPA is taken; then nothing changed
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            insert into accounts (vpa, holder_name, balance, pin_hash, device_public_key, wrong_pin_count, created_at)
            values (?1, ?2, ?3, ?4, ?5, 0, ?6)
            on conflict (vpa) do nothing""")
    int insertIfAbsent(String vpa, String holderName, BigDecimal balance, String pinHash, String devicePublicKey,
                       Instant createdAt);

    /**
     * Writes this one column and does not load the entity. Saving a loaded entity would write every column back and
     * could undo a balance change made by a settlement in the meantime.
     *
     * @return 0 if there is no such account
     */
    @Modifying
    @Transactional
    @Query("update Account a set a.devicePublicKey = ?2 where a.vpa = ?1")
    int replaceDevicePublicKey(String vpa, String devicePublicKey);

    /** Returns only the key, not the entity, so settlement never works with a balance read before the lock. */
    @Query("select a.devicePublicKey from Account a where a.vpa = ?1")
    Optional<String> findDevicePublicKey(String vpa);

    /** Like {@link #findDevicePublicKey}: only the hash, never the entity. */
    @Query("select a.pinHash from Account a where a.vpa = ?1")
    Optional<String> findPinHash(String vpa);
}
