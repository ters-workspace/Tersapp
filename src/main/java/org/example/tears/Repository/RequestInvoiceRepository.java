package org.example.tears.Repository;

import org.example.tears.Enums.InvoiceType;
import org.example.tears.Model.RequestInvoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RequestInvoiceRepository extends JpaRepository<RequestInvoice, Integer> {

    List<RequestInvoice> findByRequest_IdOrderByUploadedAtAscIdAsc(Integer requestId);

    List<RequestInvoice> findByPurchaseTask_IdOrderByUploadedAtAscIdAsc(Integer purchaseTaskId);

    List<RequestInvoice> findByRepairCycle_IdOrderByUploadedAtAscIdAsc(Integer repairCycleId);

    boolean existsByPurchaseTask_IdAndType(Integer purchaseTaskId, InvoiceType type);

    boolean existsByRepairCycle_IdAndType(Integer repairCycleId, InvoiceType type);

    boolean existsByPurchaseTask_IdAndContentSha256(Integer purchaseTaskId, String contentSha256);

    boolean existsByRepairCycle_IdAndContentSha256(Integer repairCycleId, String contentSha256);
}
