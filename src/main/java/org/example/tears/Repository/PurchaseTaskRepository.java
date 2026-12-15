package org.example.tears.Repository;

import org.example.tears.Model.PurchaseTask;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PurchaseTaskRepository extends JpaRepository<PurchaseTask, Integer> {

    Optional<PurchaseTask> findByReport_Id(Integer reportId);

    boolean existsByReport_Id(Integer reportId);

    Optional<PurchaseTask> findTopByRequest_IdOrderBySentAtDescIdDesc(Integer requestId);

    List<PurchaseTask> findByRequest_IdOrderBySentAtAscIdAsc(Integer requestId);
}
