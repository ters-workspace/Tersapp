package org.example.tears.DTO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.example.tears.Enums.CouponBalanceTxType;
import org.example.tears.Enums.CouponType;

import java.time.LocalDateTime;

/** حركة رصيد كوبون (KAN-138): amount موجب للإيداع وسالب للسحب، بالهللة. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CouponBalanceTransactionDto {
    private Integer id;
    private CouponBalanceTxType type;
    private CouponType balanceKind;
    private int amount;
    private double amountSar;
    private String couponCode;
    private String orderNumber;
    private Integer withdrawalId;
    private String reference;
    private String note;
    private LocalDateTime createdAt;
}
