package org.example.tears.Mapper;

import lombok.RequiredArgsConstructor;
import org.example.tears.DTO.PricingRequestCardDto;
import org.example.tears.DTO.PricingRequestDetailsDto;
import org.example.tears.Model.CarServiceRequest;
import org.example.tears.Repository.RequestApprovalRepository;
import org.example.tears.Repository.RequestReportRepository;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PricingRequestMapper {

    private final RequestMapper requestMapper;
    private final RequestReportRepository reportRepo;
    private final RequestApprovalRepository approvalRepo;

    public static final String REPORT_REJECTED_TAG = "تم رفض التقرير";

    /** رفض العميل آخر تقرير تسعير مُرسل (رفض كل القطع). */
    public boolean isLatestReportRejected(CarServiceRequest request) {
        if (request.getId() == null) {
            return false;
        }
        return reportRepo.findByRequest_IdAndLatestTrue(request.getId())
                .filter(report -> report.isSent())
                .flatMap(report -> approvalRepo.findByReport_Id(report.getId()))
                .map(approval -> Boolean.FALSE.equals(approval.getApproved()))
                .orElse(false);
    }

    private void applyTags(CarServiceRequest request, java.util.List<String> tags,
                           java.util.function.Consumer<Boolean> rejectedSetter) {
        boolean rejected = isLatestReportRejected(request);
        rejectedSetter.accept(rejected);
        if (rejected) {
            tags.add(REPORT_REJECTED_TAG);
        }
    }



    public PricingRequestCardDto toPricingCardDto(CarServiceRequest request){

        PricingRequestCardDto dto = new PricingRequestCardDto();

        dto.setId(request.getId());
        dto.setOrderNumber(request.getOrderNumber());

        if(request.getPricingStatus()!=null){
            dto.setPricingStatus(request.getPricingStatus().name());
        }


        if(request.getCar()!=null){

            dto.setCarModelName(
                    request.getCar().getModel().getName()
            );

            dto.setCarModelNameAr(
                    request.getCar().getModel().getNameAr()
            );

            dto.setServiceOption(request.getServiceOption().name());

            dto.setAddress(request.getLocation().getAddress());

            dto.setPlateNumberArabic(
                    formatArabicPlate(
                            request.getCar().getPlateNumberArabic()
                    )
            );

            dto.setPlateNumberEnglish(
                    formatEnglishPlate(
                            request.getCar().getPlateNumberEnglish()
                    )
            );
        }

        dto.setCreatedAt(request.getCreatedAt());

        applyTags(request, dto.getTags(), dto::setReportRejected);

        return dto;
    }

    public PricingRequestDetailsDto toPricingDetailsDto(CarServiceRequest request){

        PricingRequestDetailsDto dto = new PricingRequestDetailsDto();

        dto.setId(request.getId());
        dto.setOrderNumber(request.getOrderNumber());

        dto.setPricingStatus(
                request.getPricingStatus().name()
        );
        dto.setCreatedAt(request.getCreatedAt());

        // ملاحظة العميل الأصلية
        dto.setProblemDescription(
                request.getProblemDescription()
        );

        // كل الملاحظات الإضافية
        dto.setNotes(
                requestMapper.getRequestNotes(request)
        );



        dto.setTechnicianName(
                request.getAssignedTechnician().getUser().getFullName()
        );

        dto.setServiceOption(
                request.getServiceOption().name()
        );

        dto.setTechnicianPhone(
                request.getAssignedTechnician().getUser().getPhoneNumber()
        );
        dto.setAddress(
                request.getLocation().getAddress()
        );


        dto.setCarModelName(
                request.getCar().getModel().getName()
        );

        dto.setCarModelNameAr(
                request.getCar().getModel().getNameAr()
        );

        dto.setPlateNumberArabic(
                formatArabicPlate(
                        request.getCar().getPlateNumberArabic()
                )
        );

        dto.setPlateNumberEnglish(
                formatEnglishPlate(
                        request.getCar().getPlateNumberEnglish()
                )
        );

        applyTags(request, dto.getTags(), dto::setReportRejected);

        return dto;
    }


    private String formatEnglishPlate(String plate) {

        if (plate == null || plate.length() < 4) {
            return plate;
        }

        String letters = plate.substring(0, 3);
        String numbers = plate.substring(3);

        return letters + "-" + numbers;
    }

    public String formatArabicPlate(String plate) {

        if (plate == null || plate.isBlank()) {
            return plate;
        }

        String[] parts = plate.trim().split("\\s+");

        if (parts.length == 4) {
            return parts[0] + " " + parts[1] + " " + parts[2] + " - " + parts[3];
        }

        return plate;
    }
}
