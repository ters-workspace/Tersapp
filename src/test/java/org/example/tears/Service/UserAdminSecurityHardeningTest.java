package org.example.tears.Service;

import org.example.tears.Api.ApiException;
import org.example.tears.Config.PasswordGenerator;
import org.example.tears.Config.TempEmailGenerator;
import org.example.tears.Enums.UserRole;
import org.example.tears.Enums.UserStatus;
import org.example.tears.Mapper.RequestMapper;
import org.example.tears.Model.Customer;
import org.example.tears.Model.Employee;
import org.example.tears.Model.User;
import org.example.tears.Repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Regression: حذف المستخدم (الملكية/الصلاحية)، الترقية لأدمن، وتعطيل الموظف الذي يسري فورًا. */
class UserAdminSecurityHardeningTest {

    private UserRepository userRepository;
    private CustomerRepository customerRepository;
    private CarRepository carRepository;
    private UserService users;

    private EmployeeRepository employeeRepository;
    private RefreshTokenRepository refreshTokenRepository;
    private AdminService admin;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        customerRepository = mock(CustomerRepository.class);
        carRepository = mock(CarRepository.class);
        users = new UserService(
                mock(TicketRepository.class),
                userRepository,
                customerRepository,
                carRepository,
                mock(AuthService.class),
                mock(NotificationService.class)
        );

        employeeRepository = mock(EmployeeRepository.class);
        refreshTokenRepository = mock(RefreshTokenRepository.class);
        admin = new AdminService(
                employeeRepository,
                mock(PasswordEncoder.class),
                mock(PasswordGenerator.class),
                mock(TempEmailGenerator.class),
                mock(RequestMapper.class),
                userRepository,
                mock(CarServiceRequestRepository.class),
                refreshTokenRepository
        );
    }

    private static User user(int id, UserRole role) {
        User u = new User();
        u.setId(id);
        u.setRole(role);
        u.setStatus(UserStatus.ACTIVE);
        return u;
    }

    // ================= users/delete/{userId} =================

    @Test
    void customerCannotDeleteAnotherUser() {
        User attacker = user(1, UserRole.CUSTOMER);
        ApiException e = assertThrows(ApiException.class, () -> users.deleteUser(2, attacker));
        assertEquals(403, e.getStatus());
        verify(userRepository, never()).delete(any());
        verify(carRepository, never()).deleteAllByCustomerId(any());
    }

    @Test
    void employeeCannotDeleteAnotherUserAndAnonymousIsRejected() {
        assertThrows(ApiException.class, () -> users.deleteUser(2, user(1, UserRole.EMPLOYEE)));
        assertThrows(ApiException.class, () -> users.deleteUser(2, null));
        verify(userRepository, never()).delete(any());
    }

    @Test
    void userCanDeleteOwnAccount() {
        User self = user(5, UserRole.CUSTOMER);
        Customer customer = new Customer();
        customer.setId(50);
        self.setCustomer(customer);
        when(userRepository.findById(5)).thenReturn(Optional.of(self));

        users.deleteUser(5, self);

        verify(carRepository).deleteAllByCustomerId(50);
        verify(userRepository).delete(self);
    }

    @Test
    void adminCanDeleteNonAdminButNotAnotherAdmin() {
        User actor = user(1, UserRole.ADMIN);
        User target = user(2, UserRole.CUSTOMER);
        User otherAdmin = user(3, UserRole.ADMIN);
        when(userRepository.findById(2)).thenReturn(Optional.of(target));
        when(userRepository.findById(3)).thenReturn(Optional.of(otherAdmin));

        users.deleteUser(2, actor);
        verify(userRepository).delete(target);

        assertThrows(ApiException.class, () -> users.deleteUser(3, actor));
        verify(userRepository, never()).delete(otherAdmin);
    }

    // ================= users/dev/make-admin/{userId} =================

    @Test
    void nonAdminCannotPromoteAnyoneIncludingThemselves() {
        for (UserRole role : new UserRole[]{UserRole.CUSTOMER, UserRole.EMPLOYEE}) {
            User self = user(4, role);
            when(userRepository.findById(4)).thenReturn(Optional.of(self));
            ApiException e = assertThrows(ApiException.class, () -> users.makeOneAdmin(4, self));
            assertEquals(403, e.getStatus());
            assertEquals(role, self.getRole());
        }
        assertThrows(ApiException.class, () -> users.makeOneAdmin(4, null));
        verify(userRepository, never()).save(any());
    }

    @Test
    void adminCanPromoteAnotherUser() {
        User actor = user(1, UserRole.ADMIN);
        User target = user(2, UserRole.EMPLOYEE);
        when(userRepository.findById(2)).thenReturn(Optional.of(target));

        assertTrue(users.makeOneAdmin(2, actor).isSuccess());
        assertEquals(UserRole.ADMIN, target.getRole());
        assertThrows(ApiException.class, () -> users.makeOneAdmin(1, actor));
    }

    // ================= تعطيل الموظف =================

    @Test
    void deactivatingAnEmployeeRevokesTheirRefreshTokens() {
        User employeeUser = user(8, UserRole.EMPLOYEE);
        Employee employee = new Employee();
        employee.setId(80);
        employee.setUser(employeeUser);
        when(employeeRepository.findById(80)).thenReturn(Optional.of(employee));

        admin.deactivateEmployee(80, user(1, UserRole.ADMIN));

        assertEquals(UserStatus.INACTIVE, employeeUser.getStatus());
        verify(refreshTokenRepository).revokeAllActiveForUser(8);
    }

    @Test
    void adminCannotDeactivateThemselvesAndCanReactivateAnEmployee() {
        User adminUser = user(1, UserRole.ADMIN);
        Employee adminEmployee = new Employee();
        adminEmployee.setId(10);
        adminEmployee.setUser(adminUser);
        when(employeeRepository.findById(10)).thenReturn(Optional.of(adminEmployee));
        assertThrows(ApiException.class, () -> admin.deactivateEmployee(10, adminUser));
        assertEquals(UserStatus.ACTIVE, adminUser.getStatus());

        User employeeUser = user(8, UserRole.EMPLOYEE);
        employeeUser.setStatus(UserStatus.INACTIVE);
        Employee employee = new Employee();
        employee.setId(80);
        employee.setUser(employeeUser);
        when(employeeRepository.findById(80)).thenReturn(Optional.of(employee));
        admin.activateEmployee(80);
        assertEquals(UserStatus.ACTIVE, employeeUser.getStatus());
    }
}
