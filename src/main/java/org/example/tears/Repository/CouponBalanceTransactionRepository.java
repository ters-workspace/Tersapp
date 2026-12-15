package org.example.tears.Repository;

import org.example.tears.Enums.CouponType;
import org.example.tears.Model.CouponBalanceTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface CouponBalanceTransactionRepository extends JpaRepository<CouponBalanceTransaction, Integer> {

    boolean existsByReference(String reference);

    Page<CouponBalanceTransaction> findByCustomerIdOrderByCreatedAtDescIdDesc(Integer customerId, Pageable pageable);

    /** الرصيد بالهللة = الإيداعات - السحوبات لنوع رصيد واحد. */
    @Query("SELECT COALESCE(SUM(CASE WHEN t.type IN ("
            + "org.example.tears.Enums.CouponBalanceTxType.EARNED, "
            + "org.example.tears.Enums.CouponBalanceTxType.WITHDRAWAL_RETURNED) "
            + "THEN t.amountHalalah ELSE -t.amountHalalah END), 0) "
            + "FROM CouponBalanceTransaction t WHERE t.customer.id = :customerId AND t.balanceKind = :kind")
    long balance(@Param("customerId") Integer customerId, @Param("kind") CouponType kind);

    @Query("SELECT COALESCE(SUM(t.amountHalalah), 0) FROM CouponBalanceTransaction t "
            + "WHERE t.coupon.id = :couponId AND t.type = org.example.tears.Enums.CouponBalanceTxType.EARNED")
    long totalEarnedByCoupon(@Param("couponId") Integer couponId);
}
