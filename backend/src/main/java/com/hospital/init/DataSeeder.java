package com.hospital.init;

import com.hospital.domain.Appointment;
import com.hospital.domain.Bed;
import com.hospital.domain.ChargeItem;
import com.hospital.domain.Department;
import com.hospital.domain.Doctor;
import com.hospital.domain.Drug;
import com.hospital.domain.EmergencyObservation;
import com.hospital.domain.EmergencyRescue;
import com.hospital.domain.EmergencyTriage;
import com.hospital.domain.EmergencyVisit;
import com.hospital.domain.ExamRequest;
import com.hospital.domain.InpatientAdmission;
import com.hospital.domain.InpatientOrder;
import com.hospital.domain.MedicalRecord;
import com.hospital.domain.AnesthesiaRecord;
import com.hospital.domain.DrugRequisition;
import com.hospital.domain.DrugRequisitionItem;
import com.hospital.domain.DrugStock;
import com.hospital.domain.StockMovement;
import com.hospital.domain.NursingRecord;
import com.hospital.domain.OperatingRoom;
import com.hospital.domain.Patient;
import com.hospital.domain.Surgery;
import com.hospital.domain.SurgeryApply;
import com.hospital.domain.Payment;
import com.hospital.domain.Prescription;
import com.hospital.domain.PrescriptionItem;
import com.hospital.domain.Schedule;
import com.hospital.domain.User;
import com.hospital.domain.Visit;
import com.hospital.domain.enums.AdmissionStatus;
import com.hospital.domain.enums.AppointmentStatus;
import com.hospital.domain.enums.BedStatus;
import com.hospital.domain.enums.ChargeStatus;
import com.hospital.domain.enums.EmergencyVisitStatus;
import com.hospital.domain.enums.ExamStatus;
import com.hospital.domain.enums.ExamType;
import com.hospital.domain.enums.GreenChannel;
import com.hospital.domain.enums.ObservationStatus;
import com.hospital.domain.enums.OrderCategory;
import com.hospital.domain.enums.OrderStatus;
import com.hospital.domain.enums.OrderType;
import com.hospital.domain.enums.PayChannel;
import com.hospital.domain.enums.PayStatus;
import com.hospital.domain.enums.PrescriptionStatus;
import com.hospital.domain.enums.RescueStatus;
import com.hospital.domain.enums.Role;
import com.hospital.domain.enums.TimeSlot;
import com.hospital.domain.enums.TriageLevel;
import com.hospital.domain.enums.VisitOutcome;
import com.hospital.domain.enums.VisitStatus;
import com.hospital.domain.enums.AsaStatus;
import com.hospital.domain.enums.AnesthesiaType;
import com.hospital.domain.enums.RoomStatus;
import com.hospital.domain.enums.SurgeryStatus;
import com.hospital.domain.enums.RequisitionStatus;
import com.hospital.domain.enums.StockMovementType;
import com.hospital.domain.enums.WoundClass;
import com.hospital.domain.enums.VisitType;
import com.hospital.domain.enums.InteractionSeverity;
import com.hospital.domain.DrugInteraction;
import com.hospital.domain.Supply;
import com.hospital.domain.SupplyInventory;
import com.hospital.repository.AppointmentRepository;
import com.hospital.repository.BedRepository;
import com.hospital.repository.ChargeItemRepository;
import com.hospital.repository.DepartmentRepository;
import com.hospital.repository.DoctorRepository;
import com.hospital.repository.DrugRepository;
import com.hospital.repository.EmergencyObservationRepository;
import com.hospital.repository.EmergencyRescueRepository;
import com.hospital.repository.EmergencyTriageRepository;
import com.hospital.repository.EmergencyVisitRepository;
import com.hospital.repository.ExamRequestRepository;
import com.hospital.repository.InpatientAdmissionRepository;
import com.hospital.repository.InpatientOrderRepository;
import com.hospital.repository.MedicalRecordRepository;
import com.hospital.repository.NursingRecordRepository;
import com.hospital.repository.PatientRepository;
import com.hospital.repository.PaymentRepository;
import com.hospital.repository.PrescriptionRepository;
import com.hospital.repository.ScheduleRepository;
import com.hospital.repository.UserRepository;
import com.hospital.repository.AnesthesiaRecordRepository;
import com.hospital.repository.OperatingRoomRepository;
import com.hospital.repository.SurgeryApplyRepository;
import com.hospital.repository.SurgeryRepository;
import com.hospital.repository.VisitRepository;
import com.hospital.repository.DrugStockRepository;
import com.hospital.repository.StockMovementRepository;
import com.hospital.repository.DrugRequisitionRepository;
import com.hospital.repository.DrugRequisitionItemRepository;
import com.hospital.repository.DrugInteractionRepository;
import com.hospital.repository.SupplyRepository;
import com.hospital.repository.SupplyInventoryRepository;
import com.hospital.repository.ConsultSessionRepository;
import com.hospital.repository.PrescriptionTemplateRepository;
import com.hospital.domain.ConsultSession;
import com.hospital.domain.PrescriptionTemplate;
import com.hospital.service.InternetHospitalService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * 种子数据初始化（Phase 3）：科室/医生/号源/药品/用户/患者/预约/
 * 历史就诊（病历+处方+检查+费用+发票），一键获得可演示的全链路数据。
 *
 * <p>仅在数据库为空时执行；生产环境应使用 Flyway/Liquibase 受控迁移。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
@Order(1)
public class DataSeeder implements CommandLineRunner {

    private final DepartmentRepository departmentRepository;
    private final DoctorRepository doctorRepository;
    private final ScheduleRepository scheduleRepository;
    private final DrugRepository drugRepository;
    private final UserRepository userRepository;
    private final PatientRepository patientRepository;
    private final AppointmentRepository appointmentRepository;
    private final VisitRepository visitRepository;
    private final MedicalRecordRepository recordRepository;
    private final ExamRequestRepository examRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final ChargeItemRepository chargeItemRepository;
    private final PaymentRepository paymentRepository;
    private final BedRepository bedRepository;
    private final InpatientAdmissionRepository admissionRepository;
    private final InpatientOrderRepository orderRepository;
    private final NursingRecordRepository nursingRepository;
    private final EmergencyTriageRepository emergencyTriageRepository;
    private final EmergencyVisitRepository emergencyVisitRepository;
    private final EmergencyRescueRepository emergencyRescueRepository;
    private final EmergencyObservationRepository emergencyObservationRepository;
    private final OperatingRoomRepository operatingRoomRepository;
    private final SurgeryApplyRepository surgeryApplyRepository;
    private final SurgeryRepository surgeryRepository;
    private final AnesthesiaRecordRepository anesthesiaRecordRepository;
    private final DrugStockRepository drugStockRepository;
    private final StockMovementRepository stockMovementRepository;
    private final DrugRequisitionRepository drugRequisitionRepository;
    private final DrugRequisitionItemRepository drugRequisitionItemRepository;
    private final DrugInteractionRepository drugInteractionRepository;
    private final SupplyRepository supplyRepository;
    private final SupplyInventoryRepository supplyInventoryRepository;
    private final com.hospital.repository.EmrTemplateRepository emrTemplateRepository;
    private final com.hospital.repository.PatientVitalRepository patientVitalRepository;
    private final com.hospital.repository.ApacheScoreRepository apacheScoreRepository;
    private final com.hospital.repository.LabSpecimenRepository labSpecimenRepository;
    private final com.hospital.repository.LabResultRepository labResultRepository;
    private final com.hospital.repository.LabCriticalConfigRepository labCriticalConfigRepository;
    private final com.hospital.repository.PacsImageRepository pacsImageRepository;
    private final com.hospital.service.PacsService pacsService;
    private final ConsultSessionRepository consultSessionRepository;
    private final PrescriptionTemplateRepository prescriptionTemplateRepository;

    private final Random random = new Random(42);

    @Override
    public void run(String... args) {
        if (departmentRepository.count() > 0) {
            log.info("种子数据已存在，跳过初始化");
            return;
        }
        log.info("开始初始化种子数据（Phase 3 全量演示数据）...");

        List<Department> depts = seedDepartments();
        List<Doctor> doctors = seedDoctors(depts);
        seedUsers(doctors);
        List<Drug> drugs = seedDrugs();
        List<Patient> patients = seedPatients();
        seedPatientUsers(patients);
        Map<Long, Schedule> todayMorning = seedSchedules(doctors);
        seedTodayAppointments(doctors, patients, todayMorning);
        seedPastAppointments(doctors, patients);
        seedHistory(patients, doctors, drugs, depts);
        seedInpatient(patients, doctors, depts);
        seedEmergency(patients, doctors, depts);
        seedSurgery(patients, doctors, depts);
        seedWarehouse(drugs);
        seedDrugInteractions(drugs);
        seedSupplies();
        seedEmrTemplates();
        seedICU();
        seedLab();
        seedPacs();
        seedInternetHospital();
        seedTwinData(patients, doctors, depts);

        log.info("种子数据初始化完成：科室{}、医生{}、患者{}、药品{}、号源{}、预约{}、床位{}",
                depts.size(), doctors.size(), patients.size(), drugs.size(),
                scheduleRepository.count(), appointmentRepository.count(), bedRepository.count());
    }

    // ---------- 基础数据 ----------

    private List<Department> seedDepartments() {
        String[][] defs = {
                {"IN", "内科", "内科", "门诊楼2楼", "心血管、呼吸、消化等内科疾病诊疗", "50.00"},
                {"SU", "外科", "外科", "门诊楼3楼", "普外、骨科、神经外科等手术诊疗", "60.00"},
                {"OB", "妇产科", "妇产科", "门诊楼4楼", "妇科疾病、产前检查、分娩服务", "55.00"},
                {"PED", "儿科", "内科", "门诊楼4楼", "儿童常见疾病诊疗", "40.00"},
                {"EM", "急诊科", "急诊", "门诊楼1楼", "24小时急诊救治", "80.00"},
                {"OP", "眼科", "五官", "门诊楼5楼", "眼部疾病诊疗与视力矫正", "45.00"},
                {"ENT", "耳鼻喉科", "五官", "门诊楼5楼", "耳鼻咽喉疾病诊疗", "45.00"},
                {"DER", "皮肤科", "皮肤", "门诊楼5楼", "皮肤疾病与过敏诊疗", "40.00"},
        };
        List<Department> list = new ArrayList<>();
        for (String[] d : defs) {
            Department dept = new Department();
            dept.setCode(d[0]);
            dept.setName(d[1]);
            dept.setCategory(d[2]);
            dept.setLocation(d[3]);
            dept.setIntro(d[4]);
            dept.setStatus(1);
            list.add(departmentRepository.save(dept));
        }
        return list;
    }

    private List<Doctor> seedDoctors(List<Department> depts) {
        String[][] defs = {
                {"张伟", "主任医师", "1", "擅长心血管疾病诊治，从医30年"},
                {"李娜", "副主任医师", "2", "消化内科专家，内镜操作熟练"},
                {"陈建国", "主任医师", "1", "心血管介入治疗专家"},
                {"刘洋", "主治医师", "1", "呼吸系统疾病诊疗"},
                {"王强", "主任医师", "1", "普外科专家，擅长微创手术"},
                {"周军", "副主任医师", "1", "骨科创伤与关节置换"},
                {"孙丽", "主任医师", "2", "围产医学专家"},
                {"吴敏", "副主任医师", "2", "妇科肿瘤与微创手术"},
                {"赵敏", "主治医师", "2", "儿童呼吸道疾病诊疗"},
                {"冯刚", "副主任医师", "1", "新生儿疾病诊疗"},
                {"郑华", "主任医师", "1", "急危重症救治"},
                {"许涛", "主治医师", "1", "急诊外科"},
                {"何芳", "副主任医师", "2", "白内障与青光眼手术"},
                {"林芳", "主治医师", "2", "小儿眼科与斜弱视"},
                {"吕明", "主任医师", "1", "耳科疾病与人工耳蜗"},
                {"施雨", "副主任医师", "2", "鼻窦炎与过敏性鼻炎"},
                {"徐凯", "主治医师", "1", "痤疮与湿疹诊疗"},
                {"高翔", "副主任医师", "1", "银屑病与皮肤免疫疾病"},
                {"张磊", "主治医师", "1", "消化系统疾病"},
                {"陈静", "主治医师", "2", "内分泌与代谢疾病"},
        };
        String[] titles = new String[]{"主任医师", "副主任医师", "主治医师"};
        List<Doctor> list = new ArrayList<>();
        for (int i = 0; i < defs.length; i++) {
            String[] d = defs[i];
            // 均匀分布到科室：0内科 1外科 2妇产科 3儿科 4急诊 5眼科 6耳鼻喉 7皮肤
            Department dept = depts.get(i % depts.size());
            Doctor doc = new Doctor();
            doc.setDeptId(dept.getId());
            doc.setName(d[0]);
            doc.setTitle(d[1]);
            doc.setGender(Integer.parseInt(d[2]));
            doc.setIntro(d[3]);
            doc.setStatus(1);
            list.add(doctorRepository.save(doc));
        }
        return list;
    }

    private void seedUsers(List<Doctor> doctors) {
        user("admin", "123456", "系统管理员", Role.ADMIN, null);
        user("doctor1", "123456", doctors.get(0).getName(), Role.DOCTOR, doctors.get(0).getId());
        user("doctor2", "123456", doctors.get(4).getName(), Role.DOCTOR, doctors.get(4).getId());
        user("nurse1", "123456", "王秀英", Role.NURSE, null);
        user("reg1", "123456", "刘倩", Role.REGISTRAR, null);
        user("pharm1", "123456", "陈晨", Role.PHARMACIST, null);
        user("tech1", "123456", "赵工", Role.TECHNICIAN, null);
    }

    private void user(String username, String password, String name, Role role, Long doctorId) {
        User u = new User();
        u.setUsername(username);
        String salt = randomHex(8);
        u.setPasswordHash(salt + ":" + sha256(salt + password));
        u.setName(name);
        u.setRole(role);
        u.setDoctorId(doctorId);
        u.setStatus(1);
        userRepository.save(u);
    }

    /** 患者移动端账号（前 3 位患者，密码 123456）。 */
    private void seedPatientUsers(List<Patient> patients) {
        if (patients.isEmpty()) {
            log.warn("跳过患者账号：无患者数据");
            return;
        }
        int n = Math.min(3, patients.size());
        for (int i = 0; i < n; i++) {
            Patient p = patients.get(i);
            User u = new User();
            u.setUsername("patient" + (i + 1));
            String salt = randomHex(8);
            u.setPasswordHash(salt + ":" + sha256(salt + "123456"));
            u.setName(p.getName());
            u.setRole(Role.PATIENT);
            u.setPatientId(p.getId());
            u.setStatus(1);
            userRepository.save(u);
        }
        log.info("患者账号：已为 {} 位患者开通移动端账号（patient1~patient{}，密码 123456）", n, n);
    }

