export interface Department {
  id: number;
  code: string;
  name: string;
  category: string;
  location: string;
  intro: string;
  status: number;
}

export interface Doctor {
  id: number;
  deptId: number;
  name: string;
  title: string;
  gender: number;
  intro: string;
  status: number;
}

export type TimeSlot = 'MORNING' | 'AFTERNOON';

export interface Schedule {
  id: number;
  doctorId: number;
  deptId: number;
  visitDate: string; // yyyy-MM-dd
  timeSlot: TimeSlot;
  totalQuota: number;
  bookedCount: number;
  available: number;
  fee: number;
  status: number;
}

export type AppointmentStatus = 'BOOKED' | 'VISITED' | 'CANCELLED' | 'NOSHOW';
export type PayStatus = 'UNPAID' | 'PAID';

export interface Patient {
  id: number;
  name: string;
  gender: number;
  idCard: string; // 已脱敏
  phone: string; // 已脱敏
  birthDate: string | null;
  address: string;
  allergyHistory?: string | null;
  pastHistory?: string | null;
  ecgFilePath?: string | null;
  createdAt: string;
}

export interface Appointment {
  id: number;
  appointmentNo: string;
  patientId: number;
  patientName?: string;
  scheduleId: number;
  doctorId: number;
  doctorName?: string;
  deptId: number;
  deptName?: string;
  visitDate: string;
  timeSlot: TimeSlot;
  seqNo: number;
  status: AppointmentStatus;
  fee: number;
  payStatus: PayStatus;
  ecgFilePath?: string | null;
  createdAt: string;
}

// ---------- Phase 2: 就诊 + 电子病历 ----------

export type VisitType = 'OUTPATIENT' | 'EMERGENCY' | 'INPATIENT' | 'PHYSICAL';
export type VisitStatus = 'IN_PROGRESS' | 'COMPLETED';

/** 就诊记录 */
export interface Visit {
  id: number;
  visitNo: string;
  appointmentId: number | null;
  patientId: number;
  patientName?: string;
  doctorId: number;
  doctorName?: string;
  deptId: number;
  deptName?: string;
  visitType: VisitType;
  status: VisitStatus;
  startedAt: string;
  endedAt: string | null;
  createdAt: string;
}

/** AI 质控问题 */
export interface EmrIssue {
  type: 'COMPLETENESS' | 'TERMINOLOGY' | 'LOGIC';
  severity: 'LOW' | 'MEDIUM' | 'HIGH';
  field: string;
  message: string;
  suggestion?: string;
}

/** 电子病历 */
export interface MedicalRecord {
  id: number;
  recordNo: string;
  visitId: number;
  patientId: number;
  patientName?: string;
  doctorId: number;
  doctorName?: string;
  deptName?: string;
  chiefComplaint: string;
  presentIllness: string | null;
  pastHistory: string | null;
  physicalExam: string | null;
  diagnosis: string;
  plan: string | null;
  aiQcScore: number;
  aiIssues: EmrIssue[];
  createdAt: string;
}

// ---------- Phase 3: 认证 / 药品处方 / 检查检验 / 收费 / 驾驶舱 ----------

export type Role = 'ADMIN' | 'DOCTOR' | 'NURSE' | 'REGISTRAR' | 'PHARMACIST' | 'TECHNICIAN' | 'PATIENT';

export interface LoginUser {
  token: string;
  userId: number;
  username: string;
  name: string;
  role: Role;
  doctorId: number | null;
}

/** 药品 */
export interface Drug {
  id: number;
  code: string;
  name: string;
  spec?: string | null;
  unit?: string | null;
  price: number;
  stock: number;
  category?: string | null;
  antibioticLevel: number;
  prescriptionRequired: boolean;
  status: number;
}

export type PrescriptionStatus =
  | 'CREATED'
  | 'SUBMITTED'
  | 'PAID'
  | 'REVIEWED'
  | 'DISPENSING'
  | 'DISPENSED'
  | 'CANCELLED';

/** 处方明细 */
export interface PrescriptionItem {
  id?: number;
  drugId: number;
  drugName: string;
  drugSpec?: string | null;
  quantity: number;
  usage?: string | null;
  dosage?: string | null;
  frequency?: string | null;
  days?: number | null;
  unitPrice: number;
  amount: number;
}

