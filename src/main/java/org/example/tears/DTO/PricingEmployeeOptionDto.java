package org.example.tears.DTO;

import lombok.Data;

@Data
public class PricingEmployeeOptionDto {

    private Integer employeeId;
    private String employeeName;
    private String phoneNumber;
    private long activeRequests;
    private boolean available;
    private String availabilityStatus;
    private int capacityLimit;

    // الأنسب (أول موظف متاح بالأقل طلبات): التطبيق يحدده تلقائياً مع إمكانية التغيير
    private boolean recommended;
}
