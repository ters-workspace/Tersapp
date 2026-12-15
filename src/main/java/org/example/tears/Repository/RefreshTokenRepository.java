package org.example.tears.Repository;

import org.example.tears.Model.RefreshToken;
import org.example.tears.Model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface RefreshTokenRepository
        extends JpaRepository<RefreshToken, Integer> {

    Optional<RefreshToken> findByToken(String token);

    /** إبطال كل توكنات التجديد الفعالة لمستخدم (عند تعطيل الحساب). */
    @Modifying
    @Query("update RefreshToken t set t.revoked = true "
            + "where t.user.id = :userId and (t.revoked = false or t.revoked is null)")
    int revokeAllActiveForUser(@Param("userId") Integer userId);
}
