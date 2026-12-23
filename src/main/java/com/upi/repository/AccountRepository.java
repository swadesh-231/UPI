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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.vpa in ?1 order by a.vpa")
    List<Account> lockAll(Collection<String> vpas);

    @Modifying
    @Query(nativeQuery = true, value = """
            insert into accounts (vpa, holder_name, balance, pin_hash, device_public_key, wrong_pin_count, created_at)
            values (?1, ?2, ?3, ?4, ?5, 0, ?6)
            on conflict (vpa) do nothing""")
    int insertIfAbsent(String vpa, String holderName, BigDecimal balance, String pinHash, String devicePublicKey,
                       Instant createdAt);

    @Modifying
    @Transactional
    @Query("update Account a set a.devicePublicKey = ?2 where a.vpa = ?1")
    int replaceDevicePublicKey(String vpa, String devicePublicKey);

    @Query("select a.devicePublicKey from Account a where a.vpa = ?1")
    Optional<String> findDevicePublicKey(String vpa);

    @Query("select a.pinHash from Account a where a.vpa = ?1")
    Optional<String> findPinHash(String vpa);
}
