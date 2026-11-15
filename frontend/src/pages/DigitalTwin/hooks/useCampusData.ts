// 数字孪生园区级数据 Hook：并行加载运营指标/设备/事件/患者空间位置/留观床位（10s 轮询）
import { useCallback, useEffect, useRef, useState } from 'react';
import {
  getTwinEquipment,
  getTwinEvents,
  getTwinMetrics,
  getTwinObservationBeds,
  getTwinPatients,
} from '../../../api/twin';
import type {
  TwinEquipment,
  TwinEvent,
  TwinMetrics,
  TwinObservationBeds,
  TwinPatient,
} from '../../../api/twin';

const POLL_INTERVAL = 10000;

export function useCampusData() {
  const [equipment, setEquipment] = useState<TwinEquipment[]>([]);
  const [events, setEvents] = useState<TwinEvent[]>([]);
  const [metrics, setMetrics] = useState<TwinMetrics | null>(null);
  const [patients, setPatients] = useState<TwinPatient[]>([]);
  const [observationBeds, setObservationBeds] = useState<TwinObservationBeds | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const timerRef = useRef<number | null>(null);

  const refresh = useCallback(async () => {
    try {
      const [eq, ev, mt, pt, ob] = await Promise.all([
        getTwinEquipment(),
        getTwinEvents(),
        getTwinMetrics(),
        getTwinPatients(),
        getTwinObservationBeds(),
      ]);
      setEquipment(eq ?? []);
      setEvents(ev ?? []);
      setMetrics(mt ?? null);
      setPatients(pt ?? []);
      setObservationBeds(ob ?? null);
      setError(null);
    } catch (e) {
      // 保留上一次成功数据继续渲染，同时把错误暴露给调用方，避免静默吞掉接口异常
      setError(e instanceof Error ? e.message : '运营数据获取失败');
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

  return { equipment, events, metrics, patients, observationBeds, loading, error, refresh };
}