/** 处方 */
export interface Prescription {
  id: number;
  prescriptionNo: string;
  visitId?: number | null;
  patientId: number;
  patientName?: string | null;
  doctorId: number;
  doctorName?: string | null;
  deptName?: string | null;
  status: PrescriptionStatus;
  totalAmount?: number | null;
  /** 合理用药审核 JSON 数组（字符串数组） */
  reviewNotes?: string | null;
  items?: PrescriptionItem[];
  isOnline?: boolean;
  consultSessionId?: number | null;
  diagnosis?: string | null;
  reviewBy?: string | null;
  reviewAt?: string | null;
  paidAt?: string | null;
  dispensedAt?: string | null;
  createdAt: string;
}

/** 互联网医院线上问诊会话 */
export interface ConsultSession {
  id: number;
  sessionNo: string;
  patientId: number;
  patientName?: string | null;
  doctorId: number;
  doctorName?: string | null;
  department?: string | null;
  status: string;
  chiefComplaint?: string | null;
  symptoms?: string | null;
  diagnosis?: string | null;
  treatmentPlan?: string | null;
  prescriptionId?: number | null;
  startedAt?: string | null;
  endedAt?: string | null;
  createdAt?: string | null;
}

/** 处方模板 */
export interface PrescriptionTemplate {
  id: number;
  name: string;
  applicableDisease?: string | null;
  createdBy?: number | null;
  category?: string | null;
  itemsJson?: string | null;
  usageCount?: number | null;
  note?: string | null;
  createdAt?: string | null;
}

export type ExamType = 'LIS' | 'PACS' | 'ECG';
export type ExamStatus = 'ORDERED' | 'COLLECTED' | 'RECEIVED' | 'IN_PROGRESS' | 'REPORTED' | 'CANCELLED';

/** 检查/检验申请 */
export interface ExamRequest {
  id: number;
  examNo: string;
  visitId: number;
  patientId: number;
  patientName?: string | null;
  doctorId: number;
  doctorName?: string | null;
  examType: ExamType;
  itemName: string;
  status: ExamStatus;
  clinicalNote?: string | null;
  reportText?: string | null;
  reportConclusion?: string | null;
  reporterId?: number | null;
  reportedAt?: string | null;
  fee?: number | null;
  createdAt: string;
  // ---- PACS 专用 ----
  modality?: string | null;       // CT/MR/DR/US
  bodyPart?: string | null;       // CHEST/ABDOMEN/HEAD
  studyUid?: string | null;
  imageList?: string | null;
  structuredReport?: string | null; // JSON
}

// ========== LIS 检验增强类型 ==========

// ========== PACS 影像增强类型 ==========

/** PACS 影像文件（伪 DICOM） */
export interface PacsImage {
  id: number;
  requestId: number;
  patientId: number;
  instanceNo: number;
  sopUid?: string | null;
  fileSize?: number | null;
  width?: number | null;
  height?: number | null;
  windowCenter?: number | null;
  windowWidth?: number | null;
  thumbBase64?: string | null;  // 缩略图 data URL
  imageBase64?: string | null; // 完整影像 data URL
  uploadTime?: string | null;
  createdAt?: string | null;
}

/** PACS 结构化报告模板 */
export interface PacsReportTemplate {
  name: string;           // 胸部CT平扫 / 腹部B超
  modality: string;       // CT / US / DR / MR
  findings: Array<{ text: string; severity: string }>;
  impression: string;
  techNote: string;
}

/** PACS 结构化报告（解析后） */
export interface StructuredReport {
  findings?: string;
  impression?: string;
  techNote?: string;
}

// ========== LIS 检验增强类型 ==========

/** 检验标本状态 */
export type SpecimenStatus = 'COLLECTED' | 'RECEIVED' | 'REJECTED' | 'IN_PROGRESS' | 'COMPLETED';

/** 检验标本 */
export interface LabSpecimen {
  id: number;
  requestId: number;
  patientId: number;
  specimenType: string;
  specimenCode: string;
  collectionTime?: string | null;
  collectionPerson?: string | null;
  receiveTime?: string | null;
  receivePerson?: string | null;
  status: SpecimenStatus;
  rejectReason?: string | null;
  createdAt: string;
  /** 服务端填充 */
  patientName?: string;
  itemName?: string;
}

/** 检验结果状态 */
export type LabResultStatus = 'PENDING' | 'REVIEWED' | 'RELEASED';

