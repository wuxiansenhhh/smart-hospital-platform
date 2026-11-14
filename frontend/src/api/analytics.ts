import { api } from './client';
import type { AnalyticsOverview } from './types';

/**
 * 运营分析 API（ADMIN）：14 天趋势 / 科室运营 / 简化 DRG。
 */

export const getAnalyticsOverview = () => api.get<AnalyticsOverview>('/analytics/overview');
