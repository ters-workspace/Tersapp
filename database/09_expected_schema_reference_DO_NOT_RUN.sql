-- =====================================================================
-- Tears – 09: مرجع المخطط المتوقع من الـ Entities الحالية — للمقارنة فقط، لا تشغّله.
--
-- مولَّد آليًا (Hibernate 6.4، MySQLDialect، تسمية Spring الافتراضية) دون اتصال بأي قاعدة.
-- الغرض: مقارنته بنتيجة SHOW CREATE TABLE على Staging. التغييرات الفعلية تُطبَّق فقط
-- بالسكربتات الشرطية 01..08 (ومن نتيجة 09_railway_schema_precheck_readonly.sql).
-- ملاحظة: Hibernate يكتب أعمدة الـ Enum كـ ENUM(...)؛ السكربتات تحولها عمدًا إلى VARCHAR(32).
-- =====================================================================

    create table appointment (
        id integer not null,
        confirmed bit not null,
        date date,
        time varchar(255),
        request_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table appointment_seq (
        next_val bigint
    ) engine=InnoDB;

    insert into appointment_seq values ( 1 );

    create table car_brands (
        id integer not null auto_increment,
        logo_path varchar(255),
        name varchar(255) not null,
        name_ar varchar(255) not null,
        slug varchar(255) not null,
        primary key (id)
    ) engine=InnoDB;

    create table car_models (
        id integer not null auto_increment,
        image_path varchar(255),
        name varchar(255) not null,
        name_ar varchar(255) not null,
        slug varchar(255) not null,
        brand_id integer not null,
        primary key (id)
    ) engine=InnoDB;

    create table cars (
        id integer not null auto_increment,
        car_year integer,
        deleted bit,
        form_image_path varchar(255),
        mileage integer,
        plate_number_arabic varchar(255) not null,
        plate_number_english varchar(255) not null,
        brand_id integer not null,
        customer_id integer not null,
        model_id integer not null,
        primary key (id)
    ) engine=InnoDB;

    create table car_service_request (
        id integer not null auto_increment,
        appointment_date date,
        appointment_time time(6),
        cancellation_other_reason TEXT,
        cancellation_reason varchar(255),
        coupon_valid bit,
        created_at datetime(6),
        customer_selected_delivery bit,
        customer_status enum ('PAYMENT_PENDING','REQUEST_CREATED','CAR_RECEIVED','CAR_INSPECTION','WAITING_APPROVAL','UNDER_REPAIR','READY_FOR_DELIVERY','DELIVERED','CANCELED'),
        delivered_at datetime(6),
        delivery_date date,
        delivery_time time(6),
        discount float(53),
        estimated_price float(53),
        final_paid bit not null,
        final_price integer,
        final_transaction_id varchar(255),
        general_note varchar(250),
        hydraulic_truck bit not null,
        initial_paid bit not null,
        initial_payment_amount float(53),
        initial_payment_amount_halalah integer,
        initial_payment_method enum ('APPLE_PAY','MADA','VISA','TAMARA','TABBY','WALLET','BASITAH','COUPON'),
        initial_payment_status enum ('PENDING','INITIATED','PAID','EXPIRED','FAILED','REFUNDED'),
        initial_transaction_id varchar(255),
        inspection_at datetime(6),
        last_updated datetime(6),
        next_payment_method enum ('APPLE_PAY','MADA','VISA','TAMARA','TABBY','WALLET','BASITAH','COUPON'),
        next_payment_status enum ('PENDING','INITIATED','PAID','EXPIRED','FAILED','REFUNDED'),
        order_number varchar(255),
        original_price float(53),
        parts_registered_at datetime(6),
        payment_id varchar(255),
        payment_method enum ('APPLE_PAY','MADA','VISA','TAMARA','TABBY','WALLET','BASITAH','COUPON'),
        payment_status enum ('PENDING','INITIATED','PAID','EXPIRED','FAILED','REFUNDED'),
        pricing_at datetime(6),
        pricing_completed_at datetime(6),
        pricing_message varchar(255),
        pricing_started_at datetime(6),
        pricing_status enum ('NEW','PRICING','PRICED','PURCHASING','DUNE'),
        problem_description TEXT,
        received_at datetime(6),
        received_image varchar(255),
        refund_amount_halalah integer,
        refund_method enum ('WALLET','ORIGINAL_PAYMENT_METHOD'),
        refund_status enum ('NOT_REFUNDED','PROCESSING','REFUNDED','FAILED'),
        refund_transaction_id varchar(255),
        refunded bit not null,
        refunded_at datetime(6),
        remaining_amount float(53),
        repair_at datetime(6),
        report_generated_at datetime(6),
        report_sent_at datetime(6),
        report_written_at datetime(6),
        service_option enum ('ALL','FULL_MAINTENANCE','BODY_PAINT','ELECTRONIC_CHECK'),
        staff_status enum ('NEW','RECEIVED','INSPECTION_IN_PROGRESS','TESTING','PARTS_REGISTERING','PRICING','REPORT_WRITING','PURCHASING','REPAIRING','DELIVERY_IN_PROGRESS','DELIVERED'),
        stage enum ('NEW_REQUEST','ASSIGNED','RECEIVED','INSPECTION_IN_PROGRESS','TESTING','REPORT_WRITING','PARTS_REGISTERING','PRICING','WAITING_APPROVAL','REPAIRING','READY','DELIVERED','CANCELLED'),
        testing_at datetime(6),
        vat_amount float(53),
        assigned_pricing_id integer,
        assigned_support_id integer,
        assigned_technician_id integer,
        car_id integer,
        coupon_id integer,
        current_employee_id integer,
        customer_id integer,
        delivery_location_id integer,
        location_id integer,
        selected_pricing_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table chat_message (
        id integer not null auto_increment,
        created_at datetime(6),
        deleted bit,
        file_name varchar(255),
        file_size bigint,
        file_url varchar(255),
        message TEXT,
        mine bit,
        read_status enum ('SENT','DELIVERED','READ'),
        type enum ('TEXT','IMAGE','FILE','VOICE','SYSTEM') not null,
        voice_duration integer,
        chat_room_id integer not null,
        sender_id integer not null,
        primary key (id)
    ) engine=InnoDB;

    create table chat_room (
        id integer not null auto_increment,
        created_at datetime(6),
        read_status enum ('SENT','DELIVERED','READ'),
        status enum ('OPEN','CLOSED'),
        ticket_id integer,
        user_one_id integer,
        user_two_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table coupon_balance_transactions (
        id integer not null auto_increment,
        amount_halalah integer not null,
        balance_kind enum ('GENERAL','MARKETING','FRIENDS_FAMILY','PERSONAL') not null,
        created_at datetime(6) not null,
        note varchar(255),
        reference varchar(80) not null,
        type enum ('EARNED','TRANSFERRED_TO_WALLET','WITHDRAWAL_REQUESTED','WITHDRAWAL_RETURNED') not null,
        coupon_id integer,
        customer_id integer not null,
        coupon_usage_id integer,
        withdrawal_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table coupon_eligible_customers (
        coupon_id integer not null,
        customer_id integer not null,
        primary key (coupon_id, customer_id)
    ) engine=InnoDB;

    create table coupon_usages (
        id integer not null auto_increment,
        discount_amount float(53),
        paid_amount float(53),
        payment_ref varchar(64),
        payment_stage enum ('SERVICE','REPORT','BOTH'),
        used_at datetime(6),
        coupon_id integer not null,
        customer_id integer not null,
        request_id integer not null,
        primary key (id)
    ) engine=InnoDB;

    create table coupon_withdrawal_requests (
        id integer not null auto_increment,
        admin_note varchar(500),
        amount_halalah integer not null,
        created_at datetime(6) not null,
        customer_note varchar(500),
        iban varchar(34),
        payout_reference varchar(100),
        processed_at datetime(6),
        processed_by_user_id integer,
        status enum ('PENDING','PAID','REJECTED') not null,
        customer_id integer not null,
        primary key (id)
    ) engine=InnoDB;

    create table coupons (
        id integer not null auto_increment,
        activation_date datetime(6),
        active bit not null,
        applicable_stage enum ('SERVICE','REPORT','BOTH'),
        auto_activation_pending bit not null,
        code varchar(255) not null,
        coupon_type enum ('GENERAL','MARKETING','FRIENDS_FAMILY','PERSONAL'),
        created_at datetime(6),
        customer_type enum ('ALL_CUSTOMERS','NEW_CUSTOMERS','EXISTING_CUSTOMERS') not null,
        description varchar(255),
        discount_percentage integer,
        expiry_date date,
        fixed_discount integer,
        max_discount_amount integer,
        minimum_order_price integer,
        one_time_per_user bit not null,
        reward_type enum ('FIXED','PERCENTAGE'),
        reward_value float(53),
        service_option enum ('ALL','FULL_MAINTENANCE','BODY_PAINT','ELECTRONIC_CHECK'),
        title varchar(255),
        updated_at datetime(6),
        usage_limit integer,
        used_count integer,
        owner_customer_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table customer_approval_seq (
        next_val bigint
    ) engine=InnoDB;

    insert into customer_approval_seq values ( 1 );

    create table customer_approval (
        id integer not null,
        approved bit not null,
        rejected_parts varchar(1000),
        response_at datetime(6),
        request_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table customers (
        id integer not null auto_increment,
        date_of_birth date,
        user_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table employee (
        id integer not null auto_increment,
        city enum ('MAKKAH','JEDDAH') not null,
        employee_code varchar(255),
        employee_role enum ('TECHNICIAN','PRICING','SUPPORT','ADMIN') not null,
        job_title enum ('TECHNICIAN','PRICING','CUSTOMER_SERVICE','ADMIN') not null,
        must_change_password bit,
        user_id integer not null,
        primary key (id)
    ) engine=InnoDB;

    create table inspection_cycle (
        id integer not null auto_increment,
        cycle_number integer not null,
        ended_at datetime(6),
        started_at datetime(6),
        trigger_reason varchar(32) not null,
        request_id integer not null,
        started_by_employee_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table inspection_report_seq (
        next_val bigint
    ) engine=InnoDB;

    insert into inspection_report_seq values ( 1 );

    create table inspection_report (
        id integer not null,
        created_at datetime(6),
        image_url varchar(255),
        problems varchar(2000),
        request_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table location (
        id integer not null auto_increment,
        address varchar(255),
        city varchar(255),
        lat float(53),
        lng float(53),
        title varchar(255),
        customer_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table message_status (
        id integer not null auto_increment,
        read_at datetime(6),
        status enum ('SENT','DELIVERED','READ'),
        message_id integer not null,
        user_id integer not null,
        primary key (id)
    ) engine=InnoDB;

    create table notification (
        id integer not null auto_increment,
        action_type enum ('NONE','OPEN_ENTITY','OPEN_SECTION','OPEN_APP_LINK'),
        body TEXT not null,
        body_en TEXT,
        category enum ('REQUEST','QUOTATION','PAYMENT','APPOINTMENT','SERVICE','CHAT','COUPON','SUPPORT','WARRANTY','SYSTEM','ACCOUNT') not null,
        created_at datetime(6) not null,
        dedup_key varchar(191),
        entity_id varchar(255),
        entity_type enum ('REQUEST','REQUEST_REPORT','QUOTATION','PAYMENT','APPOINTMENT','SERVICE','CHAT','COUPON','WARRANTY','SUPPORT_TICKET'),
        read_at datetime(6),
        is_read bit not null,
        section enum ('HOME','NOTIFICATIONS','REQUESTS','COUPONS','PROFILE','WARRANTY','SUPPORT','CHAT'),
        template_key varchar(64),
        title varchar(255) not null,
        title_en varchar(255),
        type enum ('REQUEST_CREATED','REQUEST_CANCELLED','REQUEST_STATUS_CHANGED','REQUEST_ASSIGNED','REQUEST_DELIVERED','QUOTATION_CREATED','QUOTATION_SENT','QUOTATION_UPDATED','PAYMENT_REQUIRED','PAYMENT_SUCCEEDED','PAYMENT_FAILED','APPOINTMENT_CONFIRMED','APPOINTMENT_RESCHEDULED','APPOINTMENT_CANCELLED','REPORT_ATTACHED','CAR_RESEIVE_ATTACHED','SERVICE_STARTED','SERVICE_COMPLETED','CHAT_MESSAGE_RECEIVED','COUPON_AVAILABLE','COUPON_EXPIRING','COUPON_APPLIED','CAR_ADDED','ACCOUNT_UPDATED','REFUND_COMPLETED','SUPPORT_TICKET_CREATED','SUPPORT_TICKET_ACCEPTED','SUPPORT_TICKET_SOLVED','WARRANTY_CREATED','WARRANTY_RECEIVING_CONFIRMED','WARRANTY_STATUS_UPDATED','WARRANTY_APPROVED','WARRANTY_RECEIVED','WARRANTY_REJECTED','SYSTEM_ANNOUNCEMENT') not null,
        user_id integer not null,
        primary key (id)
    ) engine=InnoDB;

    create table password_reset_token (
        id integer not null auto_increment,
        expires_at datetime(6),
        token varchar(255),
        used bit,
        user_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table payment_intent_part (
        id integer not null auto_increment,
        created_at datetime(6) not null,
        legacy_source varchar(32),
        line_amount float(53) not null,
        settled_at datetime(6),
        settled_part_id integer,
        source_part_id integer not null,
        status varchar(16) not null,
        decision_id integer,
        part_id integer not null,
        payment_intent_id integer,
        pricing_cycle_id integer,
        report_id integer not null,
        request_id integer not null,
        wallet_transaction_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table payment_intents (
        id integer not null auto_increment,
        appointment_date date,
        appointment_time time(6),
        checkout_url varchar(255),
        coupon_code varchar(255),
        coupon_valid bit,
        created_at datetime(6),
        discount float(53),
        estimated_price float(53),
        expires_at datetime(6),
        given_id varchar(255),
        hydraulic_truck bit,
        initial_payment_amount float(53),
        initial_payment_amount_halalah integer,
        initial_payment_method enum ('APPLE_PAY','MADA','VISA','TAMARA','TABBY','WALLET','BASITAH','COUPON'),
        initial_payment_status enum ('PENDING','INITIATED','PAID','EXPIRED','FAILED','REFUNDED'),
        invoice_id varchar(255),
        next_payment_method enum ('APPLE_PAY','MADA','VISA','TAMARA','TABBY','WALLET','BASITAH','COUPON'),
        next_payment_status enum ('PENDING','INITIATED','PAID','EXPIRED','FAILED','REFUNDED'),
        original_price float(53),
        paid_at datetime(6),
        payment_id varchar(255),
        payment_method enum ('APPLE_PAY','MADA','VISA','TAMARA','TABBY','WALLET','BASITAH','COUPON'),
        payment_status enum ('PENDING','INITIATED','PAID','EXPIRED','FAILED','REFUNDED'),
        pricing_message varchar(255),
        problem_description TEXT,
        remaining_amount float(53),
        service_option enum ('ALL','FULL_MAINTENANCE','BODY_PAINT','ELECTRONIC_CHECK'),
        type enum ('REQUEST','FINAL_PAYMENT','WALLET_TOPUP'),
        vat_amount float(53),
        car_id integer,
        customer_id integer,
        location_id integer,
        report_id integer,
        service_request_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table payment_gateway_setting (
        id integer not null auto_increment,
        api_key varchar(255),
        enabled bit not null,
        provider varchar(255),
        secret_key varchar(255),
        primary key (id)
    ) engine=InnoDB;

    create table payment_invoice (
        id integer not null auto_increment,
        amount integer,
        checkout_url varchar(255),
        created_at datetime(6),
        payment_id varchar(255),
        status enum ('PENDING','INITIATED','PAID','EXPIRED','FAILED','REFUNDED'),
        type varchar(255),
        request_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table pricing_cycle (
        id integer not null auto_increment,
        cycle_number integer not null,
        priced_at datetime(6),
        sent_at datetime(6),
        started_at datetime(6),
        status varchar(32) not null,
        inspection_cycle_id integer,
        pricing_employee_id integer,
        request_id integer not null,
        technician_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table pricing_report_seq (
        next_val bigint
    ) engine=InnoDB;

    insert into pricing_report_seq values ( 1 );

    create table pricing_report (
        id integer not null,
        sent_at datetime(6),
        total_labor integer,
        total_parts integer,
        total_price integer,
        request_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table purchase_task (
        id integer not null auto_increment,
        completed_at datetime(6),
        note varchar(500),
        sent_at datetime(6),
        completed_by_employee_id integer,
        pricing_cycle_id integer,
        pricing_employee_id integer,
        report_id integer not null,
        request_id integer not null,
        technician_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table refresh_tokens (
        id integer not null auto_increment,
        created_at datetime(6),
        expires_at datetime(6) not null,
        revoked bit not null,
        token varchar(500) not null,
        user_id integer not null,
        primary key (id)
    ) engine=InnoDB;

    create table repair_cycle (
        id integer not null auto_increment,
        cycle_number integer not null,
        end_reason varchar(32),
        ended_at datetime(6),
        started_at datetime(6),
        purchase_task_id integer,
        report_id integer,
        request_id integer not null,
        technician_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table request_assignment_seq (
        next_val bigint
    ) engine=InnoDB;

    insert into request_assignment_seq values ( 1 );

    create table request_invoice (
        id integer not null auto_increment,
        content_sha256 varchar(64) not null,
        content_type varchar(100),
        note varchar(500),
        original_name varchar(255),
        size_bytes bigint,
        storage_key varchar(255) not null,
        invoice_type varchar(16) not null,
        uploaded_at datetime(6) not null,
        purchase_task_id integer,
        repair_cycle_id integer,
        report_id integer,
        request_id integer not null,
        uploaded_by_employee_id integer not null,
        primary key (id)
    ) engine=InnoDB;

    create table request_part_change (
        id integer not null auto_increment,
        action varchar(16) not null,
        changed_at datetime(6) not null,
        changed_by integer,
        changed_by_role varchar(32),
        new_value TEXT,
        old_value TEXT,
        part_id integer,
        request_status varchar(32),
        pricing_cycle_id integer,
        request_id integer not null,
        primary key (id)
    ) engine=InnoDB;

    create table request_part_decision (
        id integer not null auto_increment,
        decided_at datetime(6) not null,
        decision varchar(16) not null,
        note varchar(500),
        source_part_id integer,
        updated_at datetime(6),
        customer_id integer not null,
        part_id integer not null,
        pricing_cycle_id integer,
        report_id integer not null,
        request_id integer not null,
        primary key (id)
    ) engine=InnoDB;

    create table request_status_history_seq (
        next_val bigint
    ) engine=InnoDB;

    insert into request_status_history_seq values ( 1 );

    create table request_approval (
        id integer not null auto_increment,
        approved bit,
        customer_note varchar(500),
        decision_at datetime(6),
        modification_requested_at datetime(6),
        report_id integer not null,
        request_id integer not null,
        primary key (id)
    ) engine=InnoDB;

    create table request_assignment (
        id integer not null,
        assigned_at datetime(6),
        status enum ('ACTIVE','COMPLETED','CANCELLED'),
        employee_id integer,
        request_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table request_image (
        id integer not null auto_increment,
        image_url varchar(255),
        uploaded_at datetime(6),
        uploaded_at_status enum ('NEW','RECEIVED','INSPECTION_IN_PROGRESS','TESTING','PARTS_REGISTERING','PRICING','REPORT_WRITING','PURCHASING','REPAIRING','DELIVERY_IN_PROGRESS','DELIVERED'),
        visible_to_customer bit not null,
        request_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table request_note (
        id integer not null auto_increment,
        created_at datetime(6) not null,
        note TEXT not null,
        request_status enum ('NEW','RECEIVED','INSPECTION_IN_PROGRESS','TESTING','PARTS_REGISTERING','PRICING','REPORT_WRITING','PURCHASING','REPAIRING','DELIVERY_IN_PROGRESS','DELIVERED'),
        type enum ('CUSTOMER','EMPLOYEE','ADMIN') not null,
        customer_id integer,
        employee_id integer,
        request_id integer not null,
        primary key (id)
    ) engine=InnoDB;

    create table request_part (
        id integer not null auto_increment,
        final_price integer,
        labor_cost integer,
        name varchar(255),
        notes varchar(255),
        priced bit,
        quantity integer,
        source_part_id integer,
        type varchar(255),
        report_id integer,
        request_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table request_report (
        id integer not null auto_increment,
        created_at datetime(6),
        discount_amount float(53),
        grand_total float(53),
        latest bit,
        report_number varchar(255),
        sent bit not null,
        sent_at datetime(6),
        subtotal float(53),
        vat_amount float(53),
        version integer,
        version_type enum ('PRICING','CUSTOMER_MODIFICATION'),
        created_by_id integer,
        pricing_cycle_id integer,
        request_id integer,
        sent_by_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table request_review (
        id integer not null auto_increment,
        comment TEXT,
        created_at datetime(6),
        rating integer,
        customer_id integer,
        request_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table request_status_history (
        id integer not null,
        change_reason TEXT,
        changed_at datetime(6),
        changed_by integer,
        changed_by_role varchar(32),
        customer_status enum ('PAYMENT_PENDING','REQUEST_CREATED','CAR_RECEIVED','CAR_INSPECTION','WAITING_APPROVAL','UNDER_REPAIR','READY_FOR_DELIVERY','DELIVERED','CANCELED'),
        previous_staff_status enum ('NEW','RECEIVED','INSPECTION_IN_PROGRESS','TESTING','PARTS_REGISTERING','PRICING','REPORT_WRITING','PURCHASING','REPAIRING','DELIVERY_IN_PROGRESS','DELIVERED'),
        pricing_status enum ('NEW','PRICING','PRICED','PURCHASING','DUNE'),
        staff_status enum ('NEW','RECEIVED','INSPECTION_IN_PROGRESS','TESTING','PARTS_REGISTERING','PRICING','REPORT_WRITING','PURCHASING','REPAIRING','DELIVERY_IN_PROGRESS','DELIVERED'),
        request_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table request_timeline (
        id integer not null auto_increment,
        created_at datetime(6),
        description varchar(255),
        title varchar(255),
        request_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table ticket (
        id integer not null auto_increment,
        accepted_at datetime(6),
        accepted_by_customer_service bit,
        created_at datetime(6),
        description TEXT not null,
        plate_arabic varchar(255),
        plate_english varchar(255),
        priority enum ('URGENT','IMPORTANT','NOT_URGENT') not null,
        problem_type enum ('UNCLEAR_DIAGNOSIS','MECHANICAL','ELECTRICAL','AC_COOLING','TIRES_BRAKES','PERIODIC_MAINTENANCE','BODY_DAMAGE','OTHER','CUSTOMER_REAPPROVAL','CUSTOMER_UNREACHABLE','STAGE_ROLLBACK','PARTS_REPRICING') not null,
        service_option enum ('ALL','FULL_MAINTENANCE','BODY_PAINT','ELECTRONIC_CHECK'),
        solved_at datetime(6),
        status enum ('ACTIVE','IN_PROGRESS','SOLVED') not null,
        ticket_number varchar(255),
        updated_at datetime(6),
        assigned_support_id integer,
        created_by_employee_id integer,
        customer_id integer not null,
        location_id integer,
        part_id integer,
        report_id integer,
        request_id integer not null,
        warranty_request_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table user_device (
        id integer not null auto_increment,
        active bit,
        created_at datetime(6),
        device_type varchar(255),
        fcm_token varchar(255) not null,
        last_seen datetime(6),
        updated_at datetime(6),
        user_id integer not null,
        primary key (id)
    ) engine=InnoDB;

    create table users (
        id integer not null auto_increment,
        created_at datetime(6),
        email varchar(255),
        full_name varchar(255) not null,
        full_name_ar varchar(255),
        notifications_enabled bit,
        password varchar(255) not null,
        pending_phone_number varchar(255),
        phone_number varchar(255),
        role enum ('ADMIN','EMPLOYEE','CUSTOMER') not null,
        status enum ('PENDING_VERIFICATION','ACTIVE','INACTIVE') not null,
        test_pricing_id integer,
        test_technician_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table wallet (
        id integer not null auto_increment,
        balance integer,
        created_at datetime(6),
        user_id integer not null,
        primary key (id)
    ) engine=InnoDB;

    create table wallet_transaction (
        id integer not null auto_increment,
        amount integer,
        created_at datetime(6),
        description varchar(255),
        payment_method enum ('APPLE_PAY','MADA','VISA','TAMARA','TABBY','WALLET','BASITAH','COUPON'),
        reference_number varchar(255),
        type enum ('DEPOSIT','WITHDRAW','PAYMENT','REFUND'),
        wallet_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table warranty_image (
        id integer not null auto_increment,
        image_url varchar(255),
        type enum ('CUSTOMER_PROBLEM','CAR_RECEIVED'),
        warranty_request_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table warranty_request (
        id integer not null auto_increment,
        customer_status enum ('SUBMITTED','UNDER_REVIEW','WARRANTY_APPROVED','WAITING_FOR_PICKUP_INFO','VEHICLE_RECEIVED','VEHICLE_READY','DELIVERED','REJECTED'),
        warranty_eligibility enum ('PENDING_REVIEW','NOT_COVERED','COVERED'),
        approved_at datetime(6),
        created_at datetime(6),
        delivered_at datetime(6),
        delivery_date date,
        delivery_time time(6),
        description tinytext,
        receiving_date date,
        receiving_time time(6),
        reject_reason varchar(255),
        repair_completed_at datetime(6),
        repair_started_at datetime(6),
        status enum ('REQUEST_SENT','PENDING_REVIEW','APPROVED','REJECTED','RECEIVED','INSPECTION','REPAIRING','TESTING','DELIVERY_IN_PROGRESS','DELIVERED'),
        updated_at datetime(6),
        vehicle_received bit not null,
        warranty_reason enum ('PREVIOUS_PROBLEM_RETURNED','REPAIRED_PART_PROBLEM','ELECTRONIC_INSPECTION_SERVICE','OTHER_RELATED_TO_PREVIOUS_REPAIR'),
        approved_by_id integer,
        assigned_technician_id integer,
        customer_id integer,
        delivery_location_id integer,
        receiving_location_id integer,
        request_id integer,
        ticket_id integer,
        primary key (id)
    ) engine=InnoDB;

    create table warranty_status_history (
        id integer not null auto_increment,
        changed_at datetime(6),
        customer_status enum ('SUBMITTED','UNDER_REVIEW','WARRANTY_APPROVED','WAITING_FOR_PICKUP_INFO','VEHICLE_RECEIVED','VEHICLE_READY','DELIVERED','REJECTED'),
        employee_status enum ('REQUEST_SENT','PENDING_REVIEW','APPROVED','REJECTED','RECEIVED','INSPECTION','REPAIRING','TESTING','DELIVERY_IN_PROGRESS','DELIVERED'),
        changed_by_employee_id integer,
        warranty_request_id integer,
        primary key (id)
    ) engine=InnoDB;

    alter table car_brands 
       add constraint UK_p3xsas1wlgmbfp3u8bnqemqss unique (name);

    alter table car_brands 
       add constraint UK_1bvfd3ybntcvcpc3hftga8aio unique (slug);

    alter table car_models 
       add constraint UK_skg9kq0xen1jrmu8dh3evo7v2 unique (slug);

    alter table cars 
       add constraint UK_ucjips7430an8j1a0f1dyosl unique (plate_number_arabic);

    alter table chat_room 
       add constraint UK_f05e5vrsxw2nqv5bknlsha32k unique (ticket_id);

    create index idx_coupon_balance_tx_owner 
       on coupon_balance_transactions (customer_id, balance_kind);

    alter table coupon_balance_transactions 
       add constraint uk_coupon_balance_tx_reference unique (reference);

    create index idx_coupon_usage_coupon_customer 
       on coupon_usages (coupon_id, customer_id);

    create index idx_coupon_usage_request 
       on coupon_usages (request_id);

    alter table coupon_usages 
       add constraint uk_coupon_usage_payment_ref unique (payment_ref);

    create index idx_coupon_withdrawal_customer 
       on coupon_withdrawal_requests (customer_id, status);

    alter table coupons 
       add constraint UK_eplt0kkm9yf2of2lnx6c1oy9b unique (code);

    alter table customer_approval 
       add constraint UK_m51r015qb5hk4c372f7673uf2 unique (request_id);

    alter table customers 
       add constraint UK_euat1oase6eqv195jvb71a93s unique (user_id);

    alter table employee 
       add constraint UK_70okqib3h08m5eb1jdwld7bu9 unique (employee_code);

    alter table employee 
       add constraint UK_mpps3d3r9pdvyjx3iqixi96fi unique (user_id);

    alter table inspection_cycle 
       add constraint uk_inspection_cycle_request_number unique (request_id, cycle_number);

    alter table inspection_report 
       add constraint UK_du6eyuxjdbshff5yjicn52e8d unique (request_id);

    create index idx_notification_user_read 
       on notification (user_id, is_read);

    alter table notification 
       add constraint uk_notification_user_dedup unique (user_id, dedup_key);

    alter table password_reset_token 
       add constraint UK_g0guo4k8krgpwuagos61oc06j unique (token);

    alter table password_reset_token 
       add constraint UK_f90ivichjaokvmovxpnlm5nin unique (user_id);

    create index idx_payment_part_intent 
       on payment_intent_part (payment_intent_id);

    create index idx_payment_part_source 
       on payment_intent_part (source_part_id);

    alter table payment_intent_part 
       add constraint uk_payment_part_settled unique (settled_part_id);

    alter table payment_intents 
       add constraint uk_payment_intent_request_type unique (service_request_id, type);

    alter table payment_intents 
       add constraint UK_3xi7ku3xl15ovrpxce2bpq6v9 unique (given_id);

    alter table pricing_cycle 
       add constraint uk_pricing_cycle_request_number unique (request_id, cycle_number);

    alter table pricing_report 
       add constraint UK_p59w31vml1oubtr8c2tsr37of unique (request_id);

    alter table purchase_task 
       add constraint uk_purchase_task_report unique (report_id);

    alter table refresh_tokens 
       add constraint UK_ghpmfn23vmxfu3spu3lfg4r2d unique (token);

    alter table repair_cycle 
       add constraint uk_repair_cycle_request_number unique (request_id, cycle_number);

    alter table request_invoice 
       add constraint uk_invoice_purchase_hash unique (purchase_task_id, content_sha256);

    alter table request_invoice 
       add constraint uk_invoice_repair_hash unique (repair_cycle_id, content_sha256);

    create index idx_part_change_request_time 
       on request_part_change (request_id, changed_at);

    create index idx_part_decision_request 
       on request_part_decision (request_id);

    alter table request_part_decision 
       add constraint uk_part_decision_report_part unique (report_id, part_id);

    alter table request_approval 
       add constraint UK_8yldymkg8o07vh0sfribphe8o unique (report_id);

    alter table request_review 
       add constraint UK_fr4aistd2l7dnv25d5333eolu unique (request_id);

    alter table ticket 
       add constraint UK_tjivrgc00rgbw66fka9797a6g unique (ticket_number);

    alter table ticket 
       add constraint UK_bd0w6g5ysp6j200efapvgl6c7 unique (warranty_request_id);

    alter table user_device 
       add constraint UK_mhlsk593ok8p9chicoicy95ji unique (fcm_token);

    alter table users 
       add constraint UK_6dotkott2kjsp8vw4d0m25fb7 unique (email);

    alter table users 
       add constraint UK_s7kayyei02qnudnwpbb909pqt unique (pending_phone_number);

    alter table users 
       add constraint UK_9q63snka3mdh91as4io72espi unique (phone_number);

    alter table wallet 
       add constraint UK_hgee4p1hiwadqinr0avxlq4eb unique (user_id);

    alter table warranty_request 
       add constraint UK_gi61rym6kgqbt031sfvlwydcj unique (ticket_id);

    alter table appointment 
       add constraint FKlvhl42rdkbywq3hra7pyb9r85 
       foreign key (request_id) 
       references car_service_request (id);

    alter table car_models 
       add constraint FKeh3soquemo76yyy7xaccjtngb 
       foreign key (brand_id) 
       references car_brands (id);

    alter table cars 
       add constraint FK8u2qxfl5fxb90neutelhsmt1w 
       foreign key (brand_id) 
       references car_brands (id);

    alter table cars 
       add constraint FKka5k9imvtuqq38tgwh4oglwoo 
       foreign key (customer_id) 
       references customers (id);

    alter table cars 
       add constraint FKkys7hpraytmuby6dgcwfk7bxk 
       foreign key (model_id) 
       references car_models (id);

    alter table car_service_request 
       add constraint FK1of40or33cw2abhhdphr2jyg3 
       foreign key (assigned_pricing_id) 
       references employee (id);

    alter table car_service_request 
       add constraint FKdmsrf7vm0d1tspcvman1e1vi8 
       foreign key (assigned_support_id) 
       references employee (id);

    alter table car_service_request 
       add constraint FKifmuajv8mnt9eehwkrgjk1eok 
       foreign key (assigned_technician_id) 
       references employee (id);

    alter table car_service_request 
       add constraint FKs190wqlqhpfpkiihx4u1injnb 
       foreign key (car_id) 
       references cars (id);

    alter table car_service_request 
       add constraint FKmsnh8wpsunnd45iffv11o14ql 
       foreign key (coupon_id) 
       references coupons (id);

    alter table car_service_request 
       add constraint FK2r5unqumwwupq41upl27a2mbj 
       foreign key (current_employee_id) 
       references employee (id);

    alter table car_service_request 
       add constraint FK7clt6qfq7uuxbkm2bxppe17wa 
       foreign key (customer_id) 
       references customers (id);

    alter table car_service_request 
       add constraint FKps1ql027vctdugcab9j9c7po6 
       foreign key (delivery_location_id) 
       references location (id);

    alter table car_service_request 
       add constraint FKgd6uggiumresnw1p14e0nh8pt 
       foreign key (location_id) 
       references location (id);

    alter table car_service_request 
       add constraint FKdt6q2ojk3m3n13cu90mjudhx6 
       foreign key (selected_pricing_id) 
       references employee (id);

    alter table chat_message 
       add constraint FKj52yap2xrm9u0721dct0tjor9 
       foreign key (chat_room_id) 
       references chat_room (id);

    alter table chat_message 
       add constraint FK5f82aoyy0jiwpj08qapfrxbh6 
       foreign key (sender_id) 
       references users (id);

    alter table chat_room 
       add constraint FKk7qelb1d6xlengld2oeqfx2jf 
       foreign key (ticket_id) 
       references ticket (id);

    alter table chat_room 
       add constraint FKbnxueq3bsuib9dpo5sb61uk3h 
       foreign key (user_one_id) 
       references users (id);

    alter table chat_room 
       add constraint FKbmohsfhdsgi5ce5dumg538t6y 
       foreign key (user_two_id) 
       references users (id);

    alter table coupon_balance_transactions 
       add constraint FKc0ma3hkbq9uinmq781cen4ea7 
       foreign key (coupon_id) 
       references coupons (id);

    alter table coupon_balance_transactions 
       add constraint FK1d4vdo65xkvndnecopj9q8u1o 
       foreign key (customer_id) 
       references customers (id);

    alter table coupon_balance_transactions 
       add constraint FKex2jwk651isph0ali69pr8l1q 
       foreign key (coupon_usage_id) 
       references coupon_usages (id);

    alter table coupon_balance_transactions 
       add constraint FKfu9644o1svbkvc6bc9tm18udh 
       foreign key (withdrawal_id) 
       references coupon_withdrawal_requests (id);

    alter table coupon_eligible_customers 
       add constraint FK2ldgtcb1feq14giw6j0bomepb 
       foreign key (customer_id) 
       references customers (id);

    alter table coupon_eligible_customers 
       add constraint FKfp0os2c9n7y1bac9nvkxva6pu 
       foreign key (coupon_id) 
       references coupons (id);

    alter table coupon_usages 
       add constraint FK3mvslb8gc0ac6501mfmvifgva 
       foreign key (coupon_id) 
       references coupons (id);

    alter table coupon_usages 
       add constraint FKd30ko7bjpbr9sg8lwwomu6w96 
       foreign key (customer_id) 
       references customers (id);

    alter table coupon_usages 
       add constraint FKgc0ynutuv7dc2w2gpik8qhbap 
       foreign key (request_id) 
       references car_service_request (id);

    alter table coupon_withdrawal_requests 
       add constraint FKquutm23io3w22ejtx0ukc6k89 
       foreign key (customer_id) 
       references customers (id);

    alter table coupons 
       add constraint FKbg31dpfyukyjbvho651le7joq 
       foreign key (owner_customer_id) 
       references customers (id);

    alter table customer_approval 
       add constraint FK3evvuf6cusxh3m3upvkvo26vy 
       foreign key (request_id) 
       references car_service_request (id);

    alter table customers 
       add constraint FKrh1g1a20omjmn6kurd35o3eit 
       foreign key (user_id) 
       references users (id);

    alter table employee 
       add constraint FKhal2duyxxjtadykhxos7wd3wg 
       foreign key (user_id) 
       references users (id);

    alter table inspection_cycle 
       add constraint fk_inspection_cycle_request 
       foreign key (request_id) 
       references car_service_request (id);

    alter table inspection_cycle 
       add constraint fk_inspection_cycle_employee 
       foreign key (started_by_employee_id) 
       references employee (id);

    alter table inspection_report 
       add constraint FK7oo1n5dga2f095senavhd7lqh 
       foreign key (request_id) 
       references car_service_request (id);

    alter table location 
       add constraint FKerhy8i2bpoc75x8e35lunqog7 
       foreign key (customer_id) 
       references customers (id);

    alter table message_status 
       add constraint FKirmq6a63oluap4j5001fxpbw 
       foreign key (message_id) 
       references chat_message (id);

    alter table message_status 
       add constraint FKspq9hq2wll5fbje0bv0c45hf0 
       foreign key (user_id) 
       references users (id);

    alter table notification 
       add constraint FKnk4ftb5am9ubmkv1661h15ds9 
       foreign key (user_id) 
       references users (id);

    alter table password_reset_token 
       add constraint FK83nsrttkwkb6ym0anu051mtxn 
       foreign key (user_id) 
       references users (id);

    alter table payment_intent_part 
       add constraint FK24fybk8q7fvdguajltpqsbjrx 
       foreign key (decision_id) 
       references request_part_decision (id);

    alter table payment_intent_part 
       add constraint FKpllqhvg4pneutxb3sidk2x8c9 
       foreign key (part_id) 
       references request_part (id);

    alter table payment_intent_part 
       add constraint FKrvvqvaqq42pxco11s49qqdubo 
       foreign key (payment_intent_id) 
       references payment_intents (id);

    alter table payment_intent_part 
       add constraint FK6xhulwo9trcg5rvsf92nhftss 
       foreign key (pricing_cycle_id) 
       references pricing_cycle (id);

    alter table payment_intent_part 
       add constraint FKlx3a3chchkuhpcl6ty2gko327 
       foreign key (report_id) 
       references request_report (id);

    alter table payment_intent_part 
       add constraint FK6n5eo6wmhbeywubr6ea8g4nw2 
       foreign key (request_id) 
       references car_service_request (id);

    alter table payment_intent_part 
       add constraint fk_payment_part_wallet_tx 
       foreign key (wallet_transaction_id) 
       references wallet_transaction (id);

    alter table payment_intents 
       add constraint FK27eknr7yggo3cbi1tk3bo7f2y 
       foreign key (car_id) 
       references cars (id);

    alter table payment_intents 
       add constraint FK75jn8s23eaur6lpw9p66fgxeu 
       foreign key (customer_id) 
       references customers (id);

    alter table payment_intents 
       add constraint FK6p81518nw2rpd5e5y2trgqtu6 
       foreign key (location_id) 
       references location (id);

    alter table payment_intents 
       add constraint FKc3tdbgqigme5vub3phxu861sx 
       foreign key (report_id) 
       references request_report (id);

    alter table payment_intents 
       add constraint FK5gy4btv9yanxbk5ngoxlgxvh6 
       foreign key (service_request_id) 
       references car_service_request (id);

    alter table payment_invoice 
       add constraint FKojw9gogufguadupc39omg8945 
       foreign key (request_id) 
       references car_service_request (id);

    alter table pricing_cycle 
       add constraint fk_pricing_cycle_inspection_cycle 
       foreign key (inspection_cycle_id) 
       references inspection_cycle (id);

    alter table pricing_cycle 
       add constraint FKeplj1egcob0achp1hamp4i7e 
       foreign key (pricing_employee_id) 
       references employee (id);

    alter table pricing_cycle 
       add constraint FK5bdc75xxdukij1kf0i83fphan 
       foreign key (request_id) 
       references car_service_request (id);

    alter table pricing_cycle 
       add constraint FK3heeijffs1wgomxop38q6yuf0 
       foreign key (technician_id) 
       references employee (id);

    alter table pricing_report 
       add constraint FKth8mi26p603p25tfq1n5kdbki 
       foreign key (request_id) 
       references car_service_request (id);

    alter table purchase_task 
       add constraint fk_purchase_task_completed_by 
       foreign key (completed_by_employee_id) 
       references employee (id);

    alter table purchase_task 
       add constraint fk_purchase_task_pricing_cycle 
       foreign key (pricing_cycle_id) 
       references pricing_cycle (id);

    alter table purchase_task 
       add constraint fk_purchase_task_pricing_employee 
       foreign key (pricing_employee_id) 
       references employee (id);

    alter table purchase_task 
       add constraint fk_purchase_task_report 
       foreign key (report_id) 
       references request_report (id);

    alter table purchase_task 
       add constraint fk_purchase_task_request 
       foreign key (request_id) 
       references car_service_request (id);

    alter table purchase_task 
       add constraint fk_purchase_task_technician 
       foreign key (technician_id) 
       references employee (id);

    alter table refresh_tokens 
       add constraint FK1lih5y2npsf8u5o3vhdb9y0os 
       foreign key (user_id) 
       references users (id);

    alter table repair_cycle 
       add constraint fk_repair_cycle_purchase_task 
       foreign key (purchase_task_id) 
       references purchase_task (id);

    alter table repair_cycle 
       add constraint fk_repair_cycle_report 
       foreign key (report_id) 
       references request_report (id);

    alter table repair_cycle 
       add constraint fk_repair_cycle_request 
       foreign key (request_id) 
       references car_service_request (id);

    alter table repair_cycle 
       add constraint fk_repair_cycle_technician 
       foreign key (technician_id) 
       references employee (id);

    alter table request_invoice 
       add constraint fk_invoice_purchase_task 
       foreign key (purchase_task_id) 
       references purchase_task (id);

    alter table request_invoice 
       add constraint fk_invoice_repair_cycle 
       foreign key (repair_cycle_id) 
       references repair_cycle (id);

    alter table request_invoice 
       add constraint fk_invoice_report 
       foreign key (report_id) 
       references request_report (id);

    alter table request_invoice 
       add constraint fk_invoice_request 
       foreign key (request_id) 
       references car_service_request (id);

    alter table request_invoice 
       add constraint fk_invoice_uploaded_by 
       foreign key (uploaded_by_employee_id) 
       references employee (id);

    alter table request_part_change 
       add constraint FK5vowwjxl1mkbovyj82rrkiot9 
       foreign key (pricing_cycle_id) 
       references pricing_cycle (id);

    alter table request_part_change 
       add constraint FKa6d6ye6imj31mfplj87nofxcy 
       foreign key (request_id) 
       references car_service_request (id);

    alter table request_part_decision 
       add constraint FK3v07nebrkruja8gekdyp7sryp 
       foreign key (customer_id) 
       references customers (id);

    alter table request_part_decision 
       add constraint FK7ks6eqn5yu8n05s6r3wlrt4y2 
       foreign key (part_id) 
       references request_part (id);

    alter table request_part_decision 
       add constraint FK2qiu134pj5syeadd4h82ynynv 
       foreign key (pricing_cycle_id) 
       references pricing_cycle (id);

    alter table request_part_decision 
       add constraint FK89cvjbo6q7acib1y287dpy9sn 
       foreign key (report_id) 
       references request_report (id);

    alter table request_part_decision 
       add constraint FK3trjd0gs4wltlt351io57sp52 
       foreign key (request_id) 
       references car_service_request (id);

    alter table request_approval 
       add constraint FKke8kk4n4ftokhjs3fslctx3gi 
       foreign key (report_id) 
       references request_report (id);

    alter table request_approval 
       add constraint FKj94gd6f0eovys3qx97tn3gu6t 
       foreign key (request_id) 
       references car_service_request (id);

    alter table request_assignment 
       add constraint FKjvfn1i9cgw00dwi820noo0qw 
       foreign key (employee_id) 
       references users (id);

    alter table request_assignment 
       add constraint FK46xgsej9plsqt8xitgg7omisv 
       foreign key (request_id) 
       references car_service_request (id);

    alter table request_image 
       add constraint FKbcrtrtwgkofjv5nxmgrrt8sf3 
       foreign key (request_id) 
       references car_service_request (id);

    alter table request_note 
       add constraint FK2h6xr7jbpuexdlpwcwrpc1pxk 
       foreign key (customer_id) 
       references customers (id);

    alter table request_note 
       add constraint FK9t02g3h8vhd1nodvrhd94nf15 
       foreign key (employee_id) 
       references employee (id);

    alter table request_note 
       add constraint FKh5l7tg9cr9uc9qchmenf3md79 
       foreign key (request_id) 
       references car_service_request (id);

    alter table request_part 
       add constraint FKgoytifqw6x2jcgb7yw2ymerpx 
       foreign key (report_id) 
       references request_report (id);

    alter table request_part 
       add constraint FKfp5k5qdwo45rbbxcv2vae2x52 
       foreign key (request_id) 
       references car_service_request (id);

    alter table request_report 
       add constraint FK926v7qfjee3okg0csyr4tgtkr 
       foreign key (created_by_id) 
       references employee (id);

    alter table request_report 
       add constraint FKcu3dbmpc2c68hp7bv1xletcpv 
       foreign key (pricing_cycle_id) 
       references pricing_cycle (id);

    alter table request_report 
       add constraint FK452igsde5l22k33836ycd38o5 
       foreign key (request_id) 
       references car_service_request (id);

    alter table request_report 
       add constraint FK1mbxa3un2vohtmy6k9cwahey6 
       foreign key (sent_by_id) 
       references employee (id);

    alter table request_review 
       add constraint FKt1c9s2ojebd0kmnxeifmdm8m7 
       foreign key (customer_id) 
       references customers (id);

    alter table request_review 
       add constraint FKe8x6027xngbwy9ceytnbt3pga 
       foreign key (request_id) 
       references car_service_request (id);

    alter table request_status_history 
       add constraint FK7p596ohvfeaqmyo49pmq9infc 
       foreign key (request_id) 
       references car_service_request (id);

    alter table request_timeline 
       add constraint FKpttvor7p7vg706g6du6s8x51p 
       foreign key (request_id) 
       references car_service_request (id);

    alter table ticket 
       add constraint FK1eia7ujd7ycflftae0liq1i7p 
       foreign key (assigned_support_id) 
       references employee (id);

    alter table ticket 
       add constraint FK7vtue3mu7mp8n5mflgtiydqr 
       foreign key (created_by_employee_id) 
       references employee (id);

    alter table ticket 
       add constraint FKipbwbmk54e3e8ep4yexvp9n5x 
       foreign key (customer_id) 
       references customers (id);

    alter table ticket 
       add constraint FKlypptweu669d2n9kt3e5hb38r 
       foreign key (location_id) 
       references location (id);

    alter table ticket 
       add constraint fk_ticket_part 
       foreign key (part_id) 
       references request_part (id);

    alter table ticket 
       add constraint fk_ticket_report 
       foreign key (report_id) 
       references request_report (id);

    alter table ticket 
       add constraint FKnd1sywbd73qxpje2aip4w86p5 
       foreign key (request_id) 
       references car_service_request (id);

    alter table ticket 
       add constraint FKqn1neboxqml8tivalahhkfi7u 
       foreign key (warranty_request_id) 
       references warranty_request (id);

    alter table user_device 
       add constraint FKnnbvbh186cbm7wqvp89ffsfqg 
       foreign key (user_id) 
       references users (id);

    alter table users 
       add constraint FKsorlk2hcvdwywqlgif6x5wg8l 
       foreign key (test_pricing_id) 
       references employee (id);

    alter table users 
       add constraint FKikvfvpa44sp1l05gwy03vim4j 
       foreign key (test_technician_id) 
       references employee (id);

    alter table wallet 
       add constraint FKgbusavqq0bdaodex4ee6v0811 
       foreign key (user_id) 
       references users (id);

    alter table wallet_transaction 
       add constraint FK6cnvafp3a0xhbs0eh9w26sett 
       foreign key (wallet_id) 
       references wallet (id);

    alter table warranty_image 
       add constraint FKeeurnryw2lu7ansii4yt230yn 
       foreign key (warranty_request_id) 
       references warranty_request (id);

    alter table warranty_request 
       add constraint FKfqn5dpulkypk6u9et61m2nfaq 
       foreign key (approved_by_id) 
       references employee (id);

    alter table warranty_request 
       add constraint FKrdmwtt05ekvi9k3ovo4aus1wl 
       foreign key (assigned_technician_id) 
       references employee (id);

    alter table warranty_request 
       add constraint FKt25s7he41oqw6mwrnxioa55at 
       foreign key (customer_id) 
       references customers (id);

    alter table warranty_request 
       add constraint FK2p7j6msrpp54ifn5toneo2qlt 
       foreign key (delivery_location_id) 
       references location (id);

    alter table warranty_request 
       add constraint FKfwj84h1w7p3h5s1s7fq254bpg 
       foreign key (receiving_location_id) 
       references location (id);

    alter table warranty_request 
       add constraint FKgsr1m6anbvy6bjyywyp5p0b1b 
       foreign key (request_id) 
       references car_service_request (id);

    alter table warranty_request 
       add constraint FKnsh438g3au3pcbsq280dwdp7j 
       foreign key (ticket_id) 
       references ticket (id);

    alter table warranty_status_history 
       add constraint FKsxqucp58tycx3il20lm1wq3qr 
       foreign key (changed_by_employee_id) 
       references employee (id);

    alter table warranty_status_history 
       add constraint FK9cqht3t5cab5euw5109pwolxr 
       foreign key (warranty_request_id) 
       references warranty_request (id);