/** 单项目检验结果 */
export interface LabResult {
  id: number;
  requestId: number;
  specimenId?: number | null;
  testItem: string;
  resultValue: string;
  unit?: string | null;
  referenceRange?: string | null;
  /** H标(偏高) / L标(偏低) / 空(正常) */
  flag?: string | null;
  isCritical: boolean;
  criticalAlertSent: boolean;
  resultTime?: string | null;
  resultBy?: string | null;
  status: LabResultStatus;
  createdAt: string;
}

/** 危急值阈值配置 */
export interface LabCriticalConfig {
  id: number;
  testItem: string;
  lowThreshold?: number | null;
  highThreshold?: number | null;
  unit?: string | null;
  notificationRecipients?: string | null;
  isActive: boolean;
}

/** 质控图数据点 */
export interface QcPoint {
  seq: number;
  value: number;
  isOutOfControl: boolean;
}

/** 质控 Levey-Jennings 数据 */
export interface QcData {
  testItem: string;
  mean: number;
  sd: number;
  ucl: number;    // mean + 2sd
  lcl: number;    // mean - 2sd
  ucl3: number;   // mean + 3sd
  lcl3: number;   // mean - 3sd
  points: QcPoint[];
}

export type ChargeStatus = 'UNPAID' | 'PAID' | 'REFUNDED';
export type PayChannel = 'CASH' | 'BANK_CARD' | 'INSURANCE' | 'WECHAT' | 'ALIPAY';

/** 费用明细 */
export interface ChargeItem {
  id: number;
  visitId?: number | null;
  patientId: number;
  category: 'REGISTRATION' | 'DRUG' | 'EXAM' | 'TREATMENT';
  itemName: string;
  bizNo?: string | null;
  amount: number;
  status: ChargeStatus;
  createdAt: string;
  paidAt?: string | null;
}

/** 支付记录（发票） */
export interface Payment {
  id: number;
  invoiceNo: string;
  visitId?: number | null;
  patientId: number;
  amount: number;
  channel: PayChannel;
  cashierId?: number | null;
  paidAt: string;
}

/** 收费日报 */
export interface DailyReport {
  date: string;
  total: number;
  count: number;
  byChannel: Record<string, number>;
  payments: Payment[];
}

/** 驾驶舱统计 */
export interface DashboardStats {
  todayRegistrations: number;
  todayVisits: number;
  todayPrescriptions: number;
  todayExams: number;
  todayIncome: number;
  unpaidCount: number;
  /** 当前在院人数 */
  inHospitalCount?: number;
  /** 急诊待诊人数 */
  emergencyWaiting?: number;
  /** 进行中手术台次（含复苏） */
  ongoingSurgeries?: number;
  /** 近效期药品批次（180 天内） */
  nearExpiryBatches?: number;
  deptRank: { deptName: string; count: number }[];
  trend: { date: string; count: number }[];
}

// ---------- Phase 8: 系统管理与运营分析 ----------

/** 用户管理视图（不暴露密码哈希） */
export interface UserVO {
  id: number;
  username: string;
  name: string;
  role: Role;
  doctorId: number | null;
  status: number;
  createdAt: string;
}

/** 14 天趋势行 */
export interface TrendRow {
  date: string;
  appointments: number;
  income: number;
}

/** 科室运营行（近 30 天） */
export interface DeptOpsRow {
  deptName: string;
  appointments: number;
  visits: number;
  inHospital: number;
}

/** 简化 DRG 分组行 */
export interface DrgRow {
  diagnosis: string;
  caseCount: number;
  avgDays: number;
  totalCost: number;
}

/** 运营分析总览 */
export interface AnalyticsOverview {
  trend: TrendRow[];
  deptOps: DeptOpsRow[];
  drg: DrgRow[];
}

/** 号源排班（管理端） */
export interface ScheduleVO {
  id: number;
  doctorId: number;
  deptId: number;
  visitDate: string;
  timeSlot: 'MORNING' | 'AFTERNOON';
  totalQuota: number;
  bookedCount: number;
  available: number;
  fee: number;
  status: number;
}

// ---------- Phase 4: 住院管理 ----------

export type AdmissionStatus = 'ADMITTED' | 'IN_HOSPITAL' | 'DISCHARGED';
export type BedStatus = 'EMPTY' | 'OCCUPIED' | 'CLEANING';
export type OrderType = 'LONG_TERM' | 'TEMPORARY';
export type OrderCategory = 'DRUG' | 'EXAM' | 'TREATMENT' | 'NURSING';
export type OrderStatus = 'DRAFT' | 'ACTIVE' | 'CHECKED' | 'EXECUTED' | 'STOPPED' | 'CANCELLED';

