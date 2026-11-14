// 园区级左侧面板：建筑列表 + 设备状态 + 患者空间位置
import { ApartmentOutlined, EnvironmentOutlined, ThunderboltOutlined } from '@ant-design/icons';
import { Tag, Typography } from 'antd';
import { buildings, buildingTypeLabel } from './data/buildings';
import type { TwinEquipment, TwinPatient } from '../../api/twin';

const { Text } = Typography;

const EQUIP_STATUS_COLOR: Record<string, string> = {
  IDLE: 'green',
  RUNNING: 'red',
  BUSY: 'orange',
  MAINTENANCE: 'gold',
  FAULT: 'red',
};

const PATIENT_CATEGORY_COLOR: Record<string, string> = {
  inpatient: 'purple',
  rescue: 'red',
  observation: 'orange',
  emergency: 'volcano',
};

interface Props {
  activeBuildingId: string | null;
  onSelectBuilding: (buildingId: string) => void;
  equipment: TwinEquipment[];
  patients: TwinPatient[];
}

export default function CampusPanel({ activeBuildingId, onSelectBuilding, equipment, patients }: Props) {
  return (
    <div style={{ overflowY: 'auto', height: '100%' }}>
      {/* 建筑列表 */}
      <div style={{ marginBottom: 16 }}>
        <Text type="secondary" style={{ fontSize: 12, paddingLeft: 4 }}>
          <ApartmentOutlined /> 园区建筑（点击下钻）
        </Text>
        {buildings.map((b) => {
          const active = activeBuildingId === b.id;
          return (
            <div
              key={b.id}
              onClick={() => onSelectBuilding(b.id)}
              style={{
                cursor: 'pointer',
                padding: '8px 12px',
                marginTop: 4,
                borderRadius: 6,
                background: active ? '#e6f7ff' : 'transparent',
                borderLeft: active ? '3px solid #1890ff' : '3px solid transparent',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
              }}
            >
              <Text style={{ fontSize: 13 }}>{b.shortName}</Text>
              <span style={{ fontSize: 11, color: '#999' }}>
                {b.floors}F · {buildingTypeLabel[b.type]}
              </span>
            </div>
          );
        })}
      </div>

      {/* 设备状态 */}
      <div style={{ marginBottom: 16 }}>
        <Text type="secondary" style={{ fontSize: 12, paddingLeft: 4 }}>
          <ThunderboltOutlined /> 设备状态
        </Text>
        {equipment.length === 0 && <Text style={{ fontSize: 12, color: '#bbb' }}>暂无设备数据</Text>}
        {equipment.map((eq) => (
          <div key={eq.id} style={{ padding: '4px 12px', display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
            <Text style={{ fontSize: 12 }}>{eq.id} {eq.name}</Text>
            <Tag color={EQUIP_STATUS_COLOR[eq.status] || 'default'} style={{ fontSize: 10, margin: 0 }}>
              {eq.statusLabel}
            </Tag>
          </div>
        ))}
      </div>

      {/* 患者空间位置 */}
      <div>
        <Text type="secondary" style={{ fontSize: 12, paddingLeft: 4 }}>
          <EnvironmentOutlined /> 患者位置（{patients.length}）
        </Text>
        {patients.length === 0 && <Text style={{ fontSize: 12, color: '#bbb' }}>暂无在院/急诊患者</Text>}
        {patients.slice(0, 30).map((p) => (
          <div key={p.patientId + p.category} style={{ padding: '4px 12px', display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
            <Text style={{ fontSize: 12 }}>{p.name}</Text>
            <span style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
              <Text style={{ fontSize: 11, color: '#888' }}>{p.location}</Text>
              <Tag color={PATIENT_CATEGORY_COLOR[p.category] || 'blue'} style={{ fontSize: 10, margin: 0 }}>
                {p.category === 'inpatient' ? '住院' : p.category === 'rescue' ? '抢救' : p.category === 'observation' ? '留观' : '急诊'}
              </Tag>
            </span>
          </div>
        ))}
      </div>
    </div>
  );
}
