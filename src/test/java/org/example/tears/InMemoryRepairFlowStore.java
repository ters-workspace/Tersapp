package org.example.tears;

import org.example.tears.Model.*;
import org.example.tears.Repository.*;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** جداول purchase_task و repair_cycle و inspection_cycle و request_invoice في الذاكرة للاختبارات. */
class InMemoryRepairFlowStore {

    final List<PurchaseTask> purchaseTasks = new ArrayList<>();
    final List<RepairCycle> repairCycles = new ArrayList<>();
    final List<InspectionCycle> inspectionCycles = new ArrayList<>();
    final List<RequestInvoice> invoices = new ArrayList<>();
    private final AtomicInteger ids = new AtomicInteger(5000);

    private static boolean sameRequest(CarServiceRequest r, Object id) {
        return r != null && Objects.equals(r.getId(), id);
    }

    private static final Comparator<PurchaseTask> BY_SENT = Comparator
            .comparing((PurchaseTask t) -> t.getSentAt() == null ? LocalDateTime.MIN : t.getSentAt())
            .thenComparing(PurchaseTask::getId);

    PurchaseTaskRepository purchaseRepo() {
        PurchaseTaskRepository repo = mock(PurchaseTaskRepository.class);
        when(repo.save(any(PurchaseTask.class))).thenAnswer(i -> {
            PurchaseTask t = i.getArgument(0);
            if (t.getId() == null) {
                if (purchaseTasks.stream().anyMatch(x -> Objects.equals(x.getReport().getId(), t.getReport().getId()))) {
                    throw new IllegalStateException("uk_purchase_task_report");
                }
                t.setId(ids.incrementAndGet());
                purchaseTasks.add(t);
            }
            return t;
        });
        when(repo.findByReport_Id(any())).thenAnswer(i -> purchaseTasks.stream()
                .filter(t -> Objects.equals(t.getReport().getId(), i.getArgument(0))).findFirst());
        when(repo.existsByReport_Id(any())).thenAnswer(i -> purchaseTasks.stream()
                .anyMatch(t -> Objects.equals(t.getReport().getId(), i.getArgument(0))));
        when(repo.findTopByRequest_IdOrderBySentAtDescIdDesc(any())).thenAnswer(i -> purchaseTasks.stream()
                .filter(t -> sameRequest(t.getRequest(), i.getArgument(0))).max(BY_SENT));
        when(repo.findByRequest_IdOrderBySentAtAscIdAsc(any())).thenAnswer(i -> purchaseTasks.stream()
                .filter(t -> sameRequest(t.getRequest(), i.getArgument(0))).sorted(BY_SENT).toList());
        return repo;
    }

    RepairCycleRepository repairRepo() {
        RepairCycleRepository repo = mock(RepairCycleRepository.class);
        when(repo.save(any(RepairCycle.class))).thenAnswer(i -> {
            RepairCycle c = i.getArgument(0);
            if (c.getId() == null) {
                c.setId(ids.incrementAndGet());
                repairCycles.add(c);
            }
            return c;
        });
        when(repo.findTopByRequest_IdOrderByCycleNumberDesc(any())).thenAnswer(i -> repairCycles.stream()
                .filter(c -> sameRequest(c.getRequest(), i.getArgument(0)))
                .max(Comparator.comparing(RepairCycle::getCycleNumber)));
        when(repo.findTopByRequest_IdAndEndedAtIsNullOrderByCycleNumberDesc(any())).thenAnswer(i -> repairCycles.stream()
                .filter(c -> sameRequest(c.getRequest(), i.getArgument(0)) && c.getEndedAt() == null)
                .max(Comparator.comparing(RepairCycle::getCycleNumber)));
        when(repo.findByRequest_IdOrderByCycleNumberAsc(any())).thenAnswer(i -> repairCycles.stream()
                .filter(c -> sameRequest(c.getRequest(), i.getArgument(0)))
                .sorted(Comparator.comparing(RepairCycle::getCycleNumber)).toList());
        return repo;
    }

