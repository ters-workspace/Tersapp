package org.example.tears.Repository;

import org.example.tears.Model.RepairCycle;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RepairCycleRepository extends JpaRepository<RepairCycle, Integer> {

    Optional<RepairCycle> findTopByRequest_IdOrderByCycleNumberDesc(Integer requestId);

    Optional<RepairCycle> findTopByRequest_IdAndEndedAtIsNullOrderByCycleNumberDesc(Integer requestId);

    List<RepairCycle> findByRequest_IdOrderByCycleNumberAsc(Integer requestId);
}
