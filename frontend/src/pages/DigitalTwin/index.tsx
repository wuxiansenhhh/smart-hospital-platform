// 数字孪生主页面（智慧医院 2.0）：园区级 ↔ 建筑楼层级 双视图
import { ArrowLeftOutlined, BankOutlined } from '@ant-design/icons';
import { Button, Descriptions, Segmented, Space, Tag, Typography, message } from 'antd';
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import AlertBar from './AlertBar';
import CampusPanel from './CampusPanel';
import GlbScene from './GlbScene';
import FloorSwitch from './FloorSwitch';
import KpiDashboard from './KpiDashboard';
import RoomDetailModal from './RoomDetailModal';
import RoomList from './RoomList';
import TrendPanel from './TrendPanel';
import { useCampusData } from './hooks/useCampusData';
import { useTwinData } from './hooks/useTwinData';
import { buildings } from './data/buildings';
import { rooms } from './data/floor1Rooms';
import { beds, bedStatusColor, bedStatusLabel } from './data/floor1Beds';
import { EXAM_ROOM_BINDINGS } from './data/twinMapping';
import { EXAM_STATUS_COLORS, FALLBACK_STATUS_COLOR } from './data/twinTheme';
import type { RoomDef } from './types';

const { Title } = Typography;

type ViewMode = 'campus' | 'floor';

