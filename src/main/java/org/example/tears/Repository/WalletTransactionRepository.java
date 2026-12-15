package org.example.tears.Repository;

import org.example.tears.Model.WalletTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface WalletTransactionRepository extends JpaRepository<WalletTransaction, Integer> {
        List<WalletTransaction> findByWalletIdOrderByCreatedAtDesc(Integer walletId);

        /** حركة بنفس المرجع ونفس النوع موجودة؟ (منع الخصم أو الإيداع المكرر) */
        boolean existsByReferenceNumberAndType(String referenceNumber, org.example.tears.Enums.TransactionType type);
}
