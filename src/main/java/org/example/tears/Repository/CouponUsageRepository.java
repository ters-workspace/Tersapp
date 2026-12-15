package org.example.tears.Repository;

import org.example.tears.Model.CouponUsage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CouponUsageRepository
        extends JpaRepository<CouponUsage, Integer> {

    long countByCouponId(Integer couponId);

    boolean existsByCouponIdAndCustomerId(
            Integer couponId,
            Integer customerId
    );

    boolean existsByCouponIdAndCustomerIdAndRequestId(
            Integer couponId,
            Integer customerId,
            Integer requestId
    );

    // منع تسجيل الاستخدام مرتين لنفس عملية الدفع (تكرار callback/webhook)
    boolean existsByPaymentRef(String paymentRef);

    // تقرير استخدامات الكوبون للإدارة (KAN-137)
    Page<CouponUsage> findByCouponIdOrderByUsedAtDescIdDesc(Integer couponId, Pageable pageable);

    List<CouponUsage> findByRequestIdOrderByUsedAtAsc(Integer requestId);
}
