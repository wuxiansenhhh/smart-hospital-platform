// 预警滚动条（红/橙/黄三级）
import { AlertOutlined } from '@ant-design/icons';
import { Tag } from 'antd';
import type { TwinAlert } from '../../api/twin';

interface Props {
  alerts: TwinAlert[];
  onSelectRoom: (roomId: string) => void;
}

const LEVEL_COLOR: Record<string, string> = {
  red: '#cf1322',
  orange: '#fa8c16',
  yellow: '#fadb14',
};

const LEVEL_TEXT: Record<string, string> = {
  red: '一级',
  orange: '二级',
  yellow: '三级',
};

export default function AlertBar({ alerts, onSelectRoom }: Props) {
  if (alerts.length === 0) {
    return (
      <div style={{ padding: '4px 0', fontSize: 12, color: '#999' }}>
        <AlertOutlined style={{ color: '#52c41a', marginRight: 6 }} />
        当前无预警
      </div>
    );
  }

  return (
    <div style={{ display: 'flex', gap: 8, overflowX: 'auto', padding: '2px 0', whiteSpace: 'nowrap' }}>
      {alerts.map((a, i) => (
        <Tag
          key={i}
          color={LEVEL_COLOR[a.level]}
          style={{ cursor: 'pointer', marginRight: 0 }}
          onClick={() => a.targetRoomId && onSelectRoom(a.targetRoomId)}
        >
          {LEVEL_TEXT[a.level]}预警 · {a.message}
        </Tag>
      ))}
    </div>
  );
}