    private List<Drug> seedDrugs() {
        Object[][] defs = {
                {"阿莫西林胶囊", "0.25g*24粒", "盒", "12.50", "西药", 1},
                {"头孢克肟分散片", "50mg*12片", "盒", "28.00", "西药", 1},
                {"头孢曲松钠注射剂", "1g/支", "支", "15.80", "西药", 2},
                {"阿奇霉素分散片", "0.25g*6片", "盒", "22.40", "西药", 1},
                {"左氧氟沙星片", "0.5g*7片", "盒", "19.90", "西药", 1},
                {"甲硝唑片", "0.2g*100片", "瓶", "8.50", "西药", 1},
                {"布洛芬缓释胶囊", "0.3g*20粒", "盒", "16.80", "西药", 0},
                {"对乙酰氨基酚片", "0.5g*16片", "盒", "6.50", "西药", 0},
                {"阿司匹林肠溶片", "100mg*30片", "盒", "11.20", "西药", 0},
                {"华法林钠片", "2.5mg*60片", "盒", "32.00", "西药", 0},
                {"硝苯地平缓释片", "20mg*30片", "盒", "25.60", "西药", 0},
                {"苯磺酸氨氯地平片", "5mg*28片", "盒", "38.90", "西药", 0},
                {"美托洛尔缓释片", "47.5mg*7片", "盒", "29.50", "西药", 0},
                {"盐酸二甲双胍缓释片", "0.5g*30片", "盒", "18.60", "西药", 0},
                {"格列美脲片", "2mg*12片", "盒", "27.30", "西药", 0},
                {"奥美拉唑肠溶胶囊", "20mg*14粒", "盒", "21.80", "西药", 0},
                {"铝碳酸镁咀嚼片", "0.5g*20片", "盒", "15.00", "西药", 0},
                {"多潘立酮片", "10mg*30片", "盒", "17.40", "西药", 0},
                {"蒙脱石散", "3g*10袋", "盒", "14.90", "西药", 0},
                {"氯雷他定片", "10mg*6片", "盒", "13.20", "西药", 0},
                {"地塞米松磷酸钠注射液", "5mg/支", "支", "2.80", "西药", 0},
                {"维生素C片", "100mg*100片", "瓶", "5.00", "西药", 0},
                {"复方甘草片", "100片", "瓶", "9.80", "西药", 0},
                {"连花清瘟胶囊", "0.35g*24粒", "盒", "14.50", "中成药", 0},
                {"蓝芩口服液", "10ml*6支", "盒", "32.00", "中成药", 0},
                {"六味地黄丸", "200丸", "瓶", "22.00", "中成药", 0},
                {"速效救心丸", "40mg*60丸", "瓶", "28.50", "中成药", 0},
                {"生理盐水", "250ml/瓶", "瓶", "3.50", "西药", 0},
                {"碘伏消毒液", "500ml/瓶", "瓶", "12.00", "西药", 0},
                {"开塞露", "20ml/支", "支", "4.50", "西药", 0},
        };
        List<Drug> list = new ArrayList<>();
        for (int i = 0; i < defs.length; i++) {
            Object[] d = defs[i];
            Drug drug = new Drug();
            drug.setCode(String.format("D%03d", i + 1));
            drug.setName((String) d[0]);
            drug.setSpec((String) d[1]);
            drug.setUnit((String) d[2]);
            drug.setPrice(new BigDecimal((String) d[3]));
            drug.setCategory((String) d[4]);
            drug.setAntibioticLevel((Integer) d[5]);
            drug.setStock(200 + random.nextInt(800));
            drug.setPrescriptionRequired(true);
            drug.setStatus(1);
            list.add(drugRepository.save(drug));
        }
        // 给部分药品设置过敏标签和日剂量上限（索引与上面 defs 顺序一致）
        Object[][] meta = {
                // 日剂量上限（mg/日）、过敏标签
                {500, "青霉素"},      // 1. 阿莫西林
                {400, "头孢,头孢克肟"}, // 2. 头孢克肟
                {4000, "头孢,头孢曲松"}, // 3. 头孢曲松
                {2000, ""},           // 4. 阿奇
                {1000, ""},           // 5. 左氧
                {2000, ""},           // 6. 甲硝唑
                {1200, ""},           // 7. 布洛芬
                {4000, ""},           // 8. 对乙酰
                {100, ""},            // 9. 阿司匹林（长期小剂量）
                {10, ""},             // 10. 华法林（窄治疗窗，防出血）
                {120, ""},            // 11. 硝苯地平
                {20, ""},             // 12. 氨氯地平
                {400, ""},            // 13. 美托洛尔
                {2550, ""},           // 14. 二甲双胍
                {8, ""},              // 15. 格列美脲
                {80, ""},             // 16. 奥美拉唑
                {3000, ""},           // 17. 铝碳酸镁
                {80, ""},             // 18. 多潘立酮
                {12000, ""},          // 19. 蒙脱石散（按 g 计，这里放大）
                {10, ""},             // 20. 氯雷他定
                {40, ""},             // 21. 地塞米松
                {2000, ""},           // 22. 维生素C
                {12, ""},             // 23. 复方甘草（按片）
                {6, ""},              // 24. 连花清瘟
                {60, ""},             // 25. 蓝芩
                {0, ""},              // 26. 六味（中成药无严格上限）
                {0, ""},              // 27. 速效救心丸
                {0, ""},              // 28. 生理盐水
                {0, ""},              // 29. 碘伏
                {0, ""},              // 30. 开塞露
        };
        for (int i = 0; i < Math.min(list.size(), meta.length); i++) {
            Drug d = list.get(i);
            int max = (Integer) meta[i][0];
            String tags = (String) meta[i][1];
            if (max > 0) d.setDailyMaxDose(max);
            if (tags != null && !tags.isEmpty()) d.setAllergyTags(tags);
            drugRepository.save(d);
        }
        return list;
    }

    private List<Patient> seedPatients() {
        String[] surnames = {"张", "王", "李", "赵", "刘", "陈", "杨", "黄", "周", "吴",
                "徐", "孙", "马", "朱", "胡", "郭", "何", "林", "罗", "郑"};
        String[] givens = {"伟", "芳", "娜", "敏", "静", "磊", "军", "洋", "勇", "艳",
                "杰", "涛", "明", "超", "秀英", "霞", "平", "刚", "桂兰", "文轩",
                "子涵", "雨欣", "浩然", "欣怡", "宇轩"};
        String[] cities = {"东城区", "西城区", "朝阳区", "海淀区", "丰台区", "石景山区"};
        List<Patient> list = new ArrayList<>();
        for (int i = 1; i <= 100; i++) {
            Patient p = new Patient();
            p.setName(surnames[random.nextInt(surnames.length)] + givens[random.nextInt(givens.length)]);
            p.setGender(random.nextBoolean() ? 1 : 2);
            // 唯一身份证：地区码 + 出生日期 + 4位序号
            int year = 1950 + random.nextInt(60);
            int month = 1 + random.nextInt(12);
            int day = 1 + random.nextInt(28);
            String idCard = String.format("110101%04d%02d%02d%04d", year, month, day, i);
            p.setIdCard(idCard);
            p.setPhone(String.format("13%09d", 100000000 + i));
            p.setBirthDate(LocalDate.of(year, month, day));
            p.setAddress("北京市" + cities[random.nextInt(cities.length)] + "某街道" + (10 + random.nextInt(90)) + "号院");
            list.add(patientRepository.save(p));
        }

        // 给所有患者填充 ECG 信号文件路径（用于 AI 双分支神经网络判读）
        String signalDir = "D:/paper/paper1/dataset/ptb-xl-a-large-publicly-available-electrocardiography-dataset-1.0.3/signals_npy/";
        for (Patient p : list) {
            p.setEcgFilePath(signalDir + p.getId() + ".npy");
            patientRepository.save(p);
        }
        // 保证演示主角：1=张三（男）2=李静（女）
        Patient p1 = list.get(0);
        p1.setName("张三");
        p1.setGender(1);
        p1.setIdCard("110101199001011234");
        p1.setPhone("13800000001");
        p1.setBirthDate(LocalDate.of(1990, 1, 1));
        p1.setAddress("北京市东城区某街道56号院");
        patientRepository.save(p1);
        Patient p2 = list.get(1);
        p2.setName("李静");
        p2.setGender(2);
        p2.setIdCard("110101198505152345");
        p2.setPhone("13800000002");
        p2.setBirthDate(LocalDate.of(1985, 5, 15));
        p2.setAddress("北京市海淀区某街道78号院");
        patientRepository.save(p2);

        // 给演示主角加过敏史，用于过敏禁忌测试
        p1.setAllergyHistory("青霉素,头孢类");
        p1.setPastHistory("高血压病史5年，2型糖尿病3年");
        patientRepository.save(p1);
        p2.setAllergyHistory("磺胺类");
        p2.setPastHistory("无");
        patientRepository.save(p2);
        // 再给几个随机患者加过敏史
        String[] allergyPools = {"青霉素", "头孢", "磺胺", "阿司匹林", "华法林"};
        for (int i = 2; i < Math.min(list.size(), 20); i++) {
            Patient p = list.get(i);
            String a = allergyPools[random.nextInt(allergyPools.length)];
            String existing = p.getAllergyHistory();
            p.setAllergyHistory(existing == null ? a : existing + "," + a);
            patientRepository.save(p);
        }
        return list;
    }

    private Map<Long, Schedule> seedSchedules(List<Doctor> doctors) {
        Map<Long, Schedule> todayMorning = new HashMap<>();
        for (Doctor d : doctors) {
            BigDecimal fee = new BigDecimal(d.getTitle().contains("主任") ? "60.00" : "50.00");
            for (int i = 0; i < 7; i++) {
                LocalDate date = LocalDate.now().plusDays(i);
                for (TimeSlot slot : new TimeSlot[]{TimeSlot.MORNING, TimeSlot.AFTERNOON}) {
                    Schedule s = schedule(d.getId(), d.getDeptId(), date, slot, 20, fee);
                    if (i == 0 && slot == TimeSlot.MORNING) {
                        todayMorning.put(d.getId(), s);
                    }
                }
            }
        }
        return todayMorning;
    }

    private Schedule schedule(Long doctorId, Long deptId, LocalDate date, TimeSlot slot, int quota, BigDecimal fee) {
        Schedule s = new Schedule();
        s.setDoctorId(doctorId);
        s.setDeptId(deptId);
        s.setVisitDate(date);
        s.setTimeSlot(slot);
        s.setTotalQuota(quota);
        s.setBookedCount(0);
        s.setFee(fee);
        s.setStatus(1);
        return scheduleRepository.save(s);
    }

    // ---------- 预约 ----------

    private void seedTodayAppointments(List<Doctor> doctors, List<Patient> patients, Map<Long, Schedule> todayMorning) {
        LocalDate today = LocalDate.now();
        int seq = 0;
        for (int di = 0; di < doctors.size(); di++) {
            Doctor d = doctors.get(di);
            Schedule s = todayMorning.get(d.getId());
            if (s == null) {
                continue;
            }
            int count = (di == 0) ? 3 : (di < 8 ? 2 : 1);
            for (int k = 0; k < count && s.getBookedCount() < s.getTotalQuota(); k++) {
                Patient p = patients.get(seq % patients.size());
                seq++;
                book(s, p, today, AppointmentStatus.BOOKED);
            }
        }
    }

    /** 近6日历史预约（VISITED 为主，撑起趋势图）。 */
    private void seedPastAppointments(List<Doctor> doctors, List<Patient> patients) {
        LocalDate today = LocalDate.now();
        for (int back = 6; back >= 1; back--) {
            LocalDate date = today.minusDays(back);
            int n = 6 + random.nextInt(8);
            for (int k = 0; k < n; k++) {
                Doctor d = doctors.get(random.nextInt(doctors.size()));
                BigDecimal fee = new BigDecimal(d.getTitle().contains("主任") ? "60.00" : "50.00");
                Schedule s = schedule(d.getId(), d.getDeptId(), date, TimeSlot.MORNING, 20, fee);
                Patient p = patients.get(random.nextInt(patients.size()));
                AppointmentStatus st = random.nextInt(10) < 8 ? AppointmentStatus.VISITED : AppointmentStatus.CANCELLED;
                Appointment appt = book(s, p, date, st);
                if (st == AppointmentStatus.VISITED) {
                    // 历史就诊视为已缴费
                    appt.setPayStatus(PayStatus.PAID);
                    appointmentRepository.save(appt);
                    ChargeItem c = charge(appt, date.atTime(9, random.nextInt(30)));
                    c.setStatus(ChargeStatus.PAID);
                    chargeItemRepository.save(c);
                }
            }
        }
    }

    private Appointment book(Schedule s, Patient p, LocalDate date, AppointmentStatus status) {
        Appointment appt = new Appointment();
        appt.setPatientId(p.getId());
        appt.setScheduleId(s.getId());
        appt.setDoctorId(s.getDoctorId());
        appt.setDeptId(s.getDeptId());
        appt.setVisitDate(date);
        appt.setTimeSlot(s.getTimeSlot());
        appt.setSeqNo(s.getBookedCount() + 1);
        appt.setFee(s.getFee());
        appt.setStatus(status);
        appt.setPayStatus(PayStatus.UNPAID);
        appt.setAppointmentNo("A" + date.format(DateTimeFormatter.BASIC_ISO_DATE)
                + String.format("%04d", s.getId() % 10000)
                + String.format("%03d", appt.getSeqNo()));
        s.setBookedCount(s.getBookedCount() + 1);
        scheduleRepository.save(s);
        return appointmentRepository.save(appt);
    }

    private ChargeItem charge(Appointment appt, LocalDateTime paidAt) {
        ChargeItem c = new ChargeItem();
        c.setPatientId(appt.getPatientId());
        c.setCategory(ChargeItem.CAT_REGISTRATION);
        c.setItemName("挂号费");
        c.setBizNo(appt.getAppointmentNo());
        c.setAmount(appt.getFee() == null ? BigDecimal.ZERO : appt.getFee());
        c.setStatus(ChargeStatus.UNPAID);
        c.setPaidAt(paidAt);
        return chargeItemRepository.save(c);
    }

    // ---------- 历史就诊演示数据（患者360 / 收费 / 药房） ----------

    private void seedHistory(List<Patient> patients, List<Doctor> doctors, List<Drug> drugs, List<Department> depts) {
        Patient p1 = patients.get(0);
        Patient p2 = patients.get(1);
        Doctor d1 = doctors.get(0);
        Drug amox = drugs.get(0);
        Drug ibuprofen = drugs.get(6);

        // 患者张三：20天前 就诊+病历+血常规+处方(已发药)+费用已结
        LocalDateTime t1 = LocalDate.now().minusDays(20).atTime(10, 15);
        Visit v1 = visit(p1, d1, depts.get(0).getId(), VisitStatus.COMPLETED, t1, t1.plusMinutes(25));
        record(v1, "咽痛、咳嗽3天，伴低热",
                "患者3天前受凉后出现咽痛、干咳，伴低热，体温最高37.8℃，自服感冒药效果欠佳。",
                "既往体健，否认高血压、糖尿病等慢性病史。",
                "咽部充血，扁桃体不大，双肺呼吸音清，未闻及干湿性啰音。",
                "急性上呼吸道感染 (J00.x)",
                "对症治疗，多饮水休息；如症状加重及时复诊。", 85);
        exam(v1, ExamType.LIS, "血常规五分类", ExamStatus.REPORTED,
                "WBC 11.2×10^9/L ↑，中性粒细胞比例 78% ↑，CRP 24mg/L ↑",
                "符合细菌感染血象改变", t1.plusHours(1));
        Prescription rx1 = prescription(v1, PrescriptionStatus.DISPENSED, t1.plusMinutes(20));
        addItem(rx1, amox, 2, "口服", "0.5g", "tid", 7);
        addItem(rx1, ibuprofen, 1, "口服", "0.3g", "bid", 5);
        payPatient(p1, t1.plusMinutes(30), rx1, v1, "L" + t1.format(DateTimeFormatter.ofPattern("yyyyMMdd")) + "001");

        // 患者张三：5天前 复诊
        LocalDateTime t2 = LocalDate.now().minusDays(5).atTime(9, 30);
        Visit v2 = visit(p1, d1, depts.get(0).getId(), VisitStatus.COMPLETED, t2, t2.plusMinutes(15));
        record(v2, "咽痛咳嗽较前缓解，仍有干咳",
                "服药3天后咽痛明显缓解，仍有夜间干咳，无发热。",
                "同前。", "咽部稍充血，双肺未闻及干湿性啰音。",
                "感染后咳嗽 (J00.x)", "继续对症止咳，1周后复诊。", 92);
        payRegistrationOnly(p1, t2, v1);

        // 患者李静：10天前 就诊+病历+费用已结；另留一笔未缴挂号费（收费处演示）
        LocalDateTime t3 = LocalDate.now().minusDays(10).atTime(15, 0);
        Visit v3 = visit(p2, doctors.get(1), depts.get(0).getId(), VisitStatus.COMPLETED, t3, t3.plusMinutes(20));
        record(v3, "反酸、烧心2周，餐后明显",
                "2周前无明显诱因出现反酸、烧心，餐后加重，偶有胸骨后隐痛。",
                "否认药物过敏史。",
                "腹平软，上腹轻压痛，无反跳痛。",
                "胃食管反流病 (K21.x)",
                "奥美拉唑 20mg qd 口服，餐前30分钟；避免饱餐及高脂饮食。", 95);
        exam(v3, ExamType.ECG, "十二导联心电图", ExamStatus.REPORTED,
                "窦性心律，心率76次/分，各导联ST-T未见明显异常",
                "正常心电图", t3.plusMinutes(40));
        payPatient(p2, t3.plusMinutes(45), null, v3, "L" + t3.format(DateTimeFormatter.ofPattern("yyyyMMdd")) + "002");

        // 李静未缴挂号费（今天，收费处待缴演示）
        ChargeItem unpaid = new ChargeItem();
        unpaid.setPatientId(p2.getId());
        unpaid.setCategory(ChargeItem.CAT_REGISTRATION);
        unpaid.setItemName("挂号费·内科·李娜");
        unpaid.setBizNo("A" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + "0001" + "099");
        unpaid.setAmount(new BigDecimal("50.00"));
        unpaid.setStatus(ChargeStatus.UNPAID);
        chargeItemRepository.save(unpaid);
    }

