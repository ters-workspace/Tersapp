package org.example.tears.Repository;

import org.example.tears.Model.PricingCycle;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PricingCycleRepository extends JpaRepository<PricingCycle, Integer> {

    Optional<PricingCycle> findTopByRequest_IdOrderByCycleNumberDesc(Integer requestId);

    List<PricingCycle> findByRequest_IdOrderByCycleNumberAsc(Integer requestId);
}