/** 床位 */
export interface Bed {
  id: number;
  bedNo: string;
  wardName: string;
  deptId: number;
  deptName: string;
  genderLimit: number;
  status: BedStatus;
  occupiedBy?: number | null;
  patientName?: string | null;
}

/** 住院入院记录 */
export interface InpatientAdmission {
  id: number;
  admissionNo: string;
  patientId: number;
  deptId: number;
  doctorId: number;
  bedId?: number | null;
  admissionTime: string;
  admissionDiagnosis: string;
  deposit: number;
  status: AdmissionStatus;
  dischargeTime?: string | null;
  dischargeDiagnosis?: string | null;
  dischargeSummary?: string | null;
  patientName?: string | null;
  deptName?: string | null;
  doctorName?: string | null;
  bedNo?: string | null;
  wardName?: string | null;
}

/** 住院医嘱 */
export interface InpatientOrder {
  id: number;
  orderNo: string;
  admissionId: number;
  patientId: number;
  orderType: OrderType;
  category: OrderCategory;
  content: string;
  usage?: string | null;
  dosage?: string | null;
  frequency?: string | null;
  days?: number | null;
  doctorId: number;
  startTime: string;
  stopTime?: string | null;
  stoppedBy?: number | null;
  stopReason?: string | null;
  cancelReason?: string | null;
  status: OrderStatus;
  patientName?: string | null;
  doctorName?: string | null;
  deptName?: string | null;
  checkedBy?: number | null;
  checkedTime?: string | null;
  checkedByName?: string | null;
  executedBy?: number | null;
  executedTime?: string | null;
  executedByName?: string | null;
  executedQuantity?: number | null;
}

/** 护理记录 */
export interface NursingRecord {
  id: number;
  admissionId: number;
  patientId: number;
  recordTime: string;
  nurseId: number;
  temperature?: number | null;
  pulse?: number | null;
  respiration?: number | null;
  systolic?: number | null;
  diastolic?: number | null;
  spo2?: number | null;
  painScore?: number | null;
  consciousness?: string | null;
  nursingMeasures?: string | null;
  notes?: string | null;
  patientName?: string | null;
  nurseName?: string | null;
}

// ---------- Phase 5: 急诊管理 ----------

export type TriageLevel = 'I' | 'II' | 'III' | 'IV' | 'V';
export type GreenChannel = 'NONE' | 'CHEST_PAIN' | 'STROKE' | 'TRAUMA';
export type EmergencyVisitStatus = 'WAITING' | 'IN_TREATMENT' | 'RESCUING' | 'OBSERVING' | 'COMPLETED';
export type VisitOutcome = 'HOME' | 'OBSERVATION' | 'ADMISSION' | 'TRANSFER' | 'DEATH';
export type RescueStatus = 'ONGOING' | 'COMPLETED' | 'TERMINATED';
export type ObservationStatus = 'OBSERVING' | 'DISCHARGED' | 'ADMITTED';

/** 急诊分诊记录 */
export interface EmergencyTriage {
  id: number;
  triageNo: string;
  patientId: number;
  nurseId: number;
  chiefComplaint: string;
  temperature?: number | null;
  pulse?: number | null;
  respiration?: number | null;
  systolic?: number | null;
  diastolic?: number | null;
  spo2?: number | null;
  consciousness?: string | null;
  triageLevel: TriageLevel;
  greenChannel: GreenChannel;
  score: number;
  rationale?: string | null;
  triageTime: string;
  patientName?: string | null;
  nurseName?: string | null;
  visitId?: number | null;
}

/** 急诊就诊记录 */
export interface EmergencyVisit {
  id: number;
  visitNo: string;
  triageId: number;
  patientId: number;
  doctorId?: number | null;
  triageLevel: string;
  status: EmergencyVisitStatus;
  chiefComplaint?: string | null;
  presentIllness?: string | null;
  pastHistory?: string | null;
  physicalExam?: string | null;
  diagnosis?: string | null;
  treatmentPlan?: string | null;
  outcome?: VisitOutcome | null;
  visitTime: string;
  doctorTime?: string | null;
  endTime?: string | null;
  patientName?: string | null;
  doctorName?: string | null;
}

