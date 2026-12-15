package org.example.tears.Service;

import org.example.tears.Model.RequestPart;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * أجور اليد في نموذج القطعة هي «أجور القطعة الواحدة» (حسب التصميم)، فأجور السطر = الأجور × العدد.
 *
 * الطلبات القديمة سُجّلت أجورها على أنها أجرة السطر كله؛ حتى لا تتضاعف أجورها في أي حساب لاحق،
 * يُطبَّق الضرب فقط على الطلبات المنشأة من تاريخ التفعيل (pricing.labor-per-unit-since) وما بعده.
 * المبالغ المدفوعة سابقًا محفوظة في عناصر الدفع ولا تتأثر.
 */
@Component
public class LaborCostPolicy {

    // القيمة الافتراضية تُستخدم أيضًا عند عدم تشغيل Spring (الاختبارات)
    private static volatile LocalDate perUnitSince = LocalDate.of(2026, 12, 10);

    @Value("${pricing.labor-per-unit-since:2026-12-10}")
    void setPerUnitSince(String value) {
        perUnitSince = LocalDate.parse(value.trim());
    }

    /** أجور السطر: الأجور × العدد للطلبات الجديدة، والأجور كما هي للطلبات القديمة. */
    public static int laborTotal(RequestPart part) {
        if (part == null || part.getLaborCost() == null) {
            return 0;
        }
        int labor = part.getLaborCost();
        return isPerUnit(part) ? labor * quantity(part) : labor;
    }

    public static boolean isPerUnit(RequestPart part) {
        LocalDateTime created = part.getRequest() == null ? null : part.getRequest().getCreatedAt();
        return created == null || !created.toLocalDate().isBefore(perUnitSince);
    }

    private static int quantity(RequestPart part) {
        return part.getQuantity() == null ? 0 : part.getQuantity();
    }
}
