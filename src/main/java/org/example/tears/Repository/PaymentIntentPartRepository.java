package org.example.tears.Repository;

import org.example.tears.Enums.PaymentItemStatus;
import org.example.tears.Model.PaymentIntentPart;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface PaymentIntentPartRepository extends JpaRepository<PaymentIntentPart, Integer> {

    List<PaymentIntentPart> findByPaymentIntent_Id(Integer paymentIntentId);

    List<PaymentIntentPart> findByRequest_IdOrderByCreatedAtAscIdAsc(Integer requestId);

    List<PaymentIntentPart> findByRequest_IdAndStatus(Integer requestId, PaymentItemStatus status);

    List<PaymentIntentPart> findBySourcePartIdInAndStatus(Collection<Integer> sourcePartIds,
                                                          PaymentItemStatus status);

    boolean existsBySettledPartId(Integer settledPartId);

    boolean existsByPaymentIntent_Id(Integer paymentIntentId);

    boolean existsByRequest_IdAndStatus(Integer requestId, PaymentItemStatus status);
}
