// 左侧房间列表：搜索 + 按区域分组 + 点击定位
import { SearchOutlined } from '@ant-design/icons';
import { Input, Tag, Typography } from 'antd';
import { useMemo, useState } from 'react';
import { rooms, roomsByArea, roomTypeLabels } from './data/floor1Rooms';
import type { RoomDef } from './types';

const { Text } = Typography;

interface Props {
  selectedRoomId: string | null;
  onSelectRoom: (roomId: string) => void;
}

export default function RoomList({ selectedRoomId, onSelectRoom }: Props) {
  const [searchText, setSearchText] = useState('');

  // 按搜索词过滤后的区域分组
  const filteredAreas = useMemo(() => {
    const kw = searchText.trim();
    const result: { area: string; rooms: RoomDef[] }[] = [];
    Object.entries(roomsByArea).forEach(([area, areaRooms]) => {
      const matched = kw ? areaRooms.filter((r) => r.name.includes(kw)) : areaRooms;
      if (matched.length > 0) result.push({ area, rooms: matched });
    });
    return result;
  }, [searchText]);

  const totalMatched = filteredAreas.reduce((sum, a) => sum + a.rooms.length, 0);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', height: '100%' }}>
      <Input
        placeholder="搜索房间..."
        prefix={<SearchOutlined />}
        value={searchText}
        onChange={(e) => setSearchText(e.target.value)}
        allowClear
        style={{ marginBottom: 12 }}
      />

      <div style={{ flex: 1, overflowY: 'auto' }}>
        {filteredAreas.map(({ area, rooms: areaRooms }) => (
          <div key={area} style={{ marginBottom: 12 }}>
            <Text type="secondary" style={{ fontSize: 12, paddingLeft: 4 }}>
              {area}
            </Text>
            {areaRooms.map((room) => {
              const active = selectedRoomId === room.id;
              return (
                <div
                  key={room.id}
                  onClick={() => onSelectRoom(room.id)}
                  style={{
                    cursor: 'pointer',
                    padding: '6px 12px',
                    marginTop: 2,
                    borderRadius: 6,
                    background: active ? '#e6f7ff' : 'transparent',
                    borderLeft: active ? '3px solid #1890ff' : '3px solid transparent',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                  }}
                >
                  <Text style={{ fontSize: 13 }}>{room.name}</Text>
                  <Tag color="blue" style={{ fontSize: 10, marginLeft: 8, marginRight: 0 }}>
                    {roomTypeLabels[room.type] || room.type}
                  </Tag>
                </div>
              );
            })}
          </div>
        ))}
      </div>

      <div style={{ marginTop: 8, fontSize: 12, color: '#999', textAlign: 'center', borderTop: '1px solid #f0f0f0', paddingTop: 8 }}>
        共 {totalMatched} / {rooms.length} 个房间
      </div>
    </div>
  );
}
