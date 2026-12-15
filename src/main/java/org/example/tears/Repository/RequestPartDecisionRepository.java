package org.example.tears.Repository;

import org.example.tears.Model.RequestPartDecision;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RequestPartDecisionRepository extends JpaRepository<RequestPartDecision, Integer> {

    Optional<RequestPartDecision> findByReport_IdAndPart_Id(Integer reportId, Integer partId);

    List<RequestPartDecision> findByReport_Id(Integer reportId);

    List<RequestPartDecision> findByRequest_IdOrderByDecidedAtAscIdAsc(Integer requestId);
}
