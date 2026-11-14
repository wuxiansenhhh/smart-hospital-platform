import { api } from './client';

/**
 * 物资耗材 SPD API。
 */

export interface Supply {
  id: number;
  code: string;
  name: string;
  category?: string;
  spec?: string;
  unit?: string;
  price?: number;
  manufacturer?: string;
  supplier?: string;
  location?: string;
  minStock?: number;
  status?: number;
}

export interface SupplyInventory {
  id: number;
  supplyId: number;
  supplyName?: string;
  batchNo?: string;
  expiryDate?: string;
  quantity: number;
  totalIn?: number;
  inboundNo?: string;
}

export interface SupplyRequisitionItem {
  id?: number;
  supplyId: number;
  supplyName?: string;
  supplySpec?: string;
  unit?: string;
  quantity: number;
  unitPrice?: number;
  amount?: number;
}

export interface SupplyRequisition {
  id: number;
  reqNo: string;
  deptId?: number;
  deptName?: string;
  applicantId?: number;
  applicantName?: string;
  purpose?: string;
  note?: string;
  amount?: number;
  status: string;
  items: SupplyRequisitionItem[];
  createdAt?: string;
}

export const listSupplies = () => api.get<Supply[]>('/supply');
export const getSupply = (id: number) => api.get<Supply>(`/supply/${id}`);
export const saveSupply = (data: Partial<Supply>) => api.post<Supply>('/supply', data);

/** 入库 */
export const inboundSupply = (data: {
  supplyId: number;
  batchNo?: string;
  quantity: number;
  inboundNo?: string;
  expiryDate?: string;
}) => api.post<SupplyInventory>('/supply/inbound', data);

/** 批次库存 */
export const listInventory = (supplyId?: number) =>
  api.get<SupplyInventory[]>('/supply/inventory', { params: { supplyId } });

/** 某耗材总库存 */
export const totalStock = (supplyId: number) =>
  api.get<number>(`/supply/stock/${supplyId}`);

/** 库存预警 */
export const lowStock = () => api.get<Supply[]>('/supply/low-stock');

// ---------- 申领 ----------

export const createRequisition = (data: {
  deptId?: number;
  deptName?: string;
  applicantName?: string;
  purpose?: string;
  note?: string;
  items: { supplyId: number; quantity: number }[];
}) => api.post<SupplyRequisition>('/supply/requisition', data);

export const listRequisitions = () => api.get<SupplyRequisition[]>('/supply/requisition');
export const approveRequisition = (id: number) =>
  api.post<SupplyRequisition>(`/supply/requisition/${id}/approve`);
export const rejectRequisition = (id: number, reason?: string) => {
  const url = reason ? `/supply/requisition/${id}/reject?reason=${encodeURIComponent(reason)}` : `/supply/requisition/${id}/reject`;
  return api.post<SupplyRequisition>(url);
};
export const issueRequisition = (id: number) =>
  api.post<SupplyRequisition>(`/supply/requisition/${id}/issue`);