    private Visit visit(Patient p, Doctor d, Long deptId, VisitStatus status, LocalDateTime start, LocalDateTime end) {
        Visit v = new Visit();
        v.setVisitNo("V" + start.format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + String.format("%03d", random.nextInt(1000)));
        v.setPatientId(p.getId());
        v.setDoctorId(d.getId());
        v.setDeptId(deptId);
        v.setVisitType(VisitType.OUTPATIENT);
        v.setStatus(status);
        v.setStartedAt(start);
        v.setEndedAt(end);
        v.setCreatedAt(start);
        return visitRepository.save(v);
    }

    private void record(Visit v, String chief, String present, String past, String physical, String diagnosis, String plan, int score) {
        MedicalRecord r = new MedicalRecord();
        r.setRecordNo("MR" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS")) + String.format("%03d", random.nextInt(1000)));
        r.setVisitId(v.getId());
        r.setPatientId(v.getPatientId());
        r.setDoctorId(v.getDoctorId());
        r.setChiefComplaint(chief);
        r.setPresentIllness(present);
        r.setPastHistory(past);
        r.setPhysicalExam(physical);
        r.setDiagnosis(diagnosis);
        r.setPlan(plan);
        r.setAiQcScore(score);
        r.setAiQcIssues("[]");
        r.setCreatedAt(LocalDateTime.now());
        recordRepository.save(r);
    }

    private ExamRequest exam(Visit v, ExamType type, String itemName, ExamStatus status,
                             String reportText, String conclusion, LocalDateTime reportedAt) {
        ExamRequest e = new ExamRequest();
        String prefix = type == ExamType.LIS ? "L" : type == ExamType.PACS ? "P" : "E";
        e.setExamNo(prefix + reportedAt.format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + String.format("%03d", random.nextInt(1000)));
        e.setVisitId(v.getId());
        e.setPatientId(v.getPatientId());
        e.setDoctorId(v.getDoctorId());
        e.setExamType(type);
        e.setItemName(itemName);
        e.setStatus(status);
        if (status == ExamStatus.REPORTED) {
            e.setReportText(reportText);
            e.setReportConclusion(conclusion);
            e.setReporterId(7L);
            e.setReportedAt(reportedAt);
        }
        e.setFee(type == ExamType.LIS ? new BigDecimal("45.00") : type == ExamType.PACS ? new BigDecimal("240.00") : new BigDecimal("60.00"));
        e.setCreatedAt(reportedAt.minusHours(1));
        return examRepository.save(e);
    }

    private Prescription prescription(Visit v, PrescriptionStatus status, LocalDateTime createdAt) {
        Prescription rx = new Prescription();
        rx.setPrescriptionNo("RX" + createdAt.format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + String.format("%03d", random.nextInt(1000)));
        rx.setVisitId(v.getId());
        rx.setPatientId(v.getPatientId());
        rx.setDoctorId(v.getDoctorId());
        rx.setStatus(status);
        rx.setTotalAmount(BigDecimal.ZERO);
        rx.setReviewNotes("[]");
        rx.setCreatedAt(createdAt);
        return prescriptionRepository.save(rx);
    }

    private void addItem(Prescription rx, Drug drug, int qty, String usage, String dosage, String freq, int days) {
        PrescriptionItem item = new PrescriptionItem();
        item.setPrescription(rx);
        item.setDrugId(drug.getId());
        item.setDrugName(drug.getName());
        item.setDrugSpec(drug.getSpec());
        item.setQuantity(qty);
        item.setUsage(usage);
        item.setDosage(dosage);
        item.setFrequency(freq);
        item.setDays(days);
        item.setUnitPrice(drug.getPrice());
        item.setAmount(drug.getPrice().multiply(BigDecimal.valueOf(qty)));
        rx.getItems().add(item);
        rx.setTotalAmount(rx.getTotalAmount().add(item.getAmount()));
        prescriptionRepository.save(rx);
        // 历史处方同步扣库存
        drug.setStock(Math.max(0, drug.getStock() - qty));
        drugRepository.save(drug);
    }

    private void payPatient(Patient p, LocalDateTime paidAt, Prescription rx, Visit visit, String extraBizNo) {
        Payment pay = new Payment();
        pay.setInvoiceNo("FP" + paidAt.format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS")));
        pay.setPatientId(p.getId());
        pay.setVisitId(visit != null ? visit.getId() : null);
        BigDecimal total = BigDecimal.ZERO;
        pay.setAmount(total);
        pay.setChannel(PayChannel.WECHAT);
        pay.setCashierId(5L);
        pay.setPaidAt(paidAt);
        // 占位金额在下面统一结清后回填
        List<ChargeItem> items = new ArrayList<>();
        if (visit != null) {
            ChargeItem reg = new ChargeItem();
            reg.setVisitId(visit.getId());
            reg.setPatientId(p.getId());
            reg.setCategory(ChargeItem.CAT_REGISTRATION);
            reg.setItemName("挂号费·内科");
            reg.setBizNo(visit.getVisitNo());
            reg.setAmount(new BigDecimal("50.00"));
            reg.setStatus(ChargeStatus.PAID);
            reg.setPaidAt(paidAt);
            items.add(chargeItemRepository.save(reg));

            if (rx != null) {
                ChargeItem drug = new ChargeItem();
                drug.setVisitId(visit.getId());
                drug.setPatientId(p.getId());
                drug.setCategory(ChargeItem.CAT_DRUG);
                drug.setItemName("药费·" + rx.getPrescriptionNo());
                drug.setBizNo(rx.getPrescriptionNo());
                drug.setAmount(rx.getTotalAmount());
                drug.setStatus(ChargeStatus.PAID);
                drug.setPaidAt(paidAt);
                items.add(chargeItemRepository.save(drug));
            }
            if (extraBizNo != null) {
                ChargeItem lab = new ChargeItem();
                lab.setVisitId(visit.getId());
                lab.setPatientId(p.getId());
                lab.setCategory(ChargeItem.CAT_EXAM);
                lab.setItemName("检查检验费");
                lab.setBizNo(extraBizNo);
                lab.setAmount(new BigDecimal("45.00"));
                lab.setStatus(ChargeStatus.PAID);
                lab.setPaidAt(paidAt);
                items.add(chargeItemRepository.save(lab));
            }
        }
        total = items.stream().map(ChargeItem::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        pay.setAmount(total);
        paymentRepository.save(pay);
    }

    // ---------- 住院管理演示数据（Phase 4）----------

    /** 生成 8 张床位（3 病区）+ 2 名在院患者（含医嘱与护理记录）+ 1 名已出院。 */
    private void seedInpatient(List<Patient> patients, List<Doctor> doctors, List<Department> depts) {
        // 病区归属「内科」「外科」
        Department internal = depts.stream().filter(d -> "内科".equals(d.getName())).findFirst().orElse(depts.get(0));
        Department surgery = depts.stream().filter(d -> "外科".equals(d.getName())).findFirst()
                .orElseGet(() -> depts.stream().filter(d -> d.getCategory() != null && d.getCategory().contains("外"))
                        .findFirst().orElse(depts.get(1)));

        List<Bed> beds = new ArrayList<>();
        String[] wards = {"内科一病区", "内科一病区", "内科一病区", "内科一病区",
                "外科一病区", "外科一病区", "外科一病区", "外科一病区"};
        for (int i = 0; i < 8; i++) {
            Bed b = new Bed();
            b.setBedNo(String.format("%02d-%02d", i / 4 + 1, i % 4 + 1));
            b.setWardName(wards[i]);
            b.setDeptId(i < 4 ? internal.getId() : surgery.getId());
            b.setDeptName(i < 4 ? internal.getName() : surgery.getName());
            b.setGenderLimit(0);
            b.setStatus(BedStatus.EMPTY);
            beds.add(bedRepository.save(b));
        }

        // 患者3 在院：内科一病区 1床，高血压3级，主管医生 doctor1
        if (patients.size() >= 3 && doctors.size() >= 2) {
            Patient p3 = patients.get(2);
            Doctor d1 = doctors.get(0);
            Bed bed1 = beds.get(0);
            bed1.setStatus(BedStatus.OCCUPIED);
            bed1.setOccupiedBy(p3.getId());
            bedRepository.save(bed1);

            InpatientAdmission adm1 = new InpatientAdmission();
            adm1.setAdmissionNo("ADM" + LocalDateTime.now().minusDays(3).format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + "0001");
            adm1.setPatientId(p3.getId());
            adm1.setDeptId(internal.getId());
            adm1.setDoctorId(d1.getId());
            adm1.setBedId(bed1.getId());
            adm1.setAdmissionTime(LocalDateTime.now().minusDays(3));
            adm1.setAdmissionDiagnosis("高血压病3级（极高危）");
            adm1.setDeposit(new BigDecimal("3000.00"));
            adm1.setStatus(AdmissionStatus.ADMITTED);
            admissionRepository.save(adm1);

            // 长期医嘱：氨氯地平 + 低盐饮食；临时医嘱：急查心电图
            order(adm1, p3, d1, OrderType.LONG_TERM, OrderCategory.DRUG,
                    "苯磺酸氨氯地平片", "口服", "5mg", "qd", 30, OrderStatus.ACTIVE);
            order(adm1, p3, d1, OrderType.LONG_TERM, OrderCategory.NURSING,
                    "低盐低脂饮食", null, null, null, null, OrderStatus.ACTIVE);
            order(adm1, p3, d1, OrderType.TEMPORARY, OrderCategory.EXAM,
                    "常规十二导联心电图", null, null, null, null, OrderStatus.ACTIVE);

            // 护理记录2条
            nursing(adm1, p3, 36.6, 76, 18, 145, 88, 98, 0, "清醒", "监测血压 q8h", null);
            nursing(adm1, p3, 36.7, 78, 18, 138, 82, 98, 0, "清醒", "指导用药", null);
        }

        // 患者4 外科一病区 5床，阑尾炎术后，主管医生 doctor2
        if (patients.size() >= 4 && doctors.size() >= 5) {
            Patient p4 = patients.get(3);
            Doctor d5 = doctors.get(4);
            Bed bed5 = beds.get(4);
            bed5.setStatus(BedStatus.OCCUPIED);
            bed5.setOccupiedBy(p4.getId());
            bedRepository.save(bed5);

            InpatientAdmission adm2 = new InpatientAdmission();
            adm2.setAdmissionNo("ADM" + LocalDateTime.now().minusDays(1).format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + "0002");
            adm2.setPatientId(p4.getId());
            adm2.setDeptId(surgery.getId());
            adm2.setDoctorId(d5.getId());
            adm2.setBedId(bed5.getId());
            adm2.setAdmissionTime(LocalDateTime.now().minusDays(1));
            adm2.setAdmissionDiagnosis("急性化脓性阑尾炎（腹腔镜术后）");
            adm2.setDeposit(new BigDecimal("5000.00"));
            adm2.setStatus(AdmissionStatus.ADMITTED);
            admissionRepository.save(adm2);

            order(adm2, p4, d5, OrderType.LONG_TERM, OrderCategory.DRUG,
                    "头孢呋辛钠", "静脉滴注", "1.5g", "q12h", 5, OrderStatus.ACTIVE);
            order(adm2, p4, d5, OrderType.LONG_TERM, OrderCategory.DRUG,
                    "甲硝唑注射液", "静脉滴注", "0.5g", "q8h", 5, OrderStatus.ACTIVE);
            order(adm2, p4, d5, OrderType.LONG_TERM, OrderCategory.NURSING,
                    "禁食水、胃肠减压", null, null, null, null, OrderStatus.ACTIVE);
            order(adm2, p4, d5, OrderType.TEMPORARY, OrderCategory.TREATMENT,
                    "切口换药", null, null, null, null, OrderStatus.ACTIVE);

            nursing(adm2, p4, 37.8, 92, 20, 118, 76, 97, 3, "清醒", "术后6小时心电监护", "切口敷料干燥");
        }

        // 1 张消毒备用床
        beds.get(6).setStatus(BedStatus.CLEANING);
        bedRepository.save(beds.get(6));
    }

    private InpatientOrder order(InpatientAdmission adm, Patient p, Doctor d,
                                  OrderType type, OrderCategory cat, String content,
                                  String usage, String dosage, String freq,
                                  Integer days, OrderStatus status) {
        InpatientOrder o = new InpatientOrder();
        o.setOrderNo("ORD" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%04d", random.nextInt(10000)));
        o.setAdmissionId(adm.getId());
        o.setPatientId(p.getId());
        o.setOrderType(type);
        o.setCategory(cat);
        o.setContent(content);
        o.setUsage(usage);
        o.setDosage(dosage);
        o.setFrequency(freq);
        o.setDays(days);
        o.setDoctorId(d.getId());
        o.setStartTime(LocalDateTime.now().minusDays(random.nextInt(3)));
        o.setStatus(status);
        return orderRepository.save(o);
    }

    private NursingRecord nursing(InpatientAdmission adm, Patient p,
                                   Double t, int pulse, int rr, int sys, int dia,
                                   int spo2, int pain, String consciousness,
                                   String measures, String notes) {
        NursingRecord r = new NursingRecord();
        r.setAdmissionId(adm.getId());
        r.setPatientId(p.getId());
        r.setRecordTime(LocalDateTime.now().minusHours(random.nextInt(24) + 1));
        r.setNurseId(4L); // nurse1
        r.setTemperature(t);
        r.setPulse(pulse);
        r.setRespiration(rr);
        r.setSystolic(sys);
        r.setDiastolic(dia);
        r.setSpo2(spo2);
        r.setPainScore(pain);
        r.setConsciousness(consciousness);
        r.setNursingMeasures(measures);
        r.setNotes(notes);
        return nursingRepository.save(r);
    }

    // ---------- 急诊管理演示数据（Phase 5）----------

    /** 5 条分诊记录覆盖 I-V 级：胸痛(I级/绿色通道)、卒中(I级)、外伤(II级)、急腹症(III级)、普通感冒(IV级) + 1 留观。 */
    private void seedEmergency(List<Patient> patients, List<Doctor> doctors, List<Department> depts) {
        if (patients.size() < 6) return;
        Patient p1 = patients.get(5); // 急性胸痛
        Patient p2 = patients.size() > 6 ? patients.get(6) : patients.get(0); // 卒中
        Patient p3 = patients.size() > 7 ? patients.get(7) : patients.get(1); // 外伤
        Patient p4 = patients.size() > 8 ? patients.get(8) : patients.get(2); // 急腹症
        Patient p5 = patients.size() > 9 ? patients.get(9) : patients.get(3); // 普通感冒
        Long nurseId = 4L; // nurse1
        Long doctorId = doctors.size() > 6 ? doctors.get(5).getId() : (doctors.size() > 0 ? doctors.get(0).getId() : 1L);
        Long erDoctorId = doctors.size() > 9 ? doctors.get(8).getId() : doctorId;

        // I 级 胸痛中心
        EmergencyTriage t1 = triage(p1, nurseId, "突发胸痛2小时，大汗淋漓", 36.5, 128, 28, 80, 50, 88, "嗜睡", TriageLevel.I, GreenChannel.CHEST_PAIN, 6);
        EmergencyVisit v1 = visit(t1, erDoctorId, EmergencyVisitStatus.RESCUING);
        rescue(v1, p1, "急性ST段抬高型心肌梗死", "胸外按压、电除颤200J、静脉溶栓（rt-PA）", "阿司匹林300mg、氯吡格雷300mg、rt-PA 50mg", "溶栓成功，ST段回落", RescueStatus.ONGOING, "抢救成功待PCI");

        // I 级 卒中中心
        EmergencyTriage t2 = triage(p2, nurseId, "突发右侧肢体无力伴言语不清1小时", 36.8, 96, 20, 160, 95, 96, "嗜睡", TriageLevel.I, GreenChannel.STROKE, 5);
        EmergencyVisit v2 = visit(t2, erDoctorId, EmergencyVisitStatus.IN_TREATMENT);
        EmergencyVisit v2e = emrVisit(v2, p2, "急性缺血性脑卒中", "NIHSS评分12分，发病1.5小时，符合静脉溶栓时间窗", "阿司匹林300mg口服，rt-PA静脉溶栓，控制血压<180/105");

        // II 级 外伤
        EmergencyTriage t3 = triage(p3, nurseId, "车祸致左下肢外伤、活动受限", 36.6, 110, 22, 100, 60, 96, "清醒", TriageLevel.II, GreenChannel.TRAUMA, 4);
        EmergencyVisit v3 = visit(t3, erDoctorId, EmergencyVisitStatus.IN_TREATMENT);
        emrVisit(v3, p3, "左胫腓骨骨折", "左下肢肿胀畸形，可及骨擦感；X线示胫腓骨中段横行骨折", "石膏托外固定，择期手术");

        // III 级 急腹症
        EmergencyTriage t4 = triage(p4, nurseId, "剧烈腹痛6小时，伴恶心呕吐", 38.6, 102, 20, 130, 80, 97, "清醒", TriageLevel.III, GreenChannel.NONE, 2);
        EmergencyVisit v4 = visit(t4, doctorId, EmergencyVisitStatus.WAITING);

        // IV 级 普通感冒
        EmergencyTriage t5 = triage(p5, nurseId, "流涕、咽痛2天", 37.4, 80, 18, 118, 76, 98, "清醒", TriageLevel.IV, GreenChannel.NONE, 1);
        EmergencyVisit v5 = visit(t5, doctorId, EmergencyVisitStatus.WAITING);
        emrVisit(v5, p5, "急性上呼吸道感染", "咽部充血，扁桃体不大，心肺听诊未见异常", "对症治疗，多休息多饮水");
        emergencyServiceComplete(v5, VisitOutcome.HOME, "急性上呼吸道感染", "门诊随访");

        // 1 条留观（外伤患者转留观）
        EmergencyObservation obs = new EmergencyObservation();
        obs.setObsNo("OBS" + LocalDateTime.now().minusHours(5).format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + "0001");
        obs.setVisitId(v3.getId());
        obs.setPatientId(p3.getId());
        obs.setBedNo("留观-01");
        obs.setObsDiagnosis("左胫腓骨骨折");
        obs.setObsProgress("[08:30] 患者生命体征平稳\n[11:00] 疼痛评分3分，予布洛芬\n[14:00] 拟明日手术");
        obs.setStatus(ObservationStatus.OBSERVING);
        emergencyObservationRepository.save(obs);
    }

    private EmergencyTriage triage(Patient p, Long nurseId, String complaint,
                                    Double t, int pulse, int rr, int sys, int dia,
                                    int spo2, String consciousness, TriageLevel level,
                                    GreenChannel channel, int score) {
        EmergencyTriage tRec = new EmergencyTriage();
        tRec.setTriageNo("TRG" + LocalDateTime.now().minusHours(random.nextInt(6)).format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + String.format("%04d", random.nextInt(10000)));
        tRec.setPatientId(p.getId());
        tRec.setNurseId(nurseId);
        tRec.setChiefComplaint(complaint);
        tRec.setTemperature(t);
        tRec.setPulse(pulse);
        tRec.setRespiration(rr);
        tRec.setSystolic(sys);
        tRec.setDiastolic(dia);
        tRec.setSpo2(spo2);
        tRec.setConsciousness(consciousness);
        tRec.setTriageLevel(level);
        tRec.setGreenChannel(channel);
        tRec.setScore(score);
        tRec.setRationale("分诊级别 " + level + "；评分 " + score + "；" + (channel != GreenChannel.NONE ? "绿色通道：" + channel : "普通就诊"));
        tRec.setTriageTime(LocalDateTime.now().minusHours(random.nextInt(6)));
        return emergencyTriageRepository.save(tRec);
    }

    private EmergencyVisit visit(EmergencyTriage t, Long doctorId, EmergencyVisitStatus status) {
        EmergencyVisit v = new EmergencyVisit();
        v.setVisitNo("ERV" + LocalDateTime.now().minusHours(random.nextInt(6)).format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + String.format("%04d", random.nextInt(10000)));
        v.setTriageId(t.getId());
        v.setPatientId(t.getPatientId());
        v.setTriageLevel(t.getTriageLevel().name());
        v.setStatus(status);
        v.setChiefComplaint(t.getChiefComplaint());
        v.setDoctorId(status != EmergencyVisitStatus.WAITING ? doctorId : null);
        v.setDoctorTime(status != EmergencyVisitStatus.WAITING ? LocalDateTime.now().minusHours(1) : null);
        v.setVisitTime(t.getTriageTime());
        return emergencyVisitRepository.save(v);
    }

    private EmergencyVisit emrVisit(EmergencyVisit v, Patient p, String diagnosis, String physicalExam, String plan) {
        v.setDiagnosis(diagnosis);
        v.setTreatmentPlan(plan);
        v.setPhysicalExam(physicalExam);
        v.setPresentIllness(p.getName() + " 因「" + v.getChiefComplaint() + "」入院");
        v.setPastHistory("否认高血压、糖尿病史");
        return emergencyVisitRepository.save(v);
    }

    private EmergencyVisit emergencyServiceComplete(EmergencyVisit v, VisitOutcome outcome, String diag, String plan) {
        v.setDiagnosis(diag);
        v.setTreatmentPlan(plan);
        v.setOutcome(outcome);
        v.setStatus(EmergencyVisitStatus.COMPLETED);
        v.setEndTime(LocalDateTime.now().minusMinutes(30));
        return emergencyVisitRepository.save(v);
    }

    private EmergencyRescue rescue(EmergencyVisit v, Patient p, String diag, String process,
                                    String meds, String outcome, RescueStatus status, String finalOutcome) {
        EmergencyRescue r = new EmergencyRescue();
        r.setRescueNo("RSC" + LocalDateTime.now().minusHours(1).format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + String.format("%04d", random.nextInt(10000)));
        r.setVisitId(v.getId());
        r.setPatientId(p.getId());
        r.setLeadDoctor("李强");
        r.setAnesthesiologist("王敏");
        r.setNurses("陈丽,张芳");
        r.setRescueDiagnosis(diag);
        r.setRescueProcess(process);
        r.setMedications(meds);
        r.setOutcome(outcome);
        r.setStartTime(LocalDateTime.now().minusHours(1));
        r.setStatus(status);
        if (status == RescueStatus.COMPLETED) {
            r.setEndTime(LocalDateTime.now());
            r.setDuration(60);
        }
        return emergencyRescueRepository.save(r);
    }

    private void payRegistrationOnly(Patient p, LocalDateTime paidAt, Visit visit) {
        ChargeItem reg = new ChargeItem();
        reg.setVisitId(visit.getId());
        reg.setPatientId(p.getId());
        reg.setCategory(ChargeItem.CAT_REGISTRATION);
        reg.setItemName("挂号费·内科");
        reg.setBizNo(visit.getVisitNo());
        reg.setAmount(new BigDecimal("50.00"));
        reg.setStatus(ChargeStatus.PAID);
        reg.setPaidAt(paidAt);
        chargeItemRepository.save(reg);

        Payment pay = new Payment();
        pay.setInvoiceNo("FP" + paidAt.format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS")));
        pay.setPatientId(p.getId());
        pay.setVisitId(visit.getId());
        pay.setAmount(new BigDecimal("50.00"));
        pay.setChannel(PayChannel.INSURANCE);
        pay.setCashierId(5L);
        pay.setPaidAt(paidAt);
        paymentRepository.save(pay);
    }

    // ---------- 手术麻醉管理演示数据（Phase 6）----------

    /** 3 间手术室 + 3 台手术：已完成(胆囊切除)、进行中(阑尾切除)、待术(甲状腺切除)，含麻醉记录。 */
    private void seedSurgery(List<Patient> patients, List<Doctor> doctors, List<Department> depts) {
        if (patients.size() < 13) return;
        Department surgery = depts.stream().filter(d -> "外科".equals(d.getName())).findFirst()
                .orElseGet(() -> depts.stream().filter(d -> d.getCategory() != null && d.getCategory().contains("外"))
                        .findFirst().orElse(depts.get(1)));

        OperatingRoom r1 = operatingRoom("OR-01", "1号手术间", surgery, "百级层流");
        OperatingRoom r2 = operatingRoom("OR-02", "2号手术间", surgery, "千级层流");
        OperatingRoom r3 = operatingRoom("OR-03", "3号手术间", surgery, "普通");

        Patient pDone = patients.get(10);
        Patient pDoing = patients.get(11);
        Patient pTodo = patients.get(12);
        Doctor surgeon = doctors.get(4);

        // 1) 已完成：腹腔镜下胆囊切除术（OR-03 → 消毒中）
        SurgeryApply a1 = surgeryApply(pDone, surgeon, surgery, "胆囊结石伴慢性胆囊炎",
                "腹腔镜下胆囊切除术", "右上腹", "仰卧位", 0);
        preOpAssess(a1, "II", "高血压病史5年，血压控制可", "否认药物及食物过敏", "Mallampati II",
                "心肺听诊未见异常，心电图窦性心律", "全身麻醉");
        Surgery s1 = scheduleSurgery(a1, r3, surgeon, "张敏", "刘伟", "王芳", "陈丽", AnesthesiaType.GENERAL);
        startSurgery(s1);
        surgeryRecord(s1, "腹腔镜下胆囊切除术", "胆囊结石伴慢性胆囊炎",
                "建立气腹，探查见胆囊与周围轻度粘连，顺行解剖胆囊三角，离断胆囊管及胆囊动脉，剥离胆囊床，创面电凝止血，查无活动性出血及胆漏，退气腹。",
                "胆囊约8×4cm，壁增厚，内可及多枚结石", 50, 0, 200, "胆囊标本送病理", WoundClass.CLEAN_CONTAMINATED);
        completeSurgery(s1);
        dischargePacu(s1);
        anesthesiaRecord(s1, pDone, "丙泊酚2mg/kg+舒芬太尼0.3μg/kg+罗库溴铵0.6mg/kg",
                "七氟烷1-2%吸入 + 瑞芬太尼0.1-0.2μg/kg/min",
                "08:30 诱导插管顺利；08:35 血压偏低予去甲肾上腺素；09:00 心率60",
                "BP 120/75 mmHg，HR 70 次/分，SpO2 99%",
                1500, "无", "生命体征平稳，Steward 评分6分，送回病房");

        // 2) 进行中：急性化脓性阑尾炎腹腔镜切除术（OR-01 占用）
        SurgeryApply a2 = surgeryApply(pDoing, surgeon, surgery, "急性化脓性阑尾炎",
                "腹腔镜下阑尾切除术", "右下腹", "仰卧位", 2);
        preOpAssess(a2, "II", "既往体健", "否认", "Mallampati I", "心肺正常", "全身麻醉");
        Surgery s2 = scheduleSurgery(a2, r1, surgeon, "周军", "刘伟", "王芳", "陈丽", AnesthesiaType.GENERAL);
        startSurgery(s2);
        surgeryRecord(s2, "腹腔镜下阑尾切除术", "急性化脓性阑尾炎",
                "建立气腹，探查阑尾位于盲肠后位，充血水肿明显，表面脓苔，游离阑尾系膜，Hem-o-lok夹闭阑尾根部，切除阑尾，残端黏膜电灼，查无出血，冲洗吸净。",
                "阑尾肿胀充血，表面脓苔，约7×1.2cm", 30, 0, 100, null, WoundClass.CLEAN_CONTAMINATED);

        // 3) 已排程待术：甲状腺次全切除术（OR-02 待用，颈丛阻滞）
        SurgeryApply a3 = surgeryApply(pTodo, doctors.get(1), surgery, "结节性甲状腺肿",
                "甲状腺次全切除术", "颈部", "仰卧位", 0);
        preOpAssess(a3, "I", "既往体健", "否认", "Mallampati I", "甲状腺功能正常，声带活动正常", "颈丛阻滞+静脉强化");
        scheduleSurgery(a3, r2, doctors.get(1), "孙丽", "刘伟", "王芳", "陈丽", AnesthesiaType.NERVE_BLOCK);
    }

    private OperatingRoom operatingRoom(String roomNo, String roomName, Department dept, String laminarFlow) {
        OperatingRoom r = new OperatingRoom();
        r.setRoomNo(roomNo);
        r.setRoomName(roomName);
        r.setDeptId(dept.getId());
        r.setDeptName(dept.getName());
        r.setLaminarFlow(laminarFlow);
        r.setStatus(RoomStatus.IDLE);
        return operatingRoomRepository.save(r);
    }

    private SurgeryApply surgeryApply(Patient p, Doctor d, Department dept, String preDiag,
                                      String procedure, String site, String position, int urgency) {
        SurgeryApply a = new SurgeryApply();
        a.setApplyNo("APP" + LocalDateTime.now().minusDays(2).format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%04d", random.nextInt(10000)));
        a.setPatientId(p.getId());
        a.setDeptId(dept.getId());
        a.setDeptName(dept.getName());
        a.setDoctorId(d.getId());
        a.setDoctorName(d.getName());
        a.setPreOpDiagnosis(preDiag);
        a.setProposedProcedure(procedure);
        a.setSurgerySite(site);
        a.setPatientPosition(position);
        a.setUrgency(urgency);
        a.setExpectedDate(LocalDate.now().minusDays(1));
        a.setApplyTime(LocalDateTime.now().minusDays(2));
        a.setStatus(SurgeryStatus.APPLIED);
        return surgeryApplyRepository.save(a);
    }

    private SurgeryApply preOpAssess(SurgeryApply a, String asa, String past, String allergy,
                                     String airway, String lab, String plan) {
        a.setAsaStatus(AsaStatus.valueOf(asa));
        a.setAnesthesiologistId(1L);
        a.setAnesthesiologistName("刘伟");
        a.setAssessmentTime(LocalDateTime.now().minusDays(1));
        a.setPastHistory(past);
        a.setAllergy(allergy);
        a.setAirway(airway);
        a.setLabSummary(lab);
        a.setAnesthesiaPlan(plan);
        a.setStatus(SurgeryStatus.PRE_OP_READY);
        return surgeryApplyRepository.save(a);
    }

    private Surgery scheduleSurgery(SurgeryApply a, OperatingRoom r, Doctor surgeon,
                                    String assistantName, String anesName, String scrubName,
                                    String circName, AnesthesiaType at) {
        Surgery s = new Surgery();
        s.setSurgeryNo("SUR" + LocalDateTime.now().minusDays(1).format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%04d", random.nextInt(10000)));
        s.setApplyId(a.getId());
        s.setPatientId(a.getPatientId());
        s.setDeptId(a.getDeptId());
        s.setDeptName(a.getDeptName());
        s.setSurgeonId(surgeon.getId());
        s.setSurgeonName(surgeon.getName());
        s.setAssistantName(assistantName);
        s.setAnesthesiologistName(anesName);
        s.setScrubNurseName(scrubName);
        s.setCirculatingNurseName(circName);
        s.setRoomId(r.getId());
        s.setRoomNo(r.getRoomNo());
        s.setScheduledStart(LocalDateTime.now().minusHours(3));
        s.setProcedureName(a.getProposedProcedure());
        s.setAnesthesiaType(at);
        s.setAsaStatus(a.getAsaStatus());
        s.setPreOpDiagnosis(a.getPreOpDiagnosis());
        s.setStatus(a.getStatus());
        s = surgeryRepository.save(s);
        a.setSurgeryId(s.getId());
        surgeryApplyRepository.save(a);
        return s;
    }

    private Surgery startSurgery(Surgery s) {
        s.setActualStart(LocalDateTime.now().minusHours(3));
        s.setStatus(SurgeryStatus.IN_PROGRESS);
        final Surgery saved = surgeryRepository.save(s);
        operatingRoomRepository.findById(saved.getRoomId()).ifPresent(r -> {
            r.setStatus(RoomStatus.IN_USE);
            r.setCurrentSurgeryId(saved.getId());
            operatingRoomRepository.save(r);
        });
        return saved;
    }

    private Surgery surgeryRecord(Surgery s, String procedure, String postDiag, String detail,
                                  String findings, int bloodLoss, int transfusion,
                                  int urine, String specimen, WoundClass wc) {
        s.setProcedureName(procedure);
        s.setPostOpDiagnosis(postDiag);
        s.setProcedureDetail(detail);
        s.setFindings(findings);
        s.setBloodLoss(bloodLoss);
        s.setBloodTransfusion(transfusion);
        s.setUrineOutput(urine);
        if (specimen != null) s.setSpecimen(specimen);
        s.setWoundClass(wc);
        return surgeryRepository.save(s);
    }

    private Surgery completeSurgery(Surgery s) {
        s.setActualEnd(LocalDateTime.now().minusHours(2));
        s.setStatus(SurgeryStatus.IN_PACU);
        s = surgeryRepository.save(s);
        operatingRoomRepository.findById(s.getRoomId()).ifPresent(r -> {
            r.setStatus(RoomStatus.CLEANING);
            r.setCurrentSurgeryId(null);
            operatingRoomRepository.save(r);
        });
        return s;
    }

    private Surgery dischargePacu(Surgery s) {
        s.setStatus(SurgeryStatus.COMPLETED);
        return surgeryRepository.save(s);
    }

    private void anesthesiaRecord(Surgery s, Patient p, String induction, String maintenance,
                                  String events, String vitals, int infusion,
                                  String complication, String assessment) {
        AnesthesiaRecord r = new AnesthesiaRecord();
        r.setSurgeryId(s.getId());
        r.setPatientId(p.getId());
        r.setAnesthesiologistName("刘伟");
        r.setAnesthesiaStart(LocalDateTime.now().minusHours(3).minusMinutes(15));
        r.setAnesthesiaEnd(LocalDateTime.now().minusHours(2));
        r.setInduction(induction);
        r.setMaintenance(maintenance);
        r.setEvents(events);
        r.setVitalSigns(vitals);
        r.setInfusionVolume(infusion);
        r.setComplication(complication);
        r.setPostOpAssessment(assessment);
        anesthesiaRecordRepository.save(r);
    }

    // ---------- 药库管理演示数据（Phase 7）----------

    /** 4 批次库存（含近效期）+ 入库流水 + 2 请领单（待出库/已出库）。 */
    private void seedWarehouse(List<Drug> drugs) {
        if (drugs.size() < 3) return;
        Drug amoxicillin = drugs.get(0);
        Drug ibuprofen = drugs.get(1);
        Drug cefalexin = drugs.get(2);

        DrugStock s1 = drugStockSeed(amoxicillin, "BH20260101",
                LocalDate.now().minusMonths(6), LocalDate.now().plusMonths(4),
                500, new BigDecimal("5.00"), "国药集团", "A-01");
        DrugStock s2 = drugStockSeed(ibuprofen, "BH20260201",
                LocalDate.now().minusMonths(8), LocalDate.now().plusMonths(1),
                200, new BigDecimal("8.50"), "国药集团", "A-02");
        DrugStock s3 = drugStockSeed(cefalexin, "BH20260301",
                LocalDate.now().minusMonths(3), LocalDate.now().plusMonths(10),
                100, new BigDecimal("25.00"), "华润医药", "B-01");
        DrugStock s4 = drugStockSeed(amoxicillin, "BH20260102",
                LocalDate.now().minusMonths(5), LocalDate.now().plusMonths(2),
                50, new BigDecimal("5.20"), "国药集团", "A-01");

        purchaseMovementSeed(amoxicillin, s1.getBatchNo(), 500, s1.getPurchasePrice(), "国药集团");
        purchaseMovementSeed(ibuprofen, s2.getBatchNo(), 200, s2.getPurchasePrice(), "国药集团");
        purchaseMovementSeed(cefalexin, s3.getBatchNo(), 100, s3.getPurchasePrice(), "华润医药");
        purchaseMovementSeed(amoxicillin, s4.getBatchNo(), 50, s4.getPurchasePrice(), "国药集团");

        // 请领单1：门诊药房请领（已审核待出库）
        DrugRequisition r1 = newRequisitionSeed("门诊药房", "张主任");
        DrugRequisitionItem i1a = newItemSeed(r1, amoxicillin, 100);
        DrugRequisitionItem i1b = newItemSeed(r1, ibuprofen, 50);
        i1a.setApprovedQuantity(100);
        i1b.setApprovedQuantity(50);
        drugRequisitionItemRepository.save(i1a);
        drugRequisitionItemRepository.save(i1b);
        r1.setStatus(RequisitionStatus.APPROVED);
        r1.setAuditTime(LocalDateTime.now().minusHours(2));
        r1.setAuditorName("库管");
        drugRequisitionRepository.save(r1);

        // 请领单2：住院药房请领（已出库，演示完成态 + 药房库存已增）
        DrugRequisition r2 = newRequisitionSeed("住院药房", "李护士");
        DrugRequisitionItem i2a = newItemSeed(r2, cefalexin, 20);
        i2a.setApprovedQuantity(20);
        i2a.setIssuedQuantity(20);
        i2a.setBatchNo(s3.getBatchNo());
        drugRequisitionItemRepository.save(i2a);
        r2.setStatus(RequisitionStatus.ISSUED);
        r2.setAuditTime(LocalDateTime.now().minusDays(1));
        r2.setAuditorName("库管");
        r2.setIssueTime(LocalDateTime.now().minusDays(1).plusHours(1));
        drugRequisitionRepository.save(r2);
        // 扣减批次库存 + 增加药房库存 + 出库流水
        s3.setQuantity(s3.getQuantity() - 20);
        drugStockRepository.save(s3);
        cefalexin.setStock(cefalexin.getStock() + 20);
        drugRepository.save(cefalexin);
        outMovementSeed(cefalexin, s3.getBatchNo(), 20, "住院药房", r2.getId());
    }

    private DrugStock drugStockSeed(Drug drug, String batchNo, LocalDate prod, LocalDate expiry,
                                   int qty, BigDecimal price, String supplier, String loc) {
        DrugStock s = new DrugStock();
        s.setStockNo("STK" + uniqueSeq());
        s.setDrugId(drug.getId());
        s.setDrugCode(drug.getCode());
        s.setDrugName(drug.getName());
        s.setSpec(drug.getSpec());
        s.setUnit(drug.getUnit());
        s.setBatchNo(batchNo);
        s.setProductionDate(prod);
        s.setExpiryDate(expiry);
        s.setQuantity(qty);
        s.setPurchasePrice(price);
        s.setRetailPrice(drug.getPrice());
        s.setSupplier(supplier);
        s.setWarehouse("药库");
        s.setLocation(loc);
        return drugStockRepository.save(s);
    }

    private void purchaseMovementSeed(Drug drug, String batchNo, int qty, BigDecimal price, String supplier) {
        StockMovement m = new StockMovement();
        m.setMovementNo("MOV" + uniqueSeq());
        m.setDrugId(drug.getId());
        m.setDrugCode(drug.getCode());
        m.setDrugName(drug.getName());
        m.setBatchNo(batchNo);
        m.setType(StockMovementType.PURCHASE_IN);
        m.setQuantity(qty);
        m.setUnitPrice(price);
        m.setAmount(price != null ? price.multiply(BigDecimal.valueOf(qty)) : null);
        m.setOperatorName("采购员");
        m.setCounterparty(supplier);
        m.setMovementTime(LocalDateTime.now().minusDays(1));
        stockMovementRepository.save(m);
    }

    private void outMovementSeed(Drug drug, String batchNo, int qty, String counterparty, Long reqId) {
        StockMovement m = new StockMovement();
        m.setMovementNo("MOV" + uniqueSeq());
        m.setDrugId(drug.getId());
        m.setDrugCode(drug.getCode());
        m.setDrugName(drug.getName());
        m.setBatchNo(batchNo);
        m.setType(StockMovementType.REQUISITION_OUT);
        m.setQuantity(qty);
        m.setOperatorName("库管");
        m.setCounterparty(counterparty);
        m.setRequisitionId(reqId);
        m.setMovementTime(LocalDateTime.now().minusDays(1));
        stockMovementRepository.save(m);
    }

    private DrugRequisition newRequisitionSeed(String dept, String applicant) {
        DrugRequisition r = new DrugRequisition();
        r.setRequisitionNo("REQ" + uniqueSeq());
        r.setRequestDeptName(dept);
        r.setApplicantName(applicant);
        r.setStatus(RequisitionStatus.REQUESTED);
        r.setApplyTime(LocalDateTime.now().minusDays(1));
        return drugRequisitionRepository.save(r);
    }

    private DrugRequisitionItem newItemSeed(DrugRequisition r, Drug drug, int qty) {
        DrugRequisitionItem item = new DrugRequisitionItem();
        item.setRequisitionId(r.getId());
        item.setDrugId(drug.getId());
        item.setDrugCode(drug.getCode());
        item.setDrugName(drug.getName());
        item.setSpec(drug.getSpec());
        item.setUnit(drug.getUnit());
        item.setQuantity(qty);
        return drugRequisitionItemRepository.save(item);
    }

    /** 唯一编号后缀（基于 nanoTime，避免同秒多次调用重复）。 */
    private String uniqueSeq() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%07d", Math.abs(System.nanoTime() % 10000000L));
    }

    // ---------- 工具 ----------

    private String sha256(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String randomHex(int len) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < len; i++) {
            sb.append(String.format("%02x", random.nextInt(256)));
        }
        return sb.toString();
    }

    /** 药物相互作用规则（合理用药监测用）。 */
    private void seedDrugInteractions(List<Drug> drugs) {
        // 确保不会重复插入（如果已有数据说明之前启动过，跳过）
        if (drugInteractionRepository.count() > 0) {
            return;
        }
        if (drugs.size() < 10) {
            return;
        }
        // 索引与药品名称对应（与 seedDrugs() 顺序一致）
        Drug amoxicillin = drugs.get(0);   // 阿莫西林胶囊
        Drug metronidazole = drugs.get(5); // 甲硝唑片
        Drug aspirin = drugs.get(8);       // 阿司匹林肠溶片
        Drug warfarin = drugs.get(9);      // 华法林钠片
        Drug levofloxacin = drugs.get(4);  // 左氧氟沙星片
        Drug ibuprofen = drugs.get(6);     // 布洛芬缓释胶囊
        Drug paracetamol = drugs.get(7);   // 对乙酰氨基酚片
        Drug nifedipine = drugs.get(10);   // 硝苯地平缓释片
        Drug metoprolol = drugs.get(12);   // 美托洛尔缓释片
        Drug metformin = drugs.get(13);     // 盐酸二甲双胍缓释片
        Drug glimepiride = drugs.get(14);  // 格列美脲片

        drugInteractionRepository.save(build(amoxicillin, metronidazole, InteractionSeverity.HIGH,
                "抑制乙醛脱氢酶，导致乙醛蓄积",
                "出现双硫仑样反应（面部潮红、心动过速、血压下降）。建议避免饮酒及含酒精制剂，改用其他抗生素或调整方案。"));
        drugInteractionRepository.save(build(aspirin, warfarin, InteractionSeverity.HIGH,
                "双重抑制血小板聚集 + 竞争血浆蛋白",
                "显著增加出血风险，可能导致颅内出血、胃肠道出血。建议两药合用期间加强 INR 监测，必要时停用其中一种。"));
        drugInteractionRepository.save(build(levofloxacin, ibuprofen, InteractionSeverity.MEDIUM,
                "喹诺酮类增强中枢兴奋作用，NSAID 可能降低癫痫阈值",
                "可能增加中枢神经系统不良反应（惊厥、焦虑）。建议改用对乙酰氨基酚替代布洛芬。"));
        drugInteractionRepository.save(build(paracetamol, aspirin, InteractionSeverity.MEDIUM,
                "重复作用机制 + 肾毒性叠加",
                "两药均有解热镇痛作用，同时使用增加肾损伤风险。建议选其一，避免重复用药。"));
        drugInteractionRepository.save(build(nifedipine, metoprolol, InteractionSeverity.LOW,
                "钙通道阻滞剂 + β受体阻滞剂协同降压",
                "可能增强负性频率/传导作用，导致心动过缓。建议密切监测心率，必要时减少其中一种剂量。"));
        drugInteractionRepository.save(build(glimepiride, metformin, InteractionSeverity.LOW,
                "不同机制降糖叠加",
                "增加低血糖风险，尤其与胰岛素或其他磺脲类合用时。建议加强血糖监测。"));
    }

    private DrugInteraction build(Drug a, Drug b, InteractionSeverity severity, String mechanism, String recommendation) {
        DrugInteraction di = new DrugInteraction();
        di.setDrugAId(a.getId());
        di.setDrugAName(a.getName());
        di.setDrugBId(b.getId());
        di.setDrugBName(b.getName());
        di.setSeverity(severity);
        di.setMechanism(mechanism);
        di.setRecommendation(recommendation);
        return di;
    }

    /** 物资耗材字典 + 批次库存种子数据。 */
    private void seedSupplies() {
        if (supplyRepository.count() > 0) return;
        Object[][] defs = {
                {"一次性无菌注射器", "5ml", "支", "0.35", "一次性耗材", "山东威高", "A1-01", 50},
                {"一次性使用输液器", "带针", "支", "0.60", "一次性耗材", "山东威高", "A1-02", 50},
                {"一次性使用棉签", "医用", "包", "3.50", "一次性耗材", "振德医疗", "A1-03", 80},
                {"医用纱布", "8cm*10cm", "包", "12.00", "一次性耗材", "振德医疗", "A1-04", 100},
                {"医用胶布", "5cm*10m", "卷", "8.00", "一次性耗材", "振德医疗", "A1-05", 80},
                {"口罩", "一次性医用", "盒", "25.00", "一次性耗材", "振德医疗", "A2-01", 200},
                {"N95口罩", "独立包装", "个", "8.00", "一次性耗材", "3M", "A2-02", 500},
                {"一次性手套", "乳胶", "盒", "35.00", "一次性耗材", "英科医疗", "A2-03", 100},
                {"留置针", "20G", "支", "12.00", "一次性耗材", "BD", "B1-01", 30},
                {"中心静脉导管", "双腔 7Fr", "套", "280.00", "植入类", "巴德", "B1-02", 10},
                {"心脏支架", "药物洗脱 3.0*18mm", "枚", "12000.00", "植入类", "乐普医疗", "B2-01", 5},
                {"骨科钢板", "锁定接骨板", "块", "1800.00", "植入类", "史赛克", "B2-02", 5},
                {"一次性手术包", "普外科", "包", "180.00", "一次性耗材", "振德医疗", "C1-01", 20},
                {"电刀笔", "一次性", "支", "45.00", "一次性耗材", "威力", "C1-02", 50},
                {"吸引管", "一次性", "支", "2.50", "一次性耗材", "振德医疗", "C1-03", 100},
                {"酒精棉片", "医用", "盒", "18.00", "一次性耗材", "振德医疗", "D1-01", 200},
                {"碘伏棉片", "医用", "盒", "15.00", "一次性耗材", "振德医疗", "D1-02", 200},
                {"血压袖带", "重复使用", "个", "180.00", "设备配件", "迈瑞", "E1-01", 5},
                {"心电电极片", "一次性", "袋", "45.00", "设备配件", "上海光电", "E1-02", 500},
                {"呼吸机管路", "一次性", "套", "60.00", "设备配件", "德尔格", "E1-03", 20},
        };
        for (int i = 0; i < defs.length; i++) {
            Object[] d = defs[i];
            Supply s = new Supply();
            s.setCode(String.format("SP%03d", i + 1));
            s.setName((String) d[0]);
            s.setSpec((String) d[1]);
            s.setUnit((String) d[2]);
            s.setPrice(new BigDecimal((String) d[3]));
            s.setCategory((String) d[4]);
            s.setManufacturer((String) d[5]);
            s.setLocation((String) d[6]);
            s.setMinStock((Integer) d[7]);
            s.setStatus(1);
            Supply saved = supplyRepository.save(s);

            SupplyInventory inv = new SupplyInventory();
            inv.setSupplyId(saved.getId());
            inv.setSupplyName(saved.getName());
            inv.setBatchNo(String.format("B%s%04d", java.time.LocalDate.now().format(
                    java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd")), i + 1));
            int qty = 200 + random.nextInt(600);
            inv.setQuantity(qty);
            inv.setTotalIn(qty);
            inv.setInboundNo("IN" + java.time.LocalDateTime.now().format(
                    java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss")));
            supplyInventoryRepository.save(inv);
        }
    }

    private void seedEmrTemplates() {
        if (emrTemplateRepository.count() > 0) return;
        // 5 个预置模板：门诊初诊 / 入院记录 / 首次病程记录 / 日常病程 / 出院小结
        String[][] defs = {
                {"TPL-OP-INIT", "门诊初诊模板", "OUTPATIENT_INIT",
                        "[{\"key\":\"chiefComplaint\",\"label\":\"主诉\",\"type\":\"textarea\",\"required\":true}," +
                         "{\"key\":\"presentIllness\",\"label\":\"现病史\",\"type\":\"textarea\",\"required\":true}," +
                         "{\"key\":\"pastHistory\",\"label\":\"既往史\",\"type\":\"textarea\"}," +
                         "{\"key\":\"familyHistory\",\"label\":\"家族史\",\"type\":\"textarea\"}," +
                         "{\"key\":\"examFindings\",\"label\":\"查体\",\"type\":\"textarea\",\"required\":true}," +
                         "{\"key\":\"auxiliaryExam\",\"label\":\"辅助检查\",\"type\":\"textarea\"}," +
                         "{\"key\":\"diagnosis\",\"label\":\"初步诊断\",\"type\":\"textarea\",\"required\":true}," +
                         "{\"key\":\"plan\",\"label\":\"处置计划\",\"type\":\"textarea\",\"required\":true}]",
                        "主诉：\n{{chiefComplaint}}\n\n现病史：\n{{presentIllness}}\n\n既往史：\n{{pastHistory}}\n\n家族史：\n{{familyHistory}}\n\n查体：\n{{examFindings}}\n\n辅助检查：\n{{auxiliaryExam}}\n\n初步诊断：\n{{diagnosis}}\n\n处置计划：\n{{plan}}"},
                {"TPL-ADMISSION", "入院记录模板", "INPATIENT_ADMISSION",
                        "[{\"key\":\"chiefComplaint\",\"label\":\"主诉\",\"type\":\"textarea\",\"required\":true}," +
                         "{\"key\":\"presentIllness\",\"label\":\"现病史\",\"type\":\"textarea\",\"required\":true}," +
                         "{\"key\":\"pastHistory\",\"label\":\"既往史\",\"type\":\"textarea\"}," +
                         "{\"key\":\"familyHistory\",\"label\":\"家族史\",\"type\":\"textarea\"}," +
                         "{\"key\":\"personalHistory\",\"label\":\"个人史\",\"type\":\"textarea\"}," +
                         "{\"key\":\"allergy\",\"label\":\"过敏史\",\"type\":\"textarea\"}," +
                         "{\"key\":\"admissionDiagnosis\",\"label\":\"入院诊断\",\"type\":\"textarea\",\"required\":true}," +
                         "{\"key\":\"admissionPlan\",\"label\":\"诊疗计划\",\"type\":\"textarea\",\"required\":true}]",
                        "入院记录\n\n主诉：\n{{chiefComplaint}}\n\n现病史：\n{{presentIllness}}\n\n既往史：\n{{pastHistory}}\n\n个人史 / 家族史 / 过敏史：\n{{personalHistory}}\n{{familyHistory}}\n过敏史：{{allergy}}\n\n入院诊断：\n{{admissionDiagnosis}}\n\n诊疗计划：\n{{admissionPlan}}"},
                {"TPL-FIRST-PROGRESS", "首次病程记录模板", "FIRST_PROGRESS",
                        "[{\"key\":\"caseSummary\",\"label\":\"病例摘要\",\"type\":\"textarea\",\"required\":true}," +
                         "{\"key\":\"analysis\",\"label\":\"病情分析\",\"type\":\"textarea\",\"required\":true}," +
                         "{\"key\":\"diagnosis\",\"label\":\"诊断与鉴别诊断\",\"type\":\"textarea\",\"required\":true}," +
                         "{\"key\":\"plan\",\"label\":\"诊疗计划\",\"type\":\"textarea\",\"required\":true}]",
                        "首次病程记录\n\n病例摘要：\n{{caseSummary}}\n\n病情分析：\n{{analysis}}\n\n诊断与鉴别诊断：\n{{diagnosis}}\n\n诊疗计划：\n{{plan}}"},
                {"TPL-DAILY-PROGRESS", "日常病程记录模板", "DAILY_PROGRESS",
                        "[{\"key\":\"todayProgress\",\"label\":\"今日病情\",\"type\":\"textarea\",\"required\":true}," +
                         "{\"key\":\"exam\",\"label\":\"查体\",\"type\":\"textarea\"}," +
                         "{\"key\":\"plan\",\"label\":\"今日计划\",\"type\":\"textarea\",\"required\":true}]",
                        "日常病程记录\n\n今日病情：\n{{todayProgress}}\n\n查体：\n{{exam}}\n\n今日计划：\n{{plan}}"},
                {"TPL-DISCHARGE", "出院小结模板", "DISCHARGE",
                        "[{\"key\":\"admissionSummary\",\"label\":\"入院情况\",\"type\":\"textarea\",\"required\":true}," +
                         "{\"key\":\"treatment\",\"label\":\"诊疗经过\",\"type\":\"textarea\",\"required\":true}," +
                         "{\"key\":\"dischargeDiagnosis\",\"label\":\"出院诊断\",\"type\":\"textarea\",\"required\":true}," +
                         "{\"key\":\"dischargePlan\",\"label\":\"出院医嘱\",\"type\":\"textarea\",\"required\":true}," +
                         "{\"key\":\"followUp\",\"label\":\"随访建议\",\"type\":\"textarea\"}]",
                        "出院小结\n\n入院情况：\n{{admissionSummary}}\n\n诊疗经过：\n{{treatment}}\n\n出院诊断：\n{{dischargeDiagnosis}}\n\n出院医嘱：\n{{dischargePlan}}\n\n随访建议：\n{{followUp}}"},
        };
        for (String[] d : defs) {
            com.hospital.domain.EmrTemplate t = new com.hospital.domain.EmrTemplate();
            t.setCode(d[0]);
            t.setName(d[1]);
            t.setCategory(d[2]);
            t.setScope("GLOBAL");
            t.setStructure(d[3]);
            t.setContentTemplate(d[4]);
            t.setEnabled(1);
            emrTemplateRepository.save(t);
        }
    }

    /** ICU 历史生命体征 + 评分种子数据：让趋势图有意义的初始数据。 */
    private void seedICU() {
        if (patientVitalRepository.count() > 0) return;

        // 张三 (patientId=1) 重感冒 → 呼吸衰竭 → 脓毒症 HIGH 风险
        long[][] zhangsan = {
                //  HR  SBP  DBP   RR  T    SpO2  GCS  尿  意识
                {  88, 120, 78,   18, 378,  96,   15, 450, 1 },
                {  94, 115, 75,   20, 382,  94,   14, 380, 1 },
                { 102, 108, 70,   22, 385,  91,   13, 280, 2 },
                { 110, 102, 68,   24, 389,  90,   12, 220, 2 },
                { 118,  97, 65,   26, 392,  88,   12, 180, 3 },
                { 122,  95, 60,   28, 391,  86,   11, 150, 3 },
                { 116,  98, 62,   26, 387,  89,   12, 200, 2 },
                { 108, 105, 66,   24, 381,  92,   13, 260, 2 },
        };
        String[] consciousness = { "清醒", "清醒", "嗜睡", "嗜睡", "嗜睡", "昏睡", "嗜睡", "嗜睡" };
        String[] notes = {
                "入院初始生命体征平稳",
                "体温上升，呼吸急促",
                "病情加重，呼吸频率加快",
                "SpO2下降至90%，开始吸氧",
                "脓毒症疑似 qSOFA=2",
                "脓毒症疑似 qSOFA=3",
                "抗生素治疗后血压回升",
                "血氧改善，继续监护"
        };
        for (int i = 0; i < zhangsan.length; i++) {
            long[] row = zhangsan[i];
            com.hospital.domain.PatientVital v = new com.hospital.domain.PatientVital();
            v.setPatientId(1L);
            v.setHr((int) row[0]);
            v.setSbp((int) row[1]);
            v.setDbp((int) row[2]);
            v.setRr((int) row[3]);
            v.setTemp(row[4] / 10.0);
            v.setSpo2((int) row[5]);
            v.setGcs((int) row[6]);
            v.setUrineMl((int) row[7]);
            v.setConsciousness(consciousness[i]);
            v.setNote(notes[i]);
            v.setRecordedAt(LocalDateTime.now().minusHours((zhangsan.length - i) * 2));
            v.setRecordedBy(4L); // nurse1
            patientVitalRepository.save(v);

            // 同步生成 ApacheScore（简化版，与 IcuService.autoScore 一致的核心逻辑）
            com.hospital.domain.ApacheScore s = new com.hospital.domain.ApacheScore();
            s.setPatientId(1L);
            s.setGcs((int) row[6]);
            // APS（简化）：HR/SBP/RR/Temp/GCS 各档分
            int aps = 0;
            int hr = (int) row[0];
            int sbp = (int) row[1];
            int rr = (int) row[3];
            double temp = row[4] / 10.0;
            if (hr >= 140) aps += 4;
            else if (hr >= 110) aps += 3;
            else if (hr >= 70) aps += 1;
            if (sbp >= 180) aps += 4;
            else if (sbp >= 140) aps += 2;
            else if (sbp <= 70) aps += 4;
            else if (sbp <= 90) aps += 2;
            if (rr >= 50) aps += 4;
            else if (rr >= 35) aps += 3;
            else if (rr >= 25) aps += 1;
            else if (rr <= 6) aps += 3;
            if (temp >= 41) aps += 4;
            else if (temp >= 39) aps += 1;
            else if (temp <= 36) aps += 1;
            else if (temp <= 34) aps += 3;
            aps += (15 - (int) row[6]);
            s.setAps(aps);
            s.setAgePoints(3); // 张三 55+
            s.setChronicHealth(0);
            s.setApacheIi(aps + 3);

            // qSOFA: RR>=22? SBP<=100? GCS<15?
            int qsofa = 0;
            if (rr >= 22) qsofa++;
            if (sbp <= 100) qsofa++;
            if ((int) row[6] < 15) qsofa++;
            s.setQsofa(qsofa);

            // SOFA 简化版：呼吸(SpO2)+循环(SBP)+意识(GCS)+肾脏(尿量)
            int sofa = 0;
            // 呼吸
            int spo2 = (int) row[5];
            if (spo2 < 90) sofa += 2;
            else if (spo2 < 95) sofa += 1;
            // 循环
            if (sbp < 90) sofa += 2;
            else if (sbp < 100) sofa += 1;
            // 意识
            int gcs = (int) row[6];
            if (gcs <= 6) sofa += 4;
            else if (gcs <= 9) sofa += 2;
            else if (gcs <= 12) sofa += 1;
            // 肾脏
            int urine = (int) row[7];
            if (urine < 200) sofa += 2;
            else if (urine < 500) sofa += 1;
            s.setSofa(sofa);

            s.setSepsisRisk(sofa >= 2 ? "HIGH" : qsofa >= 2 ? "MEDIUM" : "LOW");
            s.setScoredAt(v.getRecordedAt());
            apacheScoreRepository.save(s);
        }

        // 徐宇轩 (patientId=4) 阑尾炎术后 → 平稳恢复
        long[][] xu = {
                {  96, 130, 82,   20, 375,  98,   15, 500, 1 },
                {  88, 125, 80,   19, 373,  98,   15, 480, 1 },
                {  82, 122, 78,   18, 371,  99,   15, 460, 1 },
                {  80, 120, 76,   17, 370,  99,   15, 440, 1 },
                {  78, 118, 75,   17, 369,  99,   15, 450, 1 },
                {  76, 116, 74,   16, 368,  99,   15, 470, 1 },
        };
        String[] xc = { "清醒", "清醒", "清醒", "清醒", "清醒", "清醒" };
        String[] xn = {
                "术后入ICU，生命体征平稳",
                "术后2h，出血观察无异常",
                "术后4h，体征稳定",
                "术后6h，恢复良好",
                "术后8h，可考虑转出ICU",
                "术后12h，准备出院"
        };
        for (int i = 0; i < xu.length; i++) {
            long[] row = xu[i];
            com.hospital.domain.PatientVital v = new com.hospital.domain.PatientVital();
            v.setPatientId(4L);
            v.setHr((int) row[0]);
            v.setSbp((int) row[1]);
            v.setDbp((int) row[2]);
            v.setRr((int) row[3]);
            v.setTemp(row[4] / 10.0);
            v.setSpo2((int) row[5]);
            v.setGcs((int) row[6]);
            v.setUrineMl((int) row[7]);
            v.setConsciousness(xc[i]);
            v.setNote(xn[i]);
            v.setRecordedAt(LocalDateTime.now().minusHours((xu.length - i) * 2));
            v.setRecordedBy(4L);
            patientVitalRepository.save(v);

            // 同步 ApacheScore (LOW 风险)
            com.hospital.domain.ApacheScore s = new com.hospital.domain.ApacheScore();
            s.setPatientId(4L);
            s.setGcs(15);
            s.setAps(2);
            s.setAgePoints(0);
            s.setChronicHealth(0);
            s.setApacheIi(2);
            s.setQsofa(0);
            s.setSofa(0);
            s.setSepsisRisk("LOW");
            s.setScoredAt(v.getRecordedAt());
            apacheScoreRepository.save(s);
        }
    }

    // ---------- LIS 检验种子数据（标本 / 结果 / 危急值配置） ----------

    private void seedLab() {
        if (labCriticalConfigRepository.count() > 0) return;

        LocalDateTime now = LocalDateTime.now();

        // === 1. 危急值阈值配置 ===
        String[][] criticalDefs = {
                // item, low, high, unit
                {"钾(K+)", "2.5", "6.5", "mmol/L"},
                {"钠(Na+)", "120", "160", "mmol/L"},
                {"葡萄糖(GLU)", "2.8", "22.2", "mmol/L"},
                {"尿素氮(BUN)", "1.0", "35.7", "mmol/L"},
                {"肌酐(Cr)", "20", "442", "μmol/L"},
                {"血红蛋白(Hb)", "50", "200", "g/L"},
                {"血小板计数(PLT)", "30", "1000", "×10^9/L"},
                {"白细胞计数(WBC)", "1.0", "30.0", "×10^9/L"},
                {"肌钙蛋白I(cTnI)", "", "0.04", "ng/mL"},   // 只有上限
                {"谷丙转氨酶(ALT)", "", "500", "U/L"},
                {"肌酸激酶同工酶(CK-MB)", "", "100", "U/L"},
        };
        for (String[] c : criticalDefs) {
            com.hospital.domain.LabCriticalConfig cfg = new com.hospital.domain.LabCriticalConfig();
            cfg.setTestItem(c[0]);
            cfg.setLowThreshold(c[1].isEmpty() ? null : new BigDecimal(c[1]));
            cfg.setHighThreshold(c[2].isEmpty() ? null : new BigDecimal(c[2]));
            cfg.setUnit(c[3]);
            cfg.setNotificationRecipients("科室主任,主治医师");
            cfg.setIsActive(true);
            labCriticalConfigRepository.save(cfg);
        }
        log.info("LIS 种子：危急值配置 {} 条", criticalDefs.length);

        // === 2. 创建额外的 LIS ExamRequest（申请单） ===
        // 关联到已有的患者（patient 1-4）
        // 先找到已有的 exam，避免重复
        List<ExamRequest> lisExams = new ArrayList<>();
        lisExams.addAll(examRepository.findByStatusOrderByCreatedAtAsc(ExamStatus.RECEIVED));
        lisExams.addAll(examRepository.findByStatusOrderByCreatedAtAsc(ExamStatus.IN_PROGRESS));
        lisExams.addAll(examRepository.findByStatusOrderByCreatedAtAsc(ExamStatus.COLLECTED));

        // 如果不够就新建一些
        if (lisExams.size() < 5) {
            long[][] newLisDefs = {
                    // visitId, patientId, doctorId, itemType, fee
                    {2, 2, 2, 1, 45},   // 血常规五分类 → patientId=2 (李娜)
                    {3, 3, 3, 2, 120},  // 肝功能+肾功能 → patientId=3 (王磊)
                    {4, 4, 4, 1, 45},   // 尿常规 → patientId=4 (赵芳)
                    {1, 1, 1, 3, 80},   // 心肌酶谱 → patientId=1 (张三) 危急值演示
            };
            String[] itemNames = {"血常规五分类", "肝功能+肾功能+电解质", "尿常规+沉渣", "心肌酶谱+肌钙蛋白"};
            for (long[] def : newLisDefs) {
                ExamRequest e = new ExamRequest();
                e.setVisitId(def[0]);
                e.setPatientId(def[1]);
                e.setDoctorId(def[2]);
                e.setExamType(ExamType.LIS);
                e.setItemName(itemNames[(int) (def[3] - 1)]);
                e.setExamNo("LIS" + now.format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                        + String.format("%03d", random.nextInt(1000)));
                e.setFee(new BigDecimal(def[4]));
                e.setClinicalNote("入院常规检查");
                e.setStatus(ExamStatus.ORDERED);
                e.setCreatedAt(now.minusHours(random.nextInt(5)));
                lisExams.add(examRepository.save(e));
            }
        }
        log.info("LIS 种子：检验申请单 {} 条", lisExams.size());

        // === 3. 标本（5 个，覆盖各种状态） ===
        String[] specimenTypes = {"BLOOD", "BLOOD", "BLOOD", "URINE", "BLOOD"};
        String[] statuses = {"COLLECTED", "RECEIVED", "COMPLETED", "REJECTED", "IN_PROGRESS"};
        String[] nurses = {"护士张", "护士李", "护士王", "护士赵", "护士陈"};
        List<com.hospital.domain.LabSpecimen> specimens = new ArrayList<>();

        for (int i = 0; i < Math.min(lisExams.size(), 5); i++) {
            com.hospital.domain.LabSpecimen s = new com.hospital.domain.LabSpecimen();
            ExamRequest ex = lisExams.get(i);
            s.setRequestId(ex.getId());
            s.setPatientId(ex.getPatientId());
            s.setSpecimenType(specimenTypes[i]);
            s.setSpecimenCode("BC" + now.minusMinutes(random.nextInt(60)).format(DateTimeFormatter.ofPattern("HHmmss"))
                    + String.format("%04d", 1000 + i));
            s.setCollectionTime(now.minusHours(2L - i).plusMinutes(random.nextInt(30)));
            s.setCollectionPerson(nurses[i]);

            if ("RECEIVED".equals(statuses[i]) || "COMPLETED".equals(statuses[i]) || "IN_PROGRESS".equals(statuses[i])) {
                s.setReceiveTime(now.minusHours(1L - i / 2).plusMinutes(random.nextInt(15)));
                s.setReceivePerson("核收员刘");
            }
            if ("REJECTED".equals(statuses[i])) {
                s.setRejectReason("标本溶血，重新采集");
            }
            s.setStatus(statuses[i]);
            specimens.add(labSpecimenRepository.save(s));

            // 同步申请单状态
            if ("RECEIVED".equals(statuses[i])) ex.setStatus(ExamStatus.RECEIVED);
            else if ("IN_PROGRESS".equals(statuses[i])) ex.setStatus(ExamStatus.IN_PROGRESS);
            else if ("COMPLETED".equals(statuses[i])) ex.setStatus(ExamStatus.IN_PROGRESS);
            examRepository.save(ex);
        }
        log.info("LIS 种子：标本 {} 条", specimens.size());

        // === 4. 检验结果（约 20 个，含 2 个危急值演示） ===
        // 手工预设每个标本的结果
        String[][][] resultDefs = {
                // specimen 0: 血常规五分类（正常 + 一个偏高）
                {
                        {"白细胞计数(WBC)", "11.2", "×10^9/L", "3.5-9.5", "H", "false"},
                        {"红细胞计数(RBC)", "4.8", "×10^12/L", "4.3-5.8", "", "false"},
                        {"血红蛋白(Hb)", "138", "g/L", "130-175", "", "false"},
                        {"血小板计数(PLT)", "220", "×10^9/L", "125-350", "", "false"},
                        {"中性粒细胞比例", "78", "%", "40-75", "H", "false"},
                },
                // specimen 1: 肝功能+肾功能+电解质（含危急值 K=6.5）
                {
                        {"谷丙转氨酶(ALT)", "62", "U/L", "9-50", "H", "false"},
                        {"谷草转氨酶(AST)", "45", "U/L", "15-40", "H", "false"},
                        {"肌酐(Cr)", "88", "μmol/L", "57-97", "", "false"},
                        {"尿素氮(BUN)", "6.2", "mmol/L", "2.9-8.2", "", "false"},
                        {"钾(K+)", "6.5", "mmol/L", "3.5-5.5", "H", "true"},    // 危急值！
                        {"钠(Na+)", "142", "mmol/L", "137-147", "", "false"},
                        {"葡萄糖(GLU)", "5.8", "mmol/L", "3.9-6.1", "", "false"},
                        {"总胆固醇(TC)", "4.8", "mmol/L", "<5.2", "", "false"},
                        {"甘油三酯(TG)", "1.8", "mmol/L", "<1.7", "H", "false"},
                },
                // specimen 2: 尿常规（已完成）
                {
                        {"尿蛋白", "0.1", "", "阴性", "", "false"},
                        {"尿糖", "0.8", "", "阴性", "", "false"},
                        {"尿潜血", "0.02", "", "阴性", "", "false"},
                },
                // specimen 3: 心肌酶谱（危急值 cTnI=3.2）
                {
                        {"肌钙蛋白I(cTnI)", "3.2", "ng/mL", "<0.04", "H", "true"},     // 危急值！
                        {"肌酸激酶同工酶(CK-MB)", "45", "U/L", "0-25", "H", "false"},
                        {"乳酸脱氢酶(LDH)", "280", "U/L", "109-245", "H", "false"},
                },
        };

        int criticalCount = 0;
        int totalResults = 0;
        for (int si = 0; si < resultDefs.length && si < specimens.size(); si++) {
            String[][] defs = resultDefs[si];
            com.hospital.domain.LabSpecimen sp = specimens.get(si);
            for (String[] d : defs) {
                com.hospital.domain.LabResult r = new com.hospital.domain.LabResult();
                r.setRequestId(sp.getRequestId());
                r.setSpecimenId(sp.getId());
                r.setTestItem(d[0]);
                r.setResultValue(d[1]);
                r.setUnit(d[2]);
                r.setReferenceRange(d[3]);
                r.setFlag(d[4].isEmpty() ? null : d[4]);
                boolean isCrit = "true".equals(d[5]);
                r.setIsCritical(isCrit);
                r.setCriticalAlertSent(false);
                r.setResultTime(now.minusHours(random.nextInt(2)));
                r.setResultBy("仪器联机·自动");
                // 只有 COMPLETED 的标本其结果才为 REVIEWED/RELEASED
                r.setStatus("COMPLETED".equals(sp.getStatus()) ? "RELEASED" : "PENDING");
                labResultRepository.save(r);
                totalResults++;
                if (isCrit) criticalCount++;
            }
        }

        log.info("LIS 种子：结果 {} 条（其中危急值 {} 条）", totalResults, criticalCount);

        // === 5. 更新已完成标本的 ExamRequest 状态 ===
        for (com.hospital.domain.LabSpecimen s : specimens) {
            if ("COMPLETED".equals(s.getStatus())) {
                ExamRequest ex = examRepository.findById(s.getRequestId()).orElse(null);
                if (ex != null) {
                    ex.setStatus(ExamStatus.REPORTED);
                    ex.setReportedAt(now);
                    StringBuilder conclusion = new StringBuilder();
                    boolean hasCritical = false;
                    for (com.hospital.domain.LabResult r : labResultRepository.findByRequestIdOrderByIdAsc(ex.getId())) {
                        if (Boolean.TRUE.equals(r.getIsCritical())) hasCritical = true;
                        if (r.getFlag() != null && !r.getFlag().isEmpty()) {
                            conclusion.append(r.getTestItem()).append(" ")
                                    .append(r.getResultValue()).append(r.getFlag()).append("; ");
                        }
                    }
                    if (hasCritical) conclusion.insert(0, "⚠ 危急值提示; ");
                    ex.setReportConclusion(conclusion.length() > 300
                            ? conclusion.substring(0, 300) : conclusion.toString());
                    ex.setReportText(conclusion.toString());
                    examRepository.save(ex);
                }
            }
        }

        log.info("LIS 种子数据初始化完成 ✅");
    }

    // ---------- PACS 影像种子数据 ----------

    private void seedPacs() {
        // 幂等：如果已经有 PacsImage 说明已 seed 过
        if (pacsImageRepository.count() > 0) return;

        LocalDateTime now = LocalDateTime.now();

        // === 创建 4 个 PACS ExamRequest ===
        // 先找已有的患者/医生
        List<com.hospital.domain.Patient> patients = patientRepository.findAll();
        List<com.hospital.domain.Doctor> doctors = doctorRepository.findAll();

        String[][] pacsDefs = {
                // itemName, modality, bodyPart, fee, clinicalNote, patientIdx, doctorIdx, 影像数量
                {"胸部CT平扫", "CT", "CHEST", "280", "咳嗽2周待查", "0", "0", "5"},
                {"腹部B超", "US", "ABDOMEN", "120", "腹痛3天", "1", "1", "4"},
                {"胸部DR", "DR", "CHEST", "90", "入职体检", "2", "2", "2"},
                {"头颅MRI平扫", "MR", "HEAD", "680", "头痛伴呕吐待查", "3", "3", "6"},
        };

        List<ExamRequest> pacsRequests = new ArrayList<>();
        for (String[] def : pacsDefs) {
            ExamRequest e = new ExamRequest();
            e.setExamType(ExamType.PACS);
            e.setItemName(def[0]);
            e.setModality(def[1]);
            e.setBodyPart(def[2]);
            e.setFee(new BigDecimal(def[3]));
            e.setClinicalNote(def[4]);
            e.setPatientId(patients.get(Integer.parseInt(def[5])).getId());
            e.setDoctorId(doctors.get(Integer.parseInt(def[6])).getId());
            // 关联一个 visit（如果有的话）
            List<Visit> visits = visitRepository.findByPatientIdOrderByStartedAtDesc(e.getPatientId());
            if (!visits.isEmpty()) {
                e.setVisitId(visits.get(0).getId());
            } else {
                e.setVisitId(1L);
            }
            e.setExamNo("PACS" + now.format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                    + String.format("%03d", random.nextInt(1000)));
            e.setStudyUid("1.2.840.10003." + UUID.randomUUID().toString().replace("-", "").substring(0, 24));
            e.setCreatedAt(now.minusHours(random.nextInt(10)));
            e.setStatus(ExamStatus.IN_PROGRESS); // 直接有影像，模拟"已上传待报告"
            pacsRequests.add(examRepository.save(e));
        }

        // === 为每个申请生成伪影像 ===
        for (int i = 0; i < pacsRequests.size(); i++) {
            ExamRequest req = pacsRequests.get(i);
            int imageCount = Integer.parseInt(pacsDefs[i][7]);
            pacsService.uploadImages(req.getId(), imageCount);
            log.info("PACS 种子：申请 {} ({}) 已生成 {} 张影像",
                    req.getExamNo(), req.getItemName(), imageCount);
        }

        // === 其中 2 个已出报告（结构化 + 普通） ===
        // 第 1 个：胸部CT → 已报告
        ExamRequest reported1 = pacsRequests.get(0);
        reported1.setStatus(ExamStatus.REPORTED);
        reported1.setReporterId(doctors.get(0).getId());
        reported1.setReportedAt(now.minusHours(2));
        reported1.setReportText("双肺纹理清晰，各叶支气管通畅，肺实质未见明显异常密度影。\n" +
                "纵隔居中，气管及主支气管通畅，纵隔内未见明显肿大淋巴结。\n" +
                "双侧胸膜未见明显增厚，双侧胸腔未见明显积液。\n" +
                "心脏各房室大小正常，主动脉壁未见明显钙化。");
        reported1.setReportConclusion("胸部CT平扫未见明显异常。建议定期体检复查。");
        reported1.setStructuredReport(
                "{\"findings\":\"双肺纹理清晰，各叶支气管通畅，肺实质未见明显异常密度影；纵隔居中，气管及主支气管通畅，纵隔内未见明显肿大淋巴结；双侧胸膜未见明显增厚，双侧胸腔未见明显积液；心脏各房室大小正常，主动脉壁未见明显钙化。\"," +
                "\"impression\":\"胸部CT平扫未见明显异常。建议定期体检复查。\"," +
                "\"techNote\":\"检查顺利完成，图像质量良好，满足诊断要求。\"}");
        examRepository.save(reported1);

        // 第 3 个：胸部DR → 已报告
        ExamRequest reported2 = pacsRequests.get(2);
        reported2.setStatus(ExamStatus.REPORTED);
        reported2.setReporterId(doctors.get(2).getId());
        reported2.setReportedAt(now.minusDays(1));
        reported2.setReportText("胸廓对称，双肺纹理清晰，各叶支气管通畅；双肺门影不大，结构清晰；" +
                "心影大小正常，心胸比约0.45；主动脉弓及降主动脉走行自然，未见明显增宽；双侧肋膈角锐利，膈面光滑。");
        reported2.setReportConclusion("胸部DR未见明显异常。");
        reported2.setStructuredReport(
                "{\"findings\":\"胸廓对称，双肺纹理清晰，各叶支气管通畅；双肺门影不大，结构清晰；心影大小正常，心胸比约0.45；主动脉弓及降主动脉走行自然，未见明显增宽；双侧肋膈角锐利，膈面光滑。\"," +
                "\"impression\":\"胸部DR未见明显异常。\"," +
                "\"techNote\":\"检查顺利完成，图像质量良好。\"}");
        examRepository.save(reported2);

        log.info("PACS 种子：{} 个申请单 + {} 张伪影像（{} 已报告 / {} 待报告）",
                pacsRequests.size(), pacsImageRepository.count(), 2, pacsRequests.size() - 2);
        log.info("PACS 种子数据初始化完成 ✅");
    }

    // ---------- 互联网医院：线上问诊 + 处方模板 + 电子处方流转 ----------

    private void seedInternetHospital() {
        // 先查患者和医生（用已存在的 ID）
        List<Patient> patients = patientRepository.findAll();
        List<Doctor> doctors = doctorRepository.findAll();
        if (patients.isEmpty() || doctors.isEmpty()) {
            log.warn("跳过互联网医院种子：缺患者或医生");
            return;
        }

        // -------- 1. 线上问诊会话 --------
        LocalDateTime now = LocalDateTime.now();

        ConsultSession s1 = new ConsultSession();
        s1.setSessionNo("IH20260829100001");
        s1.setPatientId(patients.get(0).getId());
        s1.setDoctorId(doctors.get(0).getId()); // 内科医生
        s1.setChiefComplaint("头晕伴血压升高 3 天");
        s1.setSymptoms("近 3 天来反复头晕、头胀，自测血压 150/95mmHg，无胸痛、无恶心呕吐，既往有高血压病史 5 年，长期服硝苯地平。");
        s1.setStatus("PENDING");
        s1.setStartedAt(now.minusMinutes(30));
        consultSessionRepository.save(s1);

        ConsultSession s2 = new ConsultSession();
        s2.setSessionNo("IH20260829100002");
        s2.setPatientId(patients.get(1).getId());
        s2.setDoctorId(doctors.get(0).getId());
        s2.setChiefComplaint("多饮多尿 1 年，空腹血糖 8.5mmol/L");
        s2.setSymptoms("患者女性，62 岁，1 年来出现多饮多尿，体重下降 3kg，空腹血糖 8.5mmol/L，OGTT 2h 血糖 12mmol/L。");
        s2.setStatus("IN_PROGRESS");
        s2.setDiagnosis("2 型糖尿病");
        s2.setStartedAt(now.minusMinutes(15));
        consultSessionRepository.save(s2);

        ConsultSession s3 = new ConsultSession();
        s3.setSessionNo("IH20260829100003");
        s3.setPatientId(patients.get(2).getId());
        s3.setDoctorId(doctors.size() > 3 ? doctors.get(3).getId() : doctors.get(0).getId());
        s3.setChiefComplaint("咳嗽咳痰 1 周加重 2 天");
        s3.setSymptoms("患者 1 周前受凉后出现咳嗽、咳白色黏痰，近 2 天加重，痰转为黄色浓痰，伴发热 T38.5℃，无胸痛。");
        s3.setStatus("COMPLETED");
        s3.setDiagnosis("急性支气管炎");
        s3.setTreatmentPlan("1. 头孢克肟片 50mg bid × 7 天；2. 氨溴索片 30mg tid × 5 天；3. 川贝枇杷口服液 10ml tid × 7 天。多饮水，注意休息。");
        s3.setStartedAt(now.minusHours(2));
        s3.setEndedAt(now.minusMinutes(90));
        consultSessionRepository.save(s3);

        // -------- 2. 处方模板（5 个常用方） --------
        // drugId 对应：10 二甲双胍 / 11 硝苯地平 / 12 缬沙坦 / 13 美托洛尔 / 2 头孢克肟 /
        //              20 氨溴索 / 25 川贝枇杷 / 16 奥美拉唑 / 18 多潘立酮 / 17 碳酸氢钠 /
        //              24 连花清瘟 / 8 对乙酰氨基酚 / 22 维生素C / 14 格列本脲 / 1 阿莫西林
        PrescriptionTemplate tplHypertension = new PrescriptionTemplate();
        tplHypertension.setName("原发性高血压常用方");
        tplHypertension.setApplicableDisease("原发性高血压,高血压病");
        tplHypertension.setCategory("CHRONIC_HYPERTENSION");
        tplHypertension.setItemsJson("[{\"drugId\":11,\"drugName\":\"硝苯地平缓释片\",\"dosage\":\"20mg\",\"frequency\":\"QD\",\"duration\":\"30天\",\"quantity\":30}," +
                "{\"drugId\":12,\"drugName\":\"苯磺酸氨氯地平片\",\"dosage\":\"5mg\",\"frequency\":\"QD\",\"duration\":\"30天\",\"quantity\":30}," +
                "{\"drugId\":13,\"drugName\":\"美托洛尔缓释片\",\"dosage\":\"47.5mg\",\"frequency\":\"QD\",\"duration\":\"30天\",\"quantity\":30}]");
        tplHypertension.setUsageCount(128);
        tplHypertension.setNote("适合 2 级及以上高血压，联合用药");
        prescriptionTemplateRepository.save(tplHypertension);

        PrescriptionTemplate tplDiabetes = new PrescriptionTemplate();
        tplDiabetes.setName("2 型糖尿病常用方");
        tplDiabetes.setApplicableDisease("2型糖尿病,糖尿病");
        tplDiabetes.setCategory("CHRONIC_DIABETES");
        tplDiabetes.setItemsJson("[{\"drugId\":14,\"drugName\":\"盐酸二甲双胍缓释片\",\"dosage\":\"0.5g\",\"frequency\":\"BID\",\"duration\":\"30天\",\"quantity\":60}," +
                "{\"drugId\":15,\"drugName\":\"格列美脲片\",\"dosage\":\"2mg\",\"frequency\":\"QD\",\"duration\":\"30天\",\"quantity\":30}]");
        tplDiabetes.setUsageCount(96);
        tplDiabetes.setNote("肾功能正常的 2 型糖尿病患者首选");
        prescriptionTemplateRepository.save(tplDiabetes);

        PrescriptionTemplate tplCold = new PrescriptionTemplate();
        tplCold.setName("感冒/上呼吸道感染常用方");
        tplCold.setApplicableDisease("急性上呼吸道感染,感冒,发热");
        tplCold.setCategory("COMMON_RESP");
        tplCold.setItemsJson("[{\"drugId\":24,\"drugName\":\"连花清瘟胶囊\",\"dosage\":\"4粒\",\"frequency\":\"TID\",\"duration\":\"7天\",\"quantity\":84}," +
                "{\"drugId\":8,\"drugName\":\"对乙酰氨基酚片\",\"dosage\":\"500mg\",\"frequency\":\"PRN\",\"duration\":\"3天\",\"quantity\":6}," +
                "{\"drugId\":22,\"drugName\":\"维生素C片\",\"dosage\":\"100mg\",\"frequency\":\"TID\",\"duration\":\"7天\",\"quantity\":21}]");
        tplCold.setUsageCount(256);
        prescriptionTemplateRepository.save(tplCold);

        PrescriptionTemplate tplGastritis = new PrescriptionTemplate();
        tplGastritis.setName("急性胃炎常用方");
        tplGastritis.setApplicableDisease("急性胃炎,慢性胃炎,消化性溃疡");
        tplGastritis.setCategory("COMMON_DIGEST");
        tplGastritis.setItemsJson("[{\"drugId\":16,\"drugName\":\"奥美拉唑肠溶胶囊\",\"dosage\":\"20mg\",\"frequency\":\"QD\",\"duration\":\"14天\",\"quantity\":14}," +
                "{\"drugId\":18,\"drugName\":\"多潘立酮片\",\"dosage\":\"10mg\",\"frequency\":\"TID\",\"duration\":\"14天\",\"quantity\":42}," +
                "{\"drugId\":17,\"drugName\":\"铝碳酸镁咀嚼片\",\"dosage\":\"0.5g\",\"frequency\":\"TID\",\"duration\":\"7天\",\"quantity\":21}]");
        tplGastritis.setUsageCount(74);
        prescriptionTemplateRepository.save(tplGastritis);

        PrescriptionTemplate tplBronchitis = new PrescriptionTemplate();
        tplBronchitis.setName("急性支气管炎常用方");
        tplBronchitis.setApplicableDisease("急性支气管炎,咳嗽,肺部感染");
        tplBronchitis.setCategory("COMMON_RESP");
        tplBronchitis.setItemsJson("[{\"drugId\":2,\"drugName\":\"头孢克肟分散片\",\"dosage\":\"100mg\",\"frequency\":\"BID\",\"duration\":\"7天\",\"quantity\":14}," +
                "{\"drugId\":23,\"drugName\":\"复方甘草片\",\"dosage\":\"3片\",\"frequency\":\"TID\",\"duration\":\"7天\",\"quantity\":21}," +
                "{\"drugId\":25,\"drugName\":\"蓝芩口服液\",\"dosage\":\"10ml\",\"frequency\":\"TID\",\"duration\":\"7天\",\"quantity\":21}]");
        tplBronchitis.setUsageCount(143);
        prescriptionTemplateRepository.save(tplBronchitis);

        // -------- 3. 电子处方（全流转状态 + 互联网医院标记） --------
        // 用互联网医院 Service 创建并设置状态，这样走完整逻辑
        Drug d1 = drugRepository.findById(11L).orElse(null); // 硝苯地平
        Drug d2 = drugRepository.findById(12L).orElse(null); // 氨氯地平
        Drug d3 = drugRepository.findById(2L).orElse(null);  // 头孢克肟
        Drug d4 = drugRepository.findById(24L).orElse(null); // 连花清瘟
        Drug d5 = drugRepository.findById(16L).orElse(null); // 奥美拉唑
        Drug d6 = drugRepository.findById(14L).orElse(null); // 二甲双胍
        log.info("处方种子准备：d1={}, d2={}, d3={}, d4={}, d5={}, d6={}",
                d1 != null ? d1.getName() : "NULL",
                d2 != null ? d2.getName() : "NULL",
                d3 != null ? d3.getName() : "NULL",
                d4 != null ? d4.getName() : "NULL",
                d5 != null ? d5.getName() : "NULL",
                d6 != null ? d6.getName() : "NULL");

        if (d1 != null && d2 != null && d3 != null && d4 != null && d5 != null && d6 != null) {
            try {
            // SUBMITTED（互联网医院刚提交）
            Prescription pSub = buildPrescription(
                    "IH20260829-RX001", patients.get(0).getId(),
                    doctors.get(0).getId(), true, s1.getId(),
                    "原发性高血压", PrescriptionStatus.SUBMITTED,
                    now.minusMinutes(25), d1, d2);
            prescriptionRepository.save(pSub);

            // PAID（患者已缴费，等药师审核）
            Prescription pPaid = buildPrescription(
                    "IH20260829-RX002", patients.get(1).getId(),
                    doctors.get(0).getId(), true, s2.getId(),
                    "2 型糖尿病", PrescriptionStatus.PAID,
                    now.minusMinutes(10), d6, null);
            pPaid.setPaidAt(now.minusMinutes(5));
            prescriptionRepository.save(pPaid);

            // REVIEWED（药师已审核通过，等发药）
            Prescription pRev = buildPrescription(
                    "IH20260829-RX003", patients.get(2).getId(),
                    doctors.size() > 3 ? doctors.get(3).getId() : doctors.get(0).getId(),
                    true, s3.getId(), "急性支气管炎",
                    PrescriptionStatus.REVIEWED, now.minusHours(2),
                    d3, d4);
            pRev.setPaidAt(now.minusHours(1));
            pRev.setReviewBy("王药师");
            pRev.setReviewAt(now.minusMinutes(50));
            pRev.setReviewNotes("[{\"level\":\"INFO\",\"message\":\"头孢克肟与复方甘草片无已知相互作用\"}]");
            prescriptionRepository.save(pRev);

            // DISPENSING（正在发药）
            Prescription pDisp = buildPrescription(
                    "IH20260829-RX004", patients.size() > 3 ? patients.get(3).getId() : patients.get(0).getId(),
                    doctors.get(0).getId(), true, null,
                    "急性上呼吸道感染", PrescriptionStatus.DISPENSING,
                    now.minusHours(1), d4, null);
            pDisp.setPaidAt(now.minusMinutes(45));
            pDisp.setReviewBy("王药师");
            pDisp.setReviewAt(now.minusMinutes(40));
            prescriptionRepository.save(pDisp);

            // DISPENSED（已发药，闭环）
            Prescription pDone = buildPrescription(
                    "IH20260828-RX001", patients.size() > 4 ? patients.get(4).getId() : patients.get(0).getId(),
                    doctors.get(0).getId(), true, null,
                    "高血压复诊", PrescriptionStatus.DISPENSED,
                    now.minusDays(1), d1, d2);
            pDone.setPaidAt(now.minusDays(1).minusMinutes(20));
            pDone.setReviewBy("王药师");
            pDone.setReviewAt(now.minusDays(1).minusMinutes(15));
            pDone.setDispensedAt(now.minusDays(1).minusMinutes(10));
            prescriptionRepository.save(pDone);

            // CANCELLED（医生作废，药物相互作用风险）
            Prescription pCan = buildPrescription(
                    "IH20260828-RX002", patients.size() > 5 ? patients.get(5).getId() : patients.get(0).getId(),
                    doctors.get(0).getId(), true, null,
                    "高血压 + 感染", PrescriptionStatus.CANCELLED,
                    now.minusDays(1).minusHours(3), d1, d3);
            pCan.setReviewNotes("[{\"level\":\"WARN\",\"message\":\"硝苯地平 + 红霉素 → 硝苯地平血药浓度可能升高，建议调整\"}]");
            prescriptionRepository.save(pCan);
            } catch (Exception ex) {
                log.error("互联网医院处方种子出错", ex);
            }
        } else {
            log.warn("跳过互联网医院处方种子：药物未全部找到");
        }

        log.info("互联网医院种子：{} 个问诊会话 + {} 个处方模板 + 电子处方覆盖全流转状态 ✅",
                consultSessionRepository.count(), prescriptionTemplateRepository.count());
    }

    private Prescription buildPrescription(String no, Long patientId, Long doctorId,
                                           boolean isOnline, Long consultId, String diagnosis,
                                           PrescriptionStatus status, LocalDateTime createdAt,
                                           Drug... drugs) {
        Prescription p = new Prescription();
        p.setPrescriptionNo(no);
        p.setPatientId(patientId);
        p.setDoctorId(doctorId);
        p.setIsOnline(isOnline);
        p.setConsultSessionId(consultId);
        p.setDiagnosis(diagnosis);
        p.setStatus(status);
        p.setCreatedAt(createdAt);

        BigDecimal total = BigDecimal.ZERO;
        for (int i = 0; i < drugs.length; i++) {
            Drug d = drugs[i];
            if (d == null) continue;
            PrescriptionItem item = new PrescriptionItem();
            item.setPrescription(p);
            item.setDrugId(d.getId());
            item.setDrugName(d.getName());
            item.setDrugSpec(d.getSpec());
            item.setQuantity(14 + i * 7);
            item.setDosage(dosageFor(d));
            item.setFrequency(i == 0 ? "QD" : i == 1 ? "BID" : "TID");
            item.setDays(7);
            item.setUnitPrice(d.getPrice());
            BigDecimal amt = d.getPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
            item.setAmount(amt);
            p.getItems().add(item);
            total = total.add(amt);
        }
        p.setTotalAmount(total);
        return p;
    }

    private String dosageFor(Drug d) {
        switch (d.getId().intValue()) {
            case 11: return "20mg";   // 硝苯地平缓释片
            case 12: return "5mg";    // 苯磺酸氨氯地平片
            case 2:  return "100mg";  // 头孢克肟分散片
            case 24: return "4粒";    // 连花清瘟胶囊
            case 14: return "0.5g";   // 盐酸二甲双胍缓释片
            case 16: return "20mg";   // 奥美拉唑肠溶胶囊
            default: return "常规剂量";
        }
    }

    /** 数字孪生数据补充：今日检查（CT/MRI/DR/超声/检验）+ 今日就诊中，让运营看板/3D 场景数据更丰富。 */
    private void seedTwinData(List<Patient> patients, List<Doctor> doctors, List<Department> depts) {
        if (patients.isEmpty() || doctors.isEmpty()) {
            log.warn("跳过数字孪生数据：缺患者或医生");
            return;
        }
        LocalDate today = LocalDate.now();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime dayStart = today.atTime(8, 0);

        // 1. 今日检查（覆盖 CT/MRI/DR/超声/检验），状态分布：已报告/检测中/待排队
        String[][] examDefs = {
                {"胸部CT平扫", "PACS"}, {"头颅CT平扫", "PACS"}, {"腹部CT增强", "PACS"},
                {"头颅MRI平扫", "PACS"}, {"腰椎MRI平扫", "PACS"}, {"膝关节MRI", "PACS"},
                {"胸部DR正位片", "PACS"}, {"四肢DR", "PACS"}, {"脊柱DR", "PACS"},
                {"腹部B超", "PACS"}, {"心脏彩超", "PACS"}, {"甲状腺B超", "PACS"}, {"产科B超", "PACS"},
                {"血常规五分类", "LIS"}, {"生化全项", "LIS"}, {"尿常规", "LIS"}, {"凝血四项", "LIS"},
                {"甲状腺功能", "LIS"}, {"肿瘤标志物", "LIS"}, {"乙肝五项", "LIS"}, {"空腹血糖", "LIS"},
        };
        int examSeq = 0;
        for (String[] def : examDefs) {
            String itemName = def[0];
            ExamType type = "LIS".equals(def[1]) ? ExamType.LIS : ExamType.PACS;
            Patient p = patients.get((examSeq * 7 + 3) % patients.size());
            Doctor d = doctors.get(examSeq % doctors.size());
            Visit v = visit(p, d, d.getDeptId(), VisitStatus.COMPLETED,
                    dayStart.plusMinutes(examSeq * 20), dayStart.plusMinutes(examSeq * 20 + 15));
            int mod = examSeq % 3;
            ExamStatus status = mod == 0 ? ExamStatus.REPORTED : (mod == 1 ? ExamStatus.IN_PROGRESS : ExamStatus.ORDERED);
            String report = status == ExamStatus.REPORTED ? "检查所见未见明显异常。" : null;
            String conclusion = status == ExamStatus.REPORTED ? itemName + "未见明显异常。" : null;
            exam(v, type, itemName, status, report, conclusion, now);
            examSeq++;
        }

        // 2. 今日就诊中（IN_PROGRESS，模拟医生正在接诊）
        for (int i = 0; i < 5; i++) {
            Patient p = patients.get((i * 11 + 5) % patients.size());
            Doctor d = doctors.get((i * 3) % doctors.size());
            visit(p, d, d.getDeptId(), VisitStatus.IN_PROGRESS, now.minusMinutes(20 + i * 5), null);
        }

        log.info("数字孪生数据：补充今日检查 {} 项 + 就诊中 {} 人 ✅", examDefs.length, 5);
    }
}
