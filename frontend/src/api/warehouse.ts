import { api } from './client';
import type {
  Drug,
  DrugRequisition,
  DrugStock,
  StockMovement,
} from './types';

/**
 * 药库管理 API（Phase 7）：采购入库 / 批次库存 / 效期预警 / 库存流水 /
 * 药房请领（申请-审核-出库）/ 盘点 / 药品目录。
 */

/** 采购入库（按批次） */
export const purchaseIn = (data: {
  drugId: number;
  batchNo: string;
  productionDate?: string; // yyyy-MM-dd
  expiryDate: string; // yyyy-MM-dd
  quantity: number;
  purchasePrice?: number;
  retailPrice?: number;
  supplier?: string;
  location?: string;
  note?: string;
}) => api.post<DrugStock>('/warehouse/purchase-in', data);

/** 库存列表（含近效期/过期标记） */
export const listStock = () => api.get<DrugStock[]>('/warehouse/stock');

/** 近效期预警（180 天内） */
export const listNearExpiry = () =>
  api.get<DrugStock[]>('/warehouse/stock/near-expiry');

/** 库存流水 */
export const listMovements = () => api.get<StockMovement[]>('/warehouse/movements');

/** 按药品查流水 */
export const listMovementsByDrug = (drugId: number) =>
  api.get<StockMovement[]>(`/warehouse/movements/drug/${drugId}`);

// ---------- 药房请领 ----------

/** 请领明细（请求/审核复用） */
export interface RequisitionItemInput {
  itemId?: number;
  drugId: number;
  drugCode?: string;
  drugName?: string;
  spec?: string | null;
  unit?: string | null;
  quantity: number;
  approvedQuantity?: number;
}

/** 药房请领申请 */
export const createRequisition = (data: {
  requestDeptId?: number;
  requestDeptName?: string;
  applicantName?: string;
  items: RequisitionItemInput[];
  note?: string;
}) => api.post<DrugRequisition>('/warehouse/requisition', data);

/** 请领单列表 */
export const listRequisitions = () =>
  api.get<DrugRequisition[]>('/warehouse/requisitions');

/** 请领单详情（含明细） */
export const getRequisition = (id: number) =>
  api.get<DrugRequisition>(`/warehouse/requisition/${id}`);

/** 审核请领单（approved=true 通过 / false 驳回） */
export const approveRequisition = (data: {
  requisitionId: number;
  items: RequisitionItemInput[];
  auditorName?: string;
  approved: boolean;
}) => api.post<DrugRequisition>('/warehouse/requisition/approve', data);

/** 出库（FIFO 扣减批次库存，增加药房库存） */
export const issueRequisition = (id: number) =>
  api.post<DrugRequisition>(`/warehouse/requisition/${id}/issue`);

// ---------- 盘点 ----------

/** 盘点（实盘对比账面，自动盘盈/盘亏） */
export const stockTake = (data: {
  stockId: number;
  actualQuantity: number;
  note?: string;
}) => api.post<StockMovement>('/warehouse/stock-take', data);

// ---------- 药品目录 ----------

/** 药品目录（供入库/请领选药） */
export const listWarehouseDrugs = () => api.get<Drug[]>('/warehouse/drugs');
