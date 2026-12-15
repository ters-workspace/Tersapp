package org.example.tears.Repository;

import org.example.tears.Model.RequestPart;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RequestPartRepository extends JpaRepository<RequestPart,Integer> {

    // كل صفوف القطع للطلب، بما فيها نسخ التقارير (للاستخدامات القديمة فقط)
    List<RequestPart> findByRequestId(Integer requestId);

    // قطع العمل الحالية: غير مرتبطة بأي تقرير (report_id IS NULL)
    List<RequestPart> findByRequest_IdAndReportIsNullOrderByIdAsc(Integer requestId);

    // نسخة القطع المجمّدة الخاصة بتقرير معيّن
    List<RequestPart> findByReport_Id(Integer reportId);

    }
