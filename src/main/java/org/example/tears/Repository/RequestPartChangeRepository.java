package org.example.tears.Repository;

import org.example.tears.Model.RequestPartChange;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface RequestPartChangeRepository extends JpaRepository<RequestPartChange, Integer> {

    List<RequestPartChange> findByRequest_IdOrderByChangedAtAscIdAsc(Integer requestId);

    boolean existsByRequest_IdAndChangedAtAfter(Integer requestId, LocalDateTime after);

    boolean existsByRequest_IdAndChangedAtAfterAndActionIn(Integer requestId, LocalDateTime after,
                                                           java.util.Collection<org.example.tears.Enums.PartChangeAction> actions);
}