    InspectionCycleRepository inspectionRepo() {
        InspectionCycleRepository repo = mock(InspectionCycleRepository.class);
        when(repo.save(any(InspectionCycle.class))).thenAnswer(i -> {
            InspectionCycle c = i.getArgument(0);
            if (c.getId() == null) {
                c.setId(ids.incrementAndGet());
                inspectionCycles.add(c);
            }
            return c;
        });
        when(repo.findTopByRequest_IdOrderByCycleNumberDesc(any())).thenAnswer(i -> inspectionCycles.stream()
                .filter(c -> sameRequest(c.getRequest(), i.getArgument(0)))
                .max(Comparator.comparing(InspectionCycle::getCycleNumber)));
        when(repo.findByRequest_IdOrderByCycleNumberAsc(any())).thenAnswer(i -> inspectionCycles.stream()
                .filter(c -> sameRequest(c.getRequest(), i.getArgument(0)))
                .sorted(Comparator.comparing(InspectionCycle::getCycleNumber)).toList());
        return repo;
    }

    RequestInvoiceRepository invoiceRepo() {
        RequestInvoiceRepository repo = mock(RequestInvoiceRepository.class);
        when(repo.save(any(RequestInvoice.class))).thenAnswer(i -> {
            RequestInvoice inv = i.getArgument(0);
            if (inv.getId() == null) {
                inv.setId(ids.incrementAndGet());
                invoices.add(inv);
            }
            return inv;
        });
        when(repo.findById(any())).thenAnswer(i -> invoices.stream()
                .filter(x -> Objects.equals(x.getId(), i.getArgument(0))).findFirst());
        when(repo.findByRequest_IdOrderByUploadedAtAscIdAsc(any())).thenAnswer(i -> invoices.stream()
                .filter(x -> sameRequest(x.getRequest(), i.getArgument(0))).toList());
        when(repo.findByPurchaseTask_IdOrderByUploadedAtAscIdAsc(any())).thenAnswer(i -> invoices.stream()
                .filter(x -> x.getPurchaseTask() != null
                        && Objects.equals(x.getPurchaseTask().getId(), i.getArgument(0))).toList());
        when(repo.findByRepairCycle_IdOrderByUploadedAtAscIdAsc(any())).thenAnswer(i -> invoices.stream()
                .filter(x -> x.getRepairCycle() != null
                        && Objects.equals(x.getRepairCycle().getId(), i.getArgument(0))).toList());
        when(repo.existsByPurchaseTask_IdAndType(any(), any())).thenAnswer(i -> invoices.stream()
                .anyMatch(x -> x.getPurchaseTask() != null
                        && Objects.equals(x.getPurchaseTask().getId(), i.getArgument(0))
                        && x.getType() == i.getArgument(1)));
        when(repo.existsByRepairCycle_IdAndType(any(), any())).thenAnswer(i -> invoices.stream()
                .anyMatch(x -> x.getRepairCycle() != null
                        && Objects.equals(x.getRepairCycle().getId(), i.getArgument(0))
                        && x.getType() == i.getArgument(1)));
        when(repo.existsByPurchaseTask_IdAndContentSha256(any(), any())).thenAnswer(i -> invoices.stream()
                .anyMatch(x -> x.getPurchaseTask() != null
                        && Objects.equals(x.getPurchaseTask().getId(), i.getArgument(0))
                        && Objects.equals(x.getContentSha256(), i.getArgument(1))));
        when(repo.existsByRepairCycle_IdAndContentSha256(any(), any())).thenAnswer(i -> invoices.stream()
                .anyMatch(x -> x.getRepairCycle() != null
                        && Objects.equals(x.getRepairCycle().getId(), i.getArgument(0))
                        && Objects.equals(x.getContentSha256(), i.getArgument(1))));
        return repo;
    }
}
