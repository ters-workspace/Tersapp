package org.example.tears.Repository;

import org.example.tears.Model.InspectionCycle;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InspectionCycleRepository extends JpaRepository<InspectionCycle, Integer> {

    Optional<InspectionCycle> findTopByRequest_IdOrderByCycleNumberDesc(Integer requestId);

    List<InspectionCycle> findByRequest_IdOrderByCycleNumberAsc(Integer requestId);
}
