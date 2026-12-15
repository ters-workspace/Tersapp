package org.example.tears.Service;

import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.Api.ApiResponse;
import org.example.tears.Config.PasswordGenerator;
import org.example.tears.Config.TempEmailGenerator;
import org.example.tears.DTO.EmployeeListDto;
import org.example.tears.Enums.PricingStatus;
import org.example.tears.Enums.StaffRequestStatus;
import org.example.tears.Enums.UserRole;
import org.example.tears.Enums.UserStatus;
import org.example.tears.InpDTO.AdminCreateEmployeeDTO;
import org.example.tears.Mapper.RequestMapper;
import org.example.tears.Model.Employee;
import org.example.tears.Model.User;
import org.example.tears.OutDTO.EmployeeLoginInfo;
import org.example.tears.Repository.CarServiceRequestRepository;
import org.example.tears.Repository.EmployeeRepository;
import org.example.tears.Repository.RefreshTokenRepository;
import org.springframework.transaction.annotation.Transactional;
import org.example.tears.Repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;

import java.time.LocalDateTime;
import java.util.List;
@Service
@RequiredArgsConstructor
public class AdminService {
    private final EmployeeRepository employeeRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordGenerator passGen;
    private final TempEmailGenerator emailGen;
    private final RequestMapper requestMapper;
    private final UserRepository userRepo;
    private final CarServiceRequestRepository requestRepo;
    private final RefreshTokenRepository refreshTokenRepository;


    // ================= Employee (Admin registers only) =================
    public EmployeeLoginInfo createEmployee(
            AdminCreateEmployeeDTO dto
    ) {

        if (userRepo.existsByPhoneNumber(
                dto.getPhoneNumber()
        )) {

            throw new ApiException(
                    "Phone already used"
            );
        }

        String email =
                emailGen.generate(
                        dto.getFullName()
                );

        String rawPass =
                passGen.generate();

        User user =
                new User();

        user.setFullName(
                dto.getFullName()
        );

        user.setFullNameAr(
                dto.getFullNameAr()
        );

        user.setPhoneNumber(
                dto.getPhoneNumber()
        );

        user.setEmail(
                email
        );

        user.setPassword(
                passwordEncoder.encode(
                        rawPass
                )
        );

        user.setRole(
                UserRole.EMPLOYEE
        );

        user.setStatus(
                UserStatus.ACTIVE
        );

        user.setCreatedAt(LocalDateTime.now());

        User savedUser =
                userRepo.save(
                        user
                );

        Employee employee =
                new Employee();

        employee.setUser(
                savedUser
        );

        employee.setCity(dto.getCity());

        employee.setJobTitle(
                dto.getJobTitle()
        );


        employee.setEmployeeRole(
                dto.getEmployeeRole()
        );

        employee.setMustChangePassword(false);

        employeeRepository.save(
                employee
        );
        employee.setEmployeeCode(
                String.format("EM-%06d", employee.getId())
        );
        employeeRepository.save(
                employee
        );

        return new EmployeeLoginInfo(
                dto.getFullName(),
                dto.getFullNameAr(),
                email,
                rawPass,
                dto.getPhoneNumber(),
                dto.getJobTitle(),
                dto.getCity(),
                employee.getEmployeeCode()

        );
    }


    public List<EmployeeListDto> getAllEmployees() {

        List<Employee> employees =
                employeeRepository.findAll();

        List<EmployeeListDto> result =
                new ArrayList<>();

        for (Employee employee : employees) {

            long completedRequests =
                    requestRepo.countCompletedRequestsByEmployee(
                            employee.getId(),
                            StaffRequestStatus.DELIVERED
                    );

            long assignedRequests =
                    requestRepo.countAssignedRequestsByEmployee(
                            employee.getId(),
                            List.of(PricingStatus.values()),
                            StaffRequestStatus.DELIVERED
                    );

            result.add(
                    requestMapper.toEmployeeAdminDto(
                            employee,
                            completedRequests,
                            assignedRequests
                    )
            );
        }

        return result;
    }
    @Transactional
    public ApiResponse deactivateEmployee(Integer id, User actor) {
        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() -> new ApiException("Employee not found"));

        User user = employee.getUser();
        if (actor != null && user != null && actor.getId() != null
                && actor.getId().equals(user.getId())) {
            throw new ApiException("لا يمكنك تعطيل حسابك");
        }

        user.setStatus(UserStatus.INACTIVE);
        employeeRepository.save(employee);

        // يسري التعطيل فورًا: لا تجديد بتوكنات سابقة (والـ Access يُرفض في فلتر JWT)
        refreshTokenRepository.revokeAllActiveForUser(user.getId());

        return new ApiResponse(true,"Employee deactivated");
    }

    /** إعادة تفعيل موظف معطّل (لم يعد الدخول يعيد تفعيل الحساب تلقائيًا). */
    @Transactional
    public ApiResponse activateEmployee(Integer id) {
        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() -> new ApiException("Employee not found"));

        employee.getUser().setStatus(UserStatus.ACTIVE);
        employeeRepository.save(employee);

        return new ApiResponse(true, "تم تفعيل الموظف");
    }


}
