package com.upi.repository;

import com.upi.entity.Account;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface AccountRepository extends JpaRepository<Account, String> {

    /**
     * SELECT ... FOR UPDATE. Always locks in the same order, so two people paying each other at the same moment
     * wait for one another instead of deadlocking.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.vpa in ?1 order by a.vpa")
    List<Account> lockAll(Collection<String> vpas);

    /** Returns only the key, not the entity, so settlement never works with a balance read before the lock. */
    @Query("select a.devicePublicKey from Account a where a.vpa = ?1")
    Optional<String> findDevicePublicKey(String vpa);
}