export default function DigitalTwin() {
  const nav = useNavigate();
  const [viewMode, setViewMode] = useState<ViewMode>('campus');
  const [dayNight, setDayNight] = useState<'day' | 'night'>('day');
  const [activeBuildingId, setActiveBuildingId] = useState<string | null>(null);
  const [activeBuildingName, setActiveBuildingName] = useState('门诊楼');
  const [activeFloor, setActiveFloor] = useState(1);
  const [selectedRoom, setSelectedRoom] = useState<RoomDef | null>(null);
  const [selectedRoomId, setSelectedRoomId] = useState<string | null>(null);
  const [flyToBuilding, setFlyToBuilding] = useState<string | null>(null);
  const [selectedObject, setSelectedObject] = useState<Record<string, unknown> | null>(null);
  const [toast, contextHolder] = message.useMessage();

  const { data: twinData, loading } = useTwinData();
  const campusData = useCampusData();

  const activeBuilding = buildings.find((b) => b.id === activeBuildingId) ?? buildings[0];

  // 点击 3D 建筑 → 下钻到楼层视图
  const handleBuildingClick = (buildingId: string) => {
    const b = buildings.find((x) => x.id === buildingId);
    if (buildingId !== 'b-outpatient') { setActiveBuildingId(buildingId); toast.info(`${b?.name ?? '该建筑'}室内模型尚未接入`); return; }
    setActiveBuildingId(buildingId);
    setActiveBuildingName(b?.shortName ?? '门诊楼');
    setViewMode('floor');
  };

  // 点击左侧建筑列表 → 相机飞向该建筑（园区视图）
  const handleListClick = (buildingId: string) => {
    setActiveBuildingId(buildingId);
    setFlyToBuilding(buildingId);
  };

  // 点击 3D 房间 → 弹详情
  const handleRoomClick = (roomId: string) => {
    const room = rooms.find((r) => r.id === roomId);
    if (room) setSelectedRoom(room);
  };

  const handleRoomListClick = (roomId: string) => {
    setSelectedRoomId(roomId);
  };

  const metrics = campusData.metrics;

  return (
    <div style={{ height: '100vh', display: 'flex', flexDirection: 'column', background: '#f0f2f5', overflow: 'hidden' }}>
      {/* 顶部标题栏 + 视图切换 + 白天/夜晚 */}
      <div
        style={{
          height: 56,
          background: 'linear-gradient(135deg,#0f2b46 0%,#1677ff 100%)',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          padding: '0 20px',
          color: '#fff',
          gap: 16,
        }}
      >
        <Space>
          <BankOutlined style={{ fontSize: 20 }} />
          <Title level={4} style={{ color: '#fff', margin: 0 }}>
            {viewMode === 'campus' ? '智慧医院数字孪生 · 园区总览' : `${activeBuildingName} · 楼层视图`}
          </Title>
          <Tag color="cyan">数据驱动 · 多层级孪生</Tag>
        </Space>
        <Space size={12}>
          <Segmented
            value={viewMode}
            onChange={(v) => {
              setViewMode(v as ViewMode);
              if (v === 'campus') setActiveBuildingId(null);
            }}
            options={[
              { label: '园区视角', value: 'campus' },
              { label: '楼层视角', value: 'floor' },
            ]}
          />
          <Segmented
            value={dayNight}
            onChange={(v) => setDayNight(v as 'day' | 'night')}
            options={[
              { label: '☀ 白天', value: 'day' },
              { label: '🌙 夜间', value: 'night' },
            ]}
          />
          <Button size="small" ghost icon={<ArrowLeftOutlined />} onClick={() => nav('/')}>
            返回系统
          </Button>
        </Space>
      </div>

      {viewMode === 'campus' ? (
        <>
          {/* 园区 KPI 横条 */}
          <div style={{ padding: '12px 20px 8px', background: '#fff' }}>
            <Space size={24} wrap>
              <span style={{ fontSize: 13, color: '#555' }}>床位 <b>{metrics?.occupiedBeds ?? 0}</b>/<b>{metrics?.totalBeds ?? 0}</b>（{metrics?.bedOccupancy ?? 0}%）</span>
              <span style={{ fontSize: 13, color: '#555' }}>门诊 <b>{metrics?.todayOutpatient ?? 0}</b></span>
              <span style={{ fontSize: 13, color: '#555' }}>候诊 <b style={{ color: (metrics?.waiting ?? 0) > 15 ? '#fa8c16' : '#555' }}>{metrics?.waiting ?? 0}</b></span>
              <span style={{ fontSize: 13, color: '#555' }}>急诊 <b>{metrics?.emergencyCount ?? 0}</b></span>
              <span style={{ fontSize: 13, color: '#555' }}>抢救 <b style={{ color: '#cf1322' }}>{metrics?.rescuing ?? 0}</b></span>
              <span style={{ fontSize: 13, color: '#555' }}>在院 <b>{metrics?.inHospital ?? 0}</b></span>
              <span style={{ fontSize: 13, color: '#555' }}>手术中 <b>{metrics?.inProgressSurgeries ?? 0}</b></span>
              <span style={{ fontSize: 13, color: '#555' }}>检查 <b>{metrics?.todayExams ?? 0}</b></span>
              <span style={{ fontSize: 13, color: '#555' }}>危急值 <b style={{ color: (metrics?.criticalPending ?? 0) > 0 ? '#cf1322' : '#555' }}>{metrics?.criticalPending ?? 0}</b></span>
              <span style={{ fontSize: 13, color: '#555' }}>今日收入 <b>¥{Number(metrics?.todayIncome ?? 0).toFixed(0)}</b></span>
            </Space>
          </div>

          {/* 主体：左侧面板 + 园区 3D */}
          <div style={{ flex: 1, display: 'flex', minHeight: 0 }}>
            <div
              style={{
                width: 280,
                background: '#fff',
                padding: '12px',
                borderRight: '1px solid #f0f0f0',
                display: 'flex',
                flexDirection: 'column',
                minHeight: 0,
              }}
            >
              <CampusPanel
                activeBuildingId={activeBuildingId}
                onSelectBuilding={handleListClick}
                equipment={campusData.equipment}
                patients={campusData.patients}
              />
            </div>

            <div style={{ flex: 1, position: 'relative', minWidth: 0 }}>
              <GlbScene src="/models/campus/hospital-campus.glb" kind="campus" onSelect={(data) => {
                if (!data) { setSelectedObject(null); return; }
                const id = String(data.buildingId ?? '');
                if (id) handleBuildingClick(id);
              }} />
              {/* 图例 */}
              <div
                style={{
                  position: 'absolute',
                  bottom: 16,
                  left: 16,
                  background: 'rgba(255,255,255,0.92)',
                  borderRadius: 8,
                  padding: '8px 12px',
                  fontSize: 12,
                  color: '#555',
                  boxShadow: '0 2px 8px rgba(0,0,0,0.12)',
                }}
              >
                <div>图例：<span style={{ color: '#9C27B0' }}>● 住院</span> <span style={{ color: '#FF4D4F' }}>● 抢救</span> <span style={{ color: '#FF9800' }}>● 留观</span> <span style={{ color: '#FF7043' }}>● 急诊</span></div>
                <div style={{ marginTop: 4 }}>点击建筑下钻楼层 · 滚轮缩放 · 拖拽旋转</div>
              </div>
            </div>
          </div>
        </>
      ) : (
        <>
          {/* KPI 看板（数据驱动，10s 刷新） */}
          <div style={{ padding: '12px 20px 8px', background: '#fff' }}>
            <KpiDashboard kpi={loading ? null : twinData?.kpi ?? null} />
          </div>

          {/* 预警滚动条 */}
          <div style={{ padding: '0 20px 8px', background: '#fff', borderBottom: '1px solid #f0f0f0' }}>
            <AlertBar alerts={twinData?.alerts ?? []} onSelectRoom={handleRoomListClick} />
          </div>

          {/* 主体：左侧列表 + 楼层 3D */}
          <div style={{ flex: 1, display: 'flex', minHeight: 0 }}>
            <div
              style={{
                width: 280,
                background: '#fff',
                padding: '12px',
                borderRight: '1px solid #f0f0f0',
                display: 'flex',
                flexDirection: 'column',
                minHeight: 0,
              }}
            >
              <RoomList selectedRoomId={selectedRoomId} onSelectRoom={handleRoomListClick} />
            </div>

            <div style={{ flex: 1, position: 'relative', minWidth: 0 }}>
              <div style={{ position: 'absolute', top: 12, right: 12, zIndex: 10 }}>
                <FloorSwitch activeFloor={activeFloor} totalFloors={activeBuilding.floors} onSelect={setActiveFloor} />
              </div>
              <GlbScene src="/models/clinical-floor-1f/clinical-floor-1f.glb" kind="floor" onSelect={(data) => {
                setSelectedObject(data);
                if (!data) { setSelectedRoom(null); return; }
                const id = String(data.bedId ?? data.equipmentId ?? data.objectId ?? data.targetObjectId ?? data.roomId ?? '');
                const bedId = id.match(/BED-(B\d+-\d+)/i)?.[1]?.toLowerCase() ?? (id.startsWith('b') ? id : '');
                if (bedId && beds.some((bed) => bed.id === bedId)) { setSelectedRoom(null); return; }
                const roomId = String(data.roomId ?? id.match(/ROOM-F1-R\d+/i)?.[0]?.replace('ROOM-', '').toLowerCase() ?? '');
                if (roomId && rooms.some((room) => room.id === roomId)) handleRoomClick(roomId);
              }} />
              <Tag color="orange" style={{ position: 'absolute', top: 12, left: 12, zIndex: 5 }}>聚合医疗演示楼层 · 推导设备摆位</Tag>
              {selectedObject && <div style={{ position: 'absolute', right: 12, bottom: 12, zIndex: 5, width: 300, background: 'rgba(255,255,255,.96)', padding: 14, borderRadius: 8, boxShadow: '0 4px 16px #0002' }}>
                <Button size="small" style={{ float: 'right' }} onClick={() => { setSelectedObject(null); setSelectedRoom(null); }}>关闭</Button>
                {(() => {
                  const objectId = String(selectedObject.objectId ?? selectedObject.targetObjectId ?? '');
                  const bedId = String(selectedObject.bedId ?? objectId.match(/BED-(B\d+-\d+)/i)?.[1]?.toLowerCase() ?? '');
                  const bed = beds.find((item) => item.id === bedId);
                  if (bed) return <><b>床位 {bed.id}</b><Descriptions size="small" column={1} style={{ marginTop: 12 }}><Descriptions.Item label="所属房间">{rooms.find((r) => r.id === bed.roomId)?.name ?? bed.roomId}</Descriptions.Item><Descriptions.Item label="状态"><Tag color={bedStatusColor[bed.status]}>{bedStatusLabel[bed.status]}</Tag></Descriptions.Item><Descriptions.Item label="状态来源">静态演示床位数据（非住院 Bed 实体）</Descriptions.Item></Descriptions></>;
                  const equipmentBinding = EXAM_ROOM_BINDINGS.find((entry) => entry.gltfName === objectId || entry.gltfName === selectedObject.targetObjectId);
                  if (equipmentBinding) {
                    const equipment = campusData.equipment.find((item) => item.type === equipmentBinding.equipment || item.name.includes(equipmentBinding.equipment));
                    const exam = twinData?.examRooms.find((item) => item.roomType === equipmentBinding.equipment);
                    const status = equipment?.statusLabel ?? exam?.status ?? '暂无业务状态数据';
                    return <><b>{equipment?.name ?? selectedObject.displayName?.toString() ?? equipmentBinding.equipment}</b><Descriptions size="small" column={1} style={{ marginTop: 12 }}><Descriptions.Item label="设备类型">{equipmentBinding.equipment}</Descriptions.Item><Descriptions.Item label="所属房间">{rooms.find((r) => r.id === equipmentBinding.roomId)?.name}</Descriptions.Item><Descriptions.Item label="当前状态"><Tag color={EXAM_STATUS_COLORS[status] ?? FALLBACK_STATUS_COLOR}>{status}</Tag></Descriptions.Item><Descriptions.Item label="状态来源">{equipment ? 'TwinEquipment 聚合接口' : exam ? 'twin overview 检查室聚合' : '当前无业务数据'}</Descriptions.Item><Descriptions.Item label="位置来源">推导摆位，仅用于可视化</Descriptions.Item></Descriptions></>;
                  }
                  return <b>{String(selectedObject.displayName ?? selectedObject.roomId ?? '空间对象')}</b>;
                })()}
              </div>}
            </div>
          </div>

          {/* 趋势图（就诊趋势 + 科室排行） */}
          <TrendPanel trend={twinData?.trend ?? []} deptRank={twinData?.deptRank ?? []} />
        </>
      )}

      <RoomDetailModal room={selectedRoom} onClose={() => setSelectedRoom(null)} />
      {contextHolder}
    </div>
  );
}
