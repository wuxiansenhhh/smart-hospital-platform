import { api } from './client';
import type {
  ExamRequest,
  PacsImage,
  PacsReportTemplate,
} from './types';

// ========== 影像管理 ==========

/** 生成伪影像（模拟仪器上传） */
export function uploadImages(requestId: number, count = 4) {
  return api.post<PacsImage[]>(`/pacs/upload/${requestId}?count=${count}`);
}

/** 列出申请单所有影像 */
export function listImagesByRequest(requestId: number) {
  return api.get<PacsImage[]>(`/pacs/images/${requestId}`);
}

/** 列出待出报告的 PACS 申请 */
export function listUnreportedPacs() {
  return api.get<ExamRequest[]>('/pacs/unreported');
}

// ========== 报告模板 ==========

export function getReportTemplates() {
  return api.get<PacsReportTemplate[]>('/pacs/templates');
}

// ========== 结构化报告 ==========

export function saveStructuredReport(
  requestId: number,
  data: { findings: string; impression: string; techNote: string }
) {
  return api.put<ExamRequest>(`/pacs/report/${requestId}`, data);
}
