import type { Appointment, Department, Doctor, MedicalRecord, Schedule, Visit } from './types';

/**
 * 演示数据：当后端未启动或调用失败时，前端回退到此数据，保证页面可演示。
 */

export const mockDepartments: Department[] = [
  { id: 1, code: 'IN', name: '内科', category: '内科', location: '门诊楼2楼', intro: '心血管、呼吸、消化等内科疾病诊疗', status: 1 },
  { id: 2, code: 'SU', name: '外科', category: '外科', location: '门诊楼3楼', intro: '普外、骨科、神经外科等手术诊疗', status: 1 },
  { id: 3, code: 'PED', name: '儿科', category: '内科', location: '门诊楼4楼', intro: '儿童常见疾病诊疗', status: 1 },
  { id: 4, code: 'CAR', name: '心血管内科', category: '内科', location: '门诊楼2楼', intro: '高血压、冠心病、心力衰竭诊疗', status: 1 },
];

export const mockDoctors: Doctor[] = [
  { id: 1, deptId: 1, name: '张伟', title: '主任医师', gender: 1, intro: '擅长心血管疾病诊治，从医30年', status: 1 },
  { id: 2, deptId: 1, name: '李娜', title: '副主任医师', gender: 2, intro: '消化内科专家，内镜操作熟练', status: 1 },
  { id: 3, deptId: 2, name: '王强', title: '主任医师', gender: 1, intro: '普外科专家，擅长微创手术', status: 1 },
  { id: 4, deptId: 3, name: '赵敏', title: '主治医师', gender: 2, intro: '儿童呼吸道疾病诊疗', status: 1 },
  { id: 5, deptId: 4, name: '陈建国', title: '主任医师', gender: 1, intro: '心血管介入治疗专家', status: 1 },
];

function next7Dates(): string[] {
  const out: string[] = [];
  const base = new Date();
  for (let i = 0; i < 7; i++) {
    const d = new Date(base);
    d.setDate(base.getDate() + i);
    out.push(d.toISOString().slice(0, 10));
  }
  return out;
}

const dates = next7Dates();

function mkSchedule(
  id: number,
  doctorId: number,
  deptId: number,
  date: string,
  slot: 'MORNING' | 'AFTERNOON',
  total: number,
  booked: number,
  fee: number,
): Schedule {
  return {
    id,
    doctorId,
    deptId,
    visitDate: date,
    timeSlot: slot,
    totalQuota: total,
    bookedCount: booked,
    available: total - booked,
    fee,
    status: 1,
  };
}

export const mockSchedules: Schedule[] = mockDoctors.flatMap((doc) =>
  dates.flatMap((date, di) => [
    mkSchedule(doc.id * 100 + di * 2 + 1, doc.id, doc.deptId, date, 'MORNING', 20, (doc.id * 17 + di * 3) % 10, 50),
    mkSchedule(doc.id * 100 + di * 2 + 2, doc.id, doc.deptId, date, 'AFTERNOON', 15, (doc.id * 13 + di * 5) % 6, 50),
  ]),
);

export const mockAppointments: Appointment[] = [
  {
    id: 1,
    appointmentNo: 'A202608270001001',
    patientId: 1,
    patientName: '张三',
    scheduleId: 1,
    doctorId: 1,
    doctorName: '张伟',
    deptId: 1,
    deptName: '内科',
    visitDate: dates[0],
    timeSlot: 'MORNING',
    seqNo: 1,
    status: 'BOOKED',
    fee: 50,
    payStatus: 'UNPAID',
    createdAt: '2026-08-27T08:00:00',
  },
];

export const mockVisits: Visit[] = [
  {
    id: 1,
    visitNo: 'V20260820101500001',
    appointmentId: 1,
    patientId: 1,
    patientName: '张三',
    doctorId: 1,
    doctorName: '张伟',
    deptId: 1,
    deptName: '内科',
    visitType: 'OUTPATIENT',
    status: 'COMPLETED',
    startedAt: '2026-08-20T10:15:00',
    endedAt: '2026-08-20T10:35:00',
    createdAt: '2026-08-20T10:15:00',
  },
];

export const mockEmrRecords: MedicalRecord[] = [
  {
    id: 1,
    recordNo: 'MR20260820103500123',
    visitId: 1,
    patientId: 1,
    patientName: '张三',
    doctorId: 1,
    doctorName: '张伟',
    deptName: '内科',
    chiefComplaint: '咽痛、咳嗽3天，伴低热',
    presentIllness: '患者3天前受凉后出现咽痛、干咳，伴低热，体温最高37.8℃，自服感冒药效果欠佳。',
    pastHistory: '既往体健，否认高血压、糖尿病等慢性病史。',
    physicalExam: '咽部充血，扁桃体不大，双肺呼吸音清，未闻及干湿性啰音。',
    diagnosis: '急性上呼吸道感染 (J00.x)',
    plan: '对症治疗，多饮水休息；如症状加重及时复诊。',
    aiQcScore: 85,
    aiIssues: [],
    createdAt: '2026-08-20T10:35:00',
  },
];

/**
 * 调用失败时回退到演示数据，返回是否为实时数据。
 */
export async function withFallback<T>(
  p: Promise<T>,
  fallback: T,
): Promise<{ data: T; live: boolean }> {
  try {
    const data = await p;
    return { data, live: true };
  } catch {
    return { data: fallback, live: false };
  }
}
