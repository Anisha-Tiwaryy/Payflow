package com.anisha.payflow.ledger.repository;

import com.anisha.payflow.ledger.domain.Direction;
import com.anisha.payflow.ledger.domain.LedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, UUID> {

    List<LedgerEntry> findByReference(String reference);

    List<LedgerEntry> findByPaymentIdOrderByCreatedAtAsc(UUID paymentId);

    @Query("select coalesce(sum(e.amount), 0) from LedgerEntry e "
            + "where e.account = :account and e.direction = :direction and e.currency = :currency")
    BigDecimal total(@Param("account") String account, @Param("direction") Direction direction,
                     @Param("currency") String currency);
}
