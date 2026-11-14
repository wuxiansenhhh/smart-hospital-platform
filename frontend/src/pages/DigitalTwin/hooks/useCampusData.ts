// 数字孪生园区级数据 Hook：并行加载运营指标/设备/事件/患者空间位置（10s 轮询）
import { useCallback, useEffect, useRef, useState } from 'react';
import {
  getTwinEquipment,
  getTwinEvents,
  getTwinMetrics,
  getTwinPatients,
} from '../../../api/twin';
import type { TwinEquipment, TwinEvent, TwinMetrics, TwinPatient } from '../../../api/twin';

const POLL_INTERVAL = 10000;

export function useCampusData() {
  const [equipment, setEquipment] = useState<TwinEquipment[]>([]);
  const [events, setEvents] = useState<TwinEvent[]>([]);
  const [metrics, setMetrics] = useState<TwinMetrics | null>(null);
  const [patients, setPatients] = useState<TwinPatient[]>([]);
  const [loading, setLoading] = useState(true);
  const timerRef = useRef<number | null>(null);

  const refresh = useCallback(async () => {
    try {
      const [eq, ev, mt, pt] = await Promise.all([
        getTwinEquipment(),
        getTwinEvents(),
        getTwinMetrics(),
        getTwinPatients(),
      ]);
      setEquipment(eq ?? []);
      setEvents(ev ?? []);
      setMetrics(mt ?? null);
      setPatients(pt ?? []);
    } catch {
      // 数据加载失败保持现状，不打断渲染
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    refresh();
    timerRef.current = window.setInterval(refresh, POLL_INTERVAL);
    return () => {
      if (timerRef.current) window.clearInterval(timerRef.current);
    };
  }, [refresh]);

  return { equipment, events, metrics, patients, loading, refresh };
}