/** 急诊抢救记录 */
export interface EmergencyRescue {
  id: number;
  rescueNo: string;
  visitId: number;
  patientId: number;
  leadDoctor?: string | null;
  anesthesiologist?: string | null;
  nurses?: string | null;
  rescueDiagnosis?: string | null;
  rescueProcess?: string | null;
  medications?: string | null;
  startTime: string;
  endTime?: string | null;
  duration?: number | null;
  status: RescueStatus;
  outcome?: string | null;
  patientName?: string | null;
  // ---- 绿色通道 ----
  greenChannel?: string; // CHEST_PAIN / STROKE / TRAUMA / NONE
  channelActivated?: string | null;
  // 胸痛中心时间节点
  ecgTime?: string | null;
  troponinTime?: string | null;
  thrombolysisTime?: string | null;
  cathLabTime?: string | null;
  // 卒中中心时间节点
  ctTime?: string | null;
  rtpaTime?: string | null;
  thrombectomyTime?: string | null;
  // 自动计算（后端 @Transient）
  d2bMinutes?: number | null;
  dntMinutes?: number | null;
  channelOnTarget?: boolean | null;
}

/** 绿色通道抢救（监控面板） */
export interface ChannelRescue {
  id: number;
  rescueNo: string;
  patientName?: string | null;
  greenChannel: string;
  startTime: string;
  channelActivated?: string | null;
  ecgTime?: string | null;
  troponinTime?: string | null;
  thrombolysisTime?: string | null;
  cathLabTime?: string | null;
  ctTime?: string | null;
  rtpaTime?: string | null;
  thrombectomyTime?: string | null;
  d2bMinutes?: number | null;
  dntMinutes?: number | null;
  channelOnTarget?: boolean | null;
}

/** 急诊留观记录 */
export interface EmergencyObservation {
  id: number;
  obsNo: string;
  visitId: number;
  patientId: number;
  bedNo?: string | null;
  obsDiagnosis?: string | null;
  obsProgress?: string | null;
  admitTime: string;
  dischargeTime?: string | null;
  status: ObservationStatus;
  dischargeDestination?: string | null;
  patientName?: string | null;
}

// ---------- Phase 6: 手术麻醉管理 ----------

export type SurgeryStatus =
  | 'APPLIED'
  | 'SCHEDULED'
  | 'PRE_OP_READY'
  | 'IN_PROGRESS'
  | 'IN_PACU'
  | 'COMPLETED'
  | 'CANCELLED';

export type AnesthesiaType =
  | 'GENERAL'
  | 'LOCAL'
  | 'EPIDURAL'
  | 'SPINAL'
  | 'NERVE_BLOCK'
  | 'COMBINED'
  | 'SEDATION';

export type AsaStatus = 'I' | 'II' | 'III' | 'IV' | 'V' | 'VI';
export type RoomStatus = 'IDLE' | 'IN_USE' | 'CLEANING' | 'MAINTENANCE';
export type WoundClass = 'CLEAN' | 'CLEAN_CONTAMINATED' | 'CONTAMINATED' | 'DIRTY';

/** 手术室 */
export interface OperatingRoom {
  id: number;
  roomNo: string;
  roomName: string;
  deptId?: number | null;
  deptName?: string | null;
  laminarFlow?: string | null;
  status: RoomStatus;
  currentSurgeryId?: number | null;
  createdAt: string;
}

/** 手术申请单（含术前评估） */
export interface SurgeryApply {
  id: number;
  applyNo: string;
  patientId: number;
  patientName?: string | null;
  age?: number | null;
  gender?: number | null;
  deptId: number;
  deptName: string;
  doctorId: number;
  doctorName: string;
  preOpDiagnosis: string;
  proposedProcedure: string;
  surgerySite?: string | null;
  patientPosition?: string | null;
  urgency: number;
  expectedDate?: string | null;
  proposedAnesthesia?: string | null;
  status: SurgeryStatus;
  note?: string | null;
  applyTime: string;
  anesthesiologistId?: number | null;
  anesthesiologistName?: string | null;
  asaStatus?: AsaStatus | null;
  assessmentTime?: string | null;
  pastHistory?: string | null;
  allergy?: string | null;
  airway?: string | null;
  labSummary?: string | null;
  anesthesiaPlan?: string | null;
  surgeryId?: number | null;
}

