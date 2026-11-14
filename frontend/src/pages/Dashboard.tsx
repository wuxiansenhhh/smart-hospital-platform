import {
  Alert,
  Button,
  Card,
  Col,
  Progress,
  Row,
  Spin,
  Statistic,
  Tag,
  Space,
  Badge,
} from 'antd';
import {
  AlertOutlined,
  FileSearchOutlined,
  HeartOutlined,
  HomeOutlined,
  MedicineBoxOutlined,
  RobotOutlined,
  ScheduleOutlined,
  TeamOutlined,
  ThunderboltOutlined,
  WalletOutlined,
  DashboardOutlined,
  WarningOutlined,
  HistoryOutlined,
  CheckSquareOutlined,
} from '@ant-design/icons';
import { useEffect, useState } from 'react';
import { getDashboardStats } from '../api/his';
import { getOutpatientForecast } from '../api/forecast';
import { getHospitalOverview } from '../api/hospital';
import type { HospitalOverview } from '../api/hospital';
import { listAlerts, acknowledgeAlert, resolveAlert, closeAlert } from '../api/alert';
import type { HospitalAlert } from '../api/alert';
import { listEvents } from '../api/event';
import type { HospitalEvent } from '../api/event';
import { listTasks, assignTask, startTask, completeTask, closeTask } from '../api/task';
import type { HospitalTask } from '../api/task';
import type { DashboardStats } from '../api/types';
import type { ForecastResponse } from '../api/forecast';
import { ForecastTrend } from '../components/forecast/ForecastTrend';

/** 演示回退数据 */
const mockStats: DashboardStats = {
  todayRegistrations: 328,
  todayVisits: 286,
  todayPrescriptions: 142,
  todayExams: 97,
  todayIncome: 86520.5,
  unpaidCount: 23,
  inHospitalCount: 2,
  emergencyWaiting: 3,
  ongoingSurgeries: 1,
  nearExpiryBatches: 1,
  deptRank: [
    { deptName: '心血管内科', count: 86 },
    { deptName: '神经内科', count: 72 },
    { deptName: '骨科', count: 64 },
    { deptName: '消化内科', count: 58 },
    { deptName: '儿科', count: 45 },
  ],
  trend: Array.from({ length: 7 }, (_, i) => ({
    date: new Date(Date.now() - (6 - i) * 86400000).toISOString().slice(0, 10),
    count: 240 + Math.round(Math.sin(i * 1.3) * 60) + i * 8,
  })),
};

const maxTrend = (t: { count: number }[]) => Math.max(1, ...t.map((p) => p.count));

/**
 * 数据驾驶舱：今日核心指标 + 科室排行 + 近7日趋势（后端实时统计，失败回退演示数据）。
 */
