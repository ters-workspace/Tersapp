package org.example.tears.Enums;

// نوع التعديل على قطعة (سجل تاريخي لا يُحذف)
public enum PartChangeAction {
    ADDED,
    UPDATED,
    DELETED,
    PRICED,
    // قرارات العميل وسداد القطعة (لا تُعتبر تعديلًا على القطع نفسها)
    APPROVED,
    REJECTED,
    PAID;

    /** تعديلات القطع التي تجعل تقريرًا قائمًا لا يطابق قطع العمل. */
    public static final java.util.List<PartChangeAction> PART_EDITS =
            java.util.List.of(ADDED, UPDATED, DELETED, PRICED);
}