/** 手术记录（排程+术中/术后） */
export interface Surgery {
  id: number;
  surgeryNo: string;
  applyId: number;
  patientId: number;
  patientName?: string | null;
  age?: number | null;
  gender?: number | null;
  deptId: number;
  deptName: string;
  surgeonId: number;
  surgeonName: string;
  assistantId?: number | null;
  assistantName?: string | null;
  anesthesiologistId?: number | null;
  anesthesiologistName?: string | null;
  scrubNurseId?: number | null;
  scrubNurseName?: string | null;
  circulatingNurseId?: number | null;
  circulatingNurseName?: string | null;
  roomId: number;
  roomNo: string;
  scheduledStart?: string | null;
  actualStart?: string | null;
  actualEnd?: string | null;
  procedureName: string;
  anesthesiaType?: AnesthesiaType | null;
  asaStatus?: AsaStatus | null;
  woundClass?: WoundClass | null;
  preOpDiagnosis: string;
  postOpDiagnosis?: string | null;
  procedureDetail?: string | null;
  findings?: string | null;
  bloodLoss?: number | null;
  bloodTransfusion?: number | null;
  urineOutput?: number | null;
  specimen?: string | null;
  status: SurgeryStatus;
  cancelReason?: string | null;
  createdAt: string;
  // 三方安全核查
  surgeonChecked?: boolean;
  surgeonCheckTime?: string | null;
  surgeonCheckBy?: string | null;
  anesthesiologistChecked?: boolean;
  anesthesiologistCheckTime?: string | null;
  anesthesiologistCheckBy?: string | null;
  nurseChecked?: boolean;
  nurseCheckTime?: string | null;
  nurseCheckBy?: string | null;
  safetyCheckDone?: boolean;
  safetyCheckTime?: string | null;
}

/** 麻醉记录 */
export interface AnesthesiaRecord {
  id: number;
  surgeryId: number;
  patientId: number;
  patientName?: string | null;
  procedureName?: string | null;
  anesthesiologistId?: number | null;
  anesthesiologistName?: string | null;
  anesthesiaStart?: string | null;
  anesthesiaEnd?: string | null;
  induction?: string | null;
  maintenance?: string | null;
  medication?: string | null;
  events?: string | null;
  vitalSigns?: string | null;
  infusionVolume?: number | null;
  complication?: string | null;
  postOpAssessment?: string | null;
  createdAt: string;
}

// ---------- Phase 7: 药库管理 ----------

export type StockMovementType =
  | 'PURCHASE_IN'
  | 'REQUISITION_OUT'
  | 'STOCK_TAKE_PROFIT'
  | 'STOCK_TAKE_LOSS'
  | 'RETURN';

export type RequisitionStatus = 'REQUESTED' | 'APPROVED' | 'ISSUED' | 'REJECTED';

/** 药品批次库存 */
export interface DrugStock {
  id: number;
  stockNo: string;
  drugId: number;
  drugCode: string;
  drugName: string;
  spec?: string | null;
  unit?: string | null;
  batchNo: string;
  productionDate?: string | null;
  expiryDate: string;
  quantity: number;
  purchasePrice?: number | null;
  retailPrice?: number | null;
  supplier?: string | null;
  warehouse: string;
  location?: string | null;
  createdAt: string;
  nearExpiry?: boolean;
  expired?: boolean;
}

/** 库存流水 */
export interface StockMovement {
  id: number;
  movementNo: string;
  drugId: number;
  drugCode: string;
  drugName: string;
  batchNo?: string | null;
  type: StockMovementType;
  quantity: number;
  unitPrice?: number | null;
  amount?: number | null;
  operatorId?: number | null;
  operatorName?: string | null;
  counterparty?: string | null;
  requisitionId?: number | null;
  movementTime: string;
  note?: string | null;
  createdAt: string;
}

/** 请领明细 */
export interface DrugRequisitionItem {
  id: number;
  requisitionId: number;
  drugId: number;
  drugCode: string;
  drugName: string;
  spec?: string | null;
  unit?: string | null;
  quantity: number;
  approvedQuantity?: number | null;
  issuedQuantity?: number | null;
  batchNo?: string | null;
}

/** 药房请领单 */
export interface DrugRequisition {
  id: number;
  requisitionNo: string;
  requestDeptId?: number | null;
  requestDeptName?: string | null;
  applicantId?: number | null;
  applicantName?: string | null;
  status: RequisitionStatus;
  applyTime: string;
  auditTime?: string | null;
  auditorName?: string | null;
  issueTime?: string | null;
  note?: string | null;
  createdAt: string;
  items?: DrugRequisitionItem[];
}
