package org.example.tears.Repository;

import org.example.tears.Model.Coupon;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;
import org.example.tears.Model.Coupon;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository

public interface CouponRepository extends JpaRepository<Coupon, Integer> {

    Optional<Coupon> findByCodeIgnoreCase(String code);

    long countByActiveTrue();

    long countByActiveTrueAndExpiryDateGreaterThanEqualAndExpiryDateLessThanEqual(
            LocalDate start,
            LocalDate end
    );
    @Query("""
        SELECT c
        FROM Coupon c
        WHERE
            LOWER(c.code) LIKE LOWER(CONCAT('%', :search, '%'))
            OR LOWER(COALESCE(c.title, '')) LIKE LOWER(CONCAT('%', :search, '%'))
            OR LOWER(COALESCE(c.description, '')) LIKE LOWER(CONCAT('%', :search, '%'))
    """)
    List<Coupon> searchCoupons(
            @Param("search") String search
    );

    // KAN-109: التفعيل المجدول فقط (الكوبون المعطّل يدويًا لا يُعاد تفعيله)
    List<Coupon> findAllByAutoActivationPendingTrueAndActivationDateLessThanEqual(LocalDateTime now);

    // كوبونات يملكها عميل (تسويق / أصدقاء وعائلة)
    List<Coupon> findByOwnerIdOrderByIdDesc(Integer ownerId);

    // كوبونات نشطة تنتهي في يوم محدد (تنبيه قرب الانتهاء)
    List<Coupon> findAllByActiveTrueAndExpiryDate(LocalDate expiryDate);

    List<Coupon> findAllByActiveFalseAndActivationDateLessThanEqual(
            LocalDateTime now
    );
}