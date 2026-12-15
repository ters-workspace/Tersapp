package org.example.tears.Repository;

import org.example.tears.Enums.StaffRequestStatus;
import org.example.tears.Model.CarServiceRequest;
import org.example.tears.Model.RequestImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.time.LocalDateTime;
@Repository
public interface
RequestImageRepository
        extends JpaRepository<RequestImage,Integer> {

    List<RequestImage> findByRequest_Id(Integer requestId);

    long countByRequest(CarServiceRequest request);

    long countByRequest_IdAndUploadedAtStatus(
            Integer requestId,
            StaffRequestStatus uploadedAtStatus
    );

    long countByRequest_IdAndUploadedAtStatusAndUploadedAtGreaterThanEqual(
            Integer requestId,
            StaffRequestStatus uploadedAtStatus,
            LocalDateTime uploadedAt
    );

    List<RequestImage> findByRequest_IdAndUploadedAtStatusAndUploadedAtGreaterThanEqualOrderByUploadedAtAsc(
            Integer requestId,
            StaffRequestStatus uploadedAtStatus,
            LocalDateTime uploadedAt
    );




    List<RequestImage> findByRequestIdAndVisibleToCustomerTrue(
            Integer requestId
    );
}
