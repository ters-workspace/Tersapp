package org.example.tears.Repository;

import org.example.tears.Enums.NotificationType;
import org.example.tears.Model.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Integer> {

    List<Notification> findByUserIdOrderByCreatedAtDesc(Integer userId);

    Page<Notification> findByUserIdOrderByCreatedAtDescIdDesc(Integer userId, Pageable pageable);

    Page<Notification> findByUserIdAndReadStatusFalseOrderByCreatedAtDescIdDesc(Integer userId, Pageable pageable);

    long countByUserIdAndReadStatusFalse(Integer userId);

    Optional<Notification> findByIdAndUserId(Integer id, Integer userId);

    boolean existsByUserIdAndDedupKey(Integer userId, String dedupKey);

    /** نفس الإشعار لنفس المستخدم ونفس الكيان خلال نافذة قصيرة (مثل تكرار callback وwebhook). */
    boolean existsByUserIdAndTypeAndEntityIdAndTitleAndBodyAndCreatedAtAfter(
            Integer userId, NotificationType type, String entityId,
            String title, String body, LocalDateTime after);

    @Modifying
    @Query("UPDATE Notification n SET n.readStatus = true, n.readAt = :now "
            + "WHERE n.user.id = :userId AND n.readStatus = false")
    int markAllAsRead(@Param("userId") Integer userId, @Param("now") LocalDateTime now);

    /** يوجد إشعار محادثة غير مقروء لهذه الغرفة؟ (إشعار واحد لكل محادثة طالما لم تُقرأ) */
    boolean existsByUserIdAndTypeAndEntityIdAndReadStatusFalse(Integer userId, NotificationType type, String entityId);

    @Modifying
    @Query("UPDATE Notification n SET n.readStatus = true, n.readAt = :now "
            + "WHERE n.user.id = :userId AND n.type = :type AND n.entityId = :entityId AND n.readStatus = false")
    int markEntityAsRead(@Param("userId") Integer userId, @Param("type") NotificationType type,
                         @Param("entityId") String entityId, @Param("now") LocalDateTime now);
}
