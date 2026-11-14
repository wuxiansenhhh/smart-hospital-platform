// 房间详情弹窗
import { Descriptions, Empty, Modal, Space, Table, Tag } from 'antd';
import { bedStatusColor, bedStatusLabel, beds } from './data/floor1Beds';
import { roomTypeLabels } from './data/floor1Rooms';
import type { BedDef, BedStatus, RoomDef } from './types';

interface Props {
  room: RoomDef | null;
  onClose: () => void;
}

export default function RoomDetailModal({ room, onClose }: Props) {
  if (!room) return null;
  const roomBeds = beds.filter((b) => b.roomId === room.id);

  const columns = [
    { title: '床位号', dataIndex: 'id', width: 110 },
    {
      title: '状态',
      dataIndex: 'status',
      width: 90,
      render: (s: BedStatus) => <Tag color={bedStatusColor[s]}>{bedStatusLabel[s] || s}</Tag>,
    },
    {
      title: '患者',
      dataIndex: 'patient',
      render: (v: string | null) => v || '—',
    },
    {
      title: '诊断',
      dataIndex: 'diagnosis',
      render: (v: string | null) => v || '—',
    },
  ];

  return (
    <Modal
      open={!!room}
      title={
        <Space>
          <span>{room.name}</span>
          <Tag color="blue">{roomTypeLabels[room.type]}</Tag>
        </Space>
      }
      onCancel={onClose}
      footer={null}
      width={560}
    >
      <Descriptions column={2} size="small" bordered style={{ marginBottom: 16 }}>
        <Descriptions.Item label="房间编号">{room.id}</Descriptions.Item>
        <Descriptions.Item label="类型">{roomTypeLabels[room.type]}</Descriptions.Item>
        <Descriptions.Item label="尺寸">
          {room.w}m × {room.d}m
        </Descriptions.Item>
        <Descriptions.Item label="楼层">1F</Descriptions.Item>
      </Descriptions>

      <div style={{ fontWeight: 600, marginBottom: 8 }}>床位列表（{roomBeds.length} 张）</div>
      {roomBeds.length === 0 ? (
        <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="无床位" />
      ) : (
        <Table<BedDef> rowKey="id" size="small" columns={columns} dataSource={roomBeds} pagination={false} />
      )}
    </Modal>
  );
}
