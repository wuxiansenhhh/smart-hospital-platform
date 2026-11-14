// 楼层切换按钮（数据驱动：根据建筑楼层数生成；当前仅 1F 有房间数据，其余置灰预留）
import { Button, Space, Tooltip } from 'antd';

interface Props {
  activeFloor: number;
  totalFloors: number;
  onSelect: (floor: number) => void;
}

export default function FloorSwitch({ activeFloor, totalFloors, onSelect }: Props) {
  const floors = Array.from({ length: totalFloors }, (_, i) => i + 1);

  return (
    <Space direction="vertical" size={8}>
      {floors.map((f) => {
        const enabled = f === 1; // 当前仅 1F 有房间数据
        return (
          <Tooltip key={f} title={enabled ? '1F 门诊+急诊' : `${f}F 建设中`}>
            <Button
              type={activeFloor === f ? 'primary' : 'default'}
              shape="circle"
              size="middle"
              disabled={!enabled}
              style={{ fontWeight: 700, opacity: enabled ? 1 : 0.45 }}
              onClick={() => enabled && onSelect(f)}
            >
              {f}F
            </Button>
          </Tooltip>
        );
      })}
    </Space>
  );
}