export default function Dashboard() {
  const [stats, setStats] = useState<DashboardStats | null>(null);
  const [live, setLive] = useState(false);
  const [loading, setLoading] = useState(true);

  // AI 预测数据
  const [forecast, setForecast] = useState<ForecastResponse | null>(null);
  const [forecastLoading, setForecastLoading] = useState(true);

  // Hospital IOC：健康度画像 + 资源压力 + 统一告警中心
  const [overview, setOverview] = useState<HospitalOverview | null>(null);
  const [alerts, setAlerts] = useState<HospitalAlert[]>([]);
  const [events, setEvents] = useState<HospitalEvent[]>([]);
  const [tasks, setTasks] = useState<HospitalTask[]>([]);

  const loadAlerts = () => {
    listAlerts()
      .then((a) => setAlerts(a ?? []))
      .catch(() => setAlerts([]));
  };
  const loadEvents = () => {
    listEvents()
      .then((e) => setEvents(e ?? []))
      .catch(() => setEvents([]));
  };
  const loadTasks = () => {
    listTasks()
      .then((t) => setTasks(t ?? []))
      .catch(() => setTasks([]));
  };

  useEffect(() => {
    getDashboardStats()
      .then((s) => {
        setStats(s);
        setLive(true);
      })
      .catch(() => {
        setStats(mockStats);
        setLive(false);
      })
      .finally(() => setLoading(false));

    // 并行加载预测数据（失败不阻断页面）
    getOutpatientForecast(7)
      .then((f) => setForecast(f))
      .catch(() => setForecast(null))
      .finally(() => setForecastLoading(false));

    // 医院运营中心聚合数据
    getHospitalOverview()
      .then((o) => setOverview(o))
      .catch(() => setOverview(null));

    loadAlerts();
    loadEvents();
    loadTasks();
  }, []);

  const handleAck = async (id: number) => {
    await acknowledgeAlert(id, '管理员');
    loadAlerts();
  };
  const handleResolve = async (id: number) => {
    await resolveAlert(id, '已处理');
    loadAlerts();
  };
  const handleClose = async (id: number) => {
    await closeAlert(id);
    loadAlerts();
  };

  const handleAssignTask = async (id: number) => {
    await assignTask(id, '运维/责任科室');
    loadTasks();
  };
  const handleStartTask = async (id: number) => {
    await startTask(id);
    loadTasks();
  };
  const handleCompleteTask = async (id: number) => {
    await completeTask(id, '处理完成');
    loadTasks();
    loadAlerts();
  };
  const handleCloseTask = async (id: number) => {
    await closeTask(id, '处置完成并复核');
    loadTasks();
    loadAlerts();
  };

  if (loading || !stats) {
    return (
      <div style={{ textAlign: 'center', padding: 64 }}>
        <Spin size="large" />
      </div>
    );
  }

  const kpis = [
    { title: '今日挂号', value: stats.todayRegistrations, suffix: '人次', icon: <ScheduleOutlined />, color: '#1890ff' },
    { title: '今日就诊', value: stats.todayVisits, suffix: '人次', icon: <TeamOutlined />, color: '#13c2c2' },
    { title: '在院患者', value: stats.inHospitalCount ?? 0, suffix: '人', icon: <HomeOutlined />, color: '#2f54eb' },
    { title: '急诊待诊', value: stats.emergencyWaiting ?? 0, suffix: '人', icon: <HeartOutlined />, color: '#ff4d4f' },
    { title: '进行中手术', value: stats.ongoingSurgeries ?? 0, suffix: '台', icon: <ThunderboltOutlined />, color: '#722ed1' },
    { title: '今日处方', value: stats.todayPrescriptions, suffix: '张', icon: <MedicineBoxOutlined />, color: '#52c41a' },
    { title: '今日检查/检验', value: stats.todayExams, suffix: '单', icon: <FileSearchOutlined />, color: '#722ed1' },
    { title: '今日收入', value: stats.todayIncome, suffix: '元', icon: <WalletOutlined />, color: '#fa8c16', money: true },
    { title: '待缴费单', value: stats.unpaidCount, suffix: '笔', icon: <HomeOutlined />, color: '#ff4d4f' },
    { title: '近效期药品批次', value: stats.nearExpiryBatches ?? 0, suffix: '批', icon: <AlertOutlined />, color: '#faad14' },
  ];

  const trendMax = maxTrend(stats.trend);

  return (
    <div>
      <h2 style={{ marginTop: 0 }}>
        医院智慧运营指挥中心（IOC）
        <Tag color={live ? 'green' : 'orange'} style={{ marginLeft: 12, fontWeight: 400 }}>
          {live ? '实时统计' : '演示数据'}
        </Tag>
      </h2>
      {!live && (
        <Alert
          type="warning"
          showIcon
          message="后端未连接，展示演示数据；启动后端后自动加载实时统计。"
          style={{ marginBottom: 16 }}
        />
      )}

      {/* 医院健康度画像 + 资源压力（Hospital IOC） */}
      {overview && (
        <Row gutter={16} style={{ marginBottom: 16 }}>
          <Col xs={24} lg={16}>
            <Card
              size="small"
              title={
                <span>
                  <DashboardOutlined style={{ marginRight: 6, color: '#1677ff' }} />
                  医院数字画像（管理指标，非医疗诊断）
                </span>
              }
            >
              <Row gutter={[16, 12]}>
                {[
                  { label: '医疗运营健康度', value: overview.portrait.healthcareOperations, color: '#1677ff' },
                  { label: '资源健康度', value: overview.portrait.resourceHealth, color: '#13c2c2' },
                  { label: '设施健康度', value: overview.portrait.facilityHealth, color: '#52c41a' },
                  { label: '急诊压力', value: overview.portrait.emergencyPressure, color: '#ff4d4f', inverse: true },
                  { label: '检查负荷', value: overview.portrait.examPressure, color: '#fa8c16', inverse: true },
                ].map((p) => (
                  <Col key={p.label} xs={12} md={8} lg={5}>
                    <div style={{ textAlign: 'center' }}>
                      <div style={{ fontSize: 12, color: '#888', marginBottom: 4 }}>{p.label}</div>
                      <Progress
                        type="circle"
                        size={72}
                        percent={p.value}
                        format={(v) => <span style={{ fontSize: 16, fontWeight: 600 }}>{v}</span>}
                        strokeColor={p.color}
                        status={p.inverse && p.value >= 80 ? 'exception' : 'normal'}
                      />
                    </div>
                  </Col>
                ))}
              </Row>
            </Card>
          </Col>
          <Col xs={24} lg={8}>
            <Card size="small" title="资源压力指数">
              {overview.resourcePressure.map((r) => (
                <Row key={r.name} align="middle" gutter={8} style={{ marginBottom: 8 }}>
                  <Col span={7}>
                    <span style={{ fontSize: 13 }}>{r.name}</span>
                  </Col>
                  <Col span={12}>
                    <Progress
                      percent={r.value}
                      showInfo={false}
                      strokeColor={r.value >= 80 ? '#ff4d4f' : r.value >= 60 ? '#fa8c16' : r.value >= 40 ? '#faad14' : '#52c41a'}
                    />
                  </Col>
                  <Col span={5}>
                    <Tag color={r.value >= 80 ? 'red' : r.value >= 60 ? 'orange' : r.value >= 40 ? 'gold' : 'green'} style={{ margin: 0 }}>
                      {r.level}
                    </Tag>
                  </Col>
                </Row>
              ))}
            </Card>
          </Col>
        </Row>
      )}

      <Row gutter={[16, 16]}>
        {kpis.map((s) => (
          <Col key={s.title} xs={12} md={8} lg={4}>
            <Card size="small">
              <Statistic
                title={s.title}
                value={s.value}
                precision={s.money ? 2 : 0}
                suffix={s.suffix}
                prefix={<span style={{ color: s.color }}>{s.icon}</span>}
              />
            </Card>
          </Col>
        ))}
      </Row>

      <Row gutter={16} style={{ marginTop: 16 }}>
        <Col xs={24} md={12}>
          <Card title="科室门诊排行（今日 TOP5）" size="small">
            {stats.deptRank.map((d) => (
              <Row key={d.deptName} align="middle" gutter={8} style={{ marginBottom: 8 }}>
                <Col span={7}>{d.deptName}</Col>
                <Col span={13}>
                  <Progress
                    percent={(d.count / Math.max(1, stats.deptRank[0]?.count ?? 1)) * 100}
                    showInfo={false}
                  />
                </Col>
                <Col span={4}>{d.count} 人</Col>
              </Row>
            ))}
          </Card>
        </Col>
        <Col xs={24} md={12}>
          <Card title="近 7 日门诊趋势" size="small">
            {stats.trend.map((p) => (
              <Row key={p.date} align="middle" gutter={8} style={{ marginBottom: 6 }}>
                <Col span={7}>
                  <span style={{ color: '#888', fontSize: 12 }}>{p.date.slice(5)}</span>
                </Col>
                <Col span={13}>
                  <Progress percent={(p.count / trendMax) * 100} showInfo={false} strokeColor="#13c2c2" />
                </Col>
                <Col span={4}>{p.count}</Col>
              </Row>
            ))}
          </Card>
        </Col>
      </Row>

      {/* AI 预测卡片：门诊量未来 7 天趋势 */}
      <Row gutter={16} style={{ marginTop: 16 }}>
        <Col span={24}>
          <Card
            size="small"
            title={
              <span>
                <RobotOutlined style={{ marginRight: 6, color: '#722ed1' }} />
                未来 7 天门诊量预测
                <Tag color="purple" style={{ marginLeft: 8, fontWeight: 400 }}>
                  ARIMA + ETS 集成
                </Tag>
              </span>
            }
          >
            {forecastLoading ? (
              <div style={{ textAlign: 'center', padding: 32 }}>
                <Spin size="small" /> <span style={{ marginLeft: 8, color: '#888' }}>加载预测模型中...</span>
              </div>
            ) : forecast ? (
              <ForecastTrend data={forecast} height={300} />
            ) : (
              <Alert
                type="info"
                showIcon
                message="预测服务暂不可用"
                description="启动 ai-service (FastAPI) 后刷新即可看到 AI 预测结果"
              />
            )}
          </Card>
        </Col>
      </Row>

      {/* 统一告警中心（闭环处理） */}
      <Row gutter={16} style={{ marginTop: 16 }}>
        <Col span={24}>
          <Card
            size="small"
            title={
              <span>
                <WarningOutlined style={{ marginRight: 6, color: '#ff4d4f' }} />
                统一告警中心
                <Badge
                  count={alerts.filter((a) => a.status === 'PENDING').length}
                  style={{ marginLeft: 8 }}
                  overflowCount={99}
                />
              </span>
            }
          >
            {alerts.length === 0 ? (
              <Alert type="success" showIcon message="当前无告警事项。" />
            ) : (
              <div style={{ maxHeight: 320, overflowY: 'auto' }}>
                {alerts.map((a) => {
                  const levelTag =
                    a.level === 'CRITICAL'
                      ? { color: 'red', text: '一级' }
                      : a.level === 'MAJOR'
                        ? { color: 'orange', text: '二级' }
                        : { color: 'gold', text: '三级' };
                  const statusTag =
                    a.status === 'PENDING'
                      ? { color: 'red', text: '待处理' }
                      : a.status === 'PROCESSING'
                        ? { color: 'blue', text: '处理中' }
                        : a.status === 'RESOLVED'
                          ? { color: 'green', text: '已处理' }
                          : { color: 'default', text: '已关闭' };
                  return (
                    <Row key={a.id} align="middle" gutter={8} style={{ padding: '6px 0', borderBottom: '1px solid #f5f5f5' }}>
                      <Col flex="auto">
                        <Space size={6} wrap>
                          <Tag color={levelTag.color}>{levelTag.text}</Tag>
                          <Tag color={statusTag.color}>{statusTag.text}</Tag>
                          <span style={{ fontSize: 13 }}>{a.message}</span>
                          {a.location && <span style={{ fontSize: 11, color: '#999' }}>· {a.location}</span>}
                        </Space>
                      </Col>
                      <Col>
                        <Space size={4}>
                          {a.status === 'PENDING' && (
                            <Button size="small" onClick={() => handleAck(a.id)}>确认</Button>
                          )}
                          {a.status === 'PROCESSING' && (
                            <Button size="small" type="primary" onClick={() => handleResolve(a.id)}>处理完成</Button>
                          )}
                          {(a.status === 'PROCESSING' || a.status === 'RESOLVED') && (
                            <Button size="small" onClick={() => handleClose(a.id)}>关闭</Button>
                          )}
                        </Space>
                      </Col>
                    </Row>
                  );
                })}
              </div>
            )}
          </Card>
        </Col>
      </Row>

      {/* 事件中心时间轴 + 任务中心（行动指挥闭环） */}
      <Row gutter={16} style={{ marginTop: 16 }}>
        <Col xs={24} lg={11}>
          <Card
            size="small"
            title={
              <span>
                <HistoryOutlined style={{ marginRight: 6, color: '#1677ff' }} />
                医院事件中心（最近事件）
              </span>
            }
          >
            {events.length === 0 ? (
              <Alert type="info" showIcon message="暂无事件，业务发生后自动沉淀事件流。" />
            ) : (
              <div style={{ maxHeight: 360, overflowY: 'auto' }}>
                {events.slice(0, 20).map((e) => {
                  const sev =
                    e.severity === 'critical'
                      ? { color: 'red', text: '危急' }
                      : e.severity === 'warning'
                        ? { color: 'orange', text: '预警' }
                        : { color: 'blue', text: '信息' };
                  return (
                    <Row key={e.id} align="top" gutter={8} style={{ padding: '5px 0', borderBottom: '1px solid #f5f5f5' }}>
                      <Col flex="none">
                        <span style={{ fontSize: 11, color: '#999', whiteSpace: 'nowrap' }}>
                          {e.timestamp?.slice(11, 16)}
                        </span>
                      </Col>
                      <Col flex="auto">
                        <Space size={6} wrap>
                          <Tag color={sev.color} style={{ marginRight: 0 }}>{sev.text}</Tag>
                          <span style={{ fontSize: 13 }}>{e.summary}</span>
                          {e.location && <span style={{ fontSize: 11, color: '#999' }}>· {e.location}</span>}
                          {e.source && <span style={{ fontSize: 10, color: '#bbb' }}>[{e.source}]</span>}
                        </Space>
                      </Col>
                    </Row>
                  );
                })}
              </div>
            )}
          </Card>
        </Col>
        <Col xs={24} lg={13}>
          <Card
            size="small"
            title={
              <span>
                <CheckSquareOutlined style={{ marginRight: 6, color: '#52c41a' }} />
                任务中心（告警→派单→处理→关闭）
                <Badge
                  count={tasks.filter((t) => t.status !== 'CLOSED').length}
                  style={{ marginLeft: 8 }}
                  overflowCount={99}
                />
              </span>
            }
          >
            {tasks.length === 0 ? (
              <Alert type="success" showIcon message="当前无任务，待处理告警将自动派生为任务。" />
            ) : (
              <div style={{ maxHeight: 360, overflowY: 'auto' }}>
                {tasks.map((t) => {
                  const pTag =
                    t.priority === 'P1'
                      ? { color: 'red', text: 'P1' }
                      : t.priority === 'P2'
                        ? { color: 'orange', text: 'P2' }
                        : t.priority === 'P3'
                          ? { color: 'gold', text: 'P3' }
                          : { color: 'default', text: 'P4' };
                  const sTag =
                    t.status === 'PENDING'
                      ? { color: 'red', text: '待派单' }
                      : t.status === 'ASSIGNED'
                        ? { color: 'blue', text: '已派单' }
                        : t.status === 'PROCESSING'
                          ? { color: 'purple', text: '处理中' }
                          : t.status === 'COMPLETED'
                            ? { color: 'green', text: '已完成' }
                            : { color: 'default', text: '已关闭' };
                  return (
                    <Row key={t.id} align="middle" gutter={8} style={{ padding: '6px 0', borderBottom: '1px solid #f5f5f5' }}>
                      <Col flex="auto">
                        <Space size={6} wrap>
                          <Tag color={pTag.color}>{pTag.text}</Tag>
                          <Tag color={sTag.color}>{sTag.text}</Tag>
                          <span style={{ fontSize: 13 }}>{t.title}</span>
                          {t.assignee && <span style={{ fontSize: 11, color: '#999' }}>· {t.assignee}</span>}
                        </Space>
                      </Col>
                      <Col>
                        <Space size={4}>
                          {t.status === 'PENDING' && (
                            <Button size="small" onClick={() => handleAssignTask(t.id)}>派单</Button>
                          )}
                          {t.status === 'ASSIGNED' && (
                            <Button size="small" type="primary" onClick={() => handleStartTask(t.id)}>开始</Button>
                          )}
                          {t.status === 'PROCESSING' && (
                            <Button size="small" type="primary" onClick={() => handleCompleteTask(t.id)}>完成</Button>
                          )}
                          {(t.status === 'PROCESSING' || t.status === 'COMPLETED') && (
                            <Button size="small" onClick={() => handleCloseTask(t.id)}>关闭</Button>
                          )}
                        </Space>
                      </Col>
                    </Row>
                  );
                })}
              </div>
            )}
          </Card>
        </Col>
      </Row>

      <Row gutter={16} style={{ marginTop: 16 }}>
        <Col span={24}>
          <Card title="预警提示" size="small">
            {(stats.nearExpiryBatches ?? 0) > 0 && (
              <Alert
                type="warning"
                showIcon
                style={{ marginBottom: 8 }}
                message={`药库有 ${stats.nearExpiryBatches} 个批次药品临近效期（180 天内），请优先安排 FIFO 出库。`}
              />
            )}
            {(stats.emergencyWaiting ?? 0) > 0 && (
              <Alert
                type="error"
                showIcon
                style={{ marginBottom: 8 }}
                message={`急诊有 ${stats.emergencyWaiting} 名患者待诊，请关注急诊科负荷。`}
              />
            )}
            {stats.unpaidCount > 0 && (
              <Alert
                type="info"
                showIcon
                message={`全院有 ${stats.unpaidCount} 笔费用待缴，请通知收费处跟进。`}
              />
            )}
            {(stats.nearExpiryBatches ?? 0) + (stats.emergencyWaiting ?? 0) === 0 && stats.unpaidCount === 0 && (
              <Alert type="success" showIcon message="当前无预警事项。" />
            )}
          </Card>
        </Col>
      </Row>

      <div style={{ marginTop: 12, color: '#999', fontSize: 12 }}>
        指标口径：挂号=预约成功；就诊=完成接诊；收入=当日实收（含医保）；在院/急诊/手术/效期为住院、急诊、手麻、药库系统实时数据。
      </div>
    </div>
  );
}
