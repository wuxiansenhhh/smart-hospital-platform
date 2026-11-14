// 数字孪生运营数据轮询 Hook（10s 自动刷新）
import { useCallback, useEffect, useRef, useState } from 'react';
import { getTwinOverview } from '../../../api/twin';
import type { TwinOverview } from '../../../api/twin';

const POLL_INTERVAL = 10000;

export function useTwinData() {
  const [data, setData] = useState<TwinOverview | null>(null);
  const [loading, setLoading] = useState(true);
  const timerRef = useRef<number | null>(null);

  const refresh = useCallback(async () => {
    try {
      const d = await getTwinOverview();
      setData(d);
    } catch {
      // 数据为空/失败时保持现状，不打断渲染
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

  return { data, loading, refresh };
}
