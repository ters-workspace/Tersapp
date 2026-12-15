package org.example.tears.Repository;

import jakarta.persistence.LockModeType;
import org.example.tears.Enums.CouponWithdrawalStatus;
import org.example.tears.Model.CouponWithdrawalRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CouponWithdrawalRequestRepository extends JpaRepository<CouponWithdrawalRequest, Integer> {

    Page<CouponWithdrawalRequest> findByCustomerIdOrderByCreatedAtDescIdDesc(Integer customerId, Pageable pageable);

    Page<CouponWithdrawalRequest> findByStatusOrderByCreatedAtAscIdAsc(CouponWithdrawalStatus status, Pageable pageable);

    Page<CouponWithdrawalRequest> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM CouponWithdrawalRequest w WHERE w.id = :id")
    Optional<CouponWithdrawalRequest> findByIdForUpdate(@Param("id") Integer id);
}
