import {
  Alert,
  Button,
  Card,
  Col,
  Descriptions,
  Form,
  Input,
  InputNumber,
  Row,
  Segmented,
  Select,
  Space,
  Statistic,
  Table,
  Tag,
  Typography,
  message,
} from 'antd';
import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  LineChart, Line, XAxis, YAxis, CartesianGrid, Tooltip, Legend, ResponsiveContainer,
} from 'recharts';
import type { PatientVital, ApacheScore } from '../api/icu';
import {
  autoScore,
  latestVital,
  listScoresByPatient,
  listVitalsByPatient,
  saveVital,
} from '../api/icu';
import type { Patient } from '../api/types';
import { api } from '../api/client';

const { Title, Text } = Typography;

const sepsisColor: Record<string, string> = { LOW: 'green', MEDIUM: 'orange', HIGH: 'red' };
const sepsisText: Record<string, string> = { LOW: '低风险', MEDIUM: '疑似脓毒症', HIGH: '高度疑似脓毒症' };

/** ICU 重症监护页面：选择患者 → 录入生命体征 → 自动 APACHE II/SOFA/qSOFA → 脓毒症预警。 */
export default function IcuMonitor() {
  const [patients, setPatients] = useState<Patient[]>([]);
  const [patientId, setPatientId] = useState<number | null>(null);
  const [vitals, setVitals] = useState<PatientVital[]>([]);
  const [scores, setScores] = useState<ApacheScore[]>([]);
  const [latest, setLatest] = useState<PatientVital | null>(null);
  const [score, setScore] = useState<ApacheScore | null>(null);
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [form] = Form.useForm();

  const load = useCallback(async (pid: number) => {
    setLoading(true);
    try {
      const [v, s, l] = await Promise.all([
        listVitalsByPatient(pid).catch(() => [] as PatientVital[]),
        listScoresByPatient(pid).catch(() => [] as ApacheScore[]),
        latestVital(pid).catch(() => null as PatientVital | null),
      ]);
      setVitals(v);
      setScores(s);
      setLatest(l);
      setScore(s[0] ?? null);
      if (l) form.setFieldsValue({
        hr: l.hr, sbp: l.sbp, dbp: l.dbp, rr: l.rr,
        temp: l.temp, spo2: l.spo2, consciousness: l.consciousness,
        gcs: l.gcs, urineMl: l.urineMl,
      });
    } finally {
      setLoading(false);
    }
  }, [form]);

  useEffect(() => {
    api.get<Patient[]>('/patients').then((list) => {
      setPatients(list);
      if (list.length > 0) {
        setPatientId(list[0].id);
        load(list[0].id);
      }
    }).catch(() => setPatients([]));
  }, [load]);

  const onSaveVital = async () => {
    if (!patientId) return;
    setSaving(true);
    try {
      const v = await form.validateFields();
      const saved = await saveVital({ patientId, ...v });
      message.success('生命体征已录入');
      // 自动评分
      try {
        const s = await autoScore(patientId);
        setScore(s);
        if (s.sepsisRisk === 'HIGH') {
          message.warning('⚠️ 高度疑似脓毒症！请立即处理');
        } else if (s.sepsisRisk === 'MEDIUM') {
          message.warning('疑似脓毒症，建议复查');
        }
      } catch { /* 忽略评分失败 */ }
      await load(patientId);
      form.resetFields();
      form.setFieldsValue({ consciousness: '清醒' });
      void saved;
    } catch (e) {
      message.error(e instanceof Error ? e.message : '保存失败');
    } finally {
      setSaving(false);
    }
  };

  const vitalsColumns = [
    { title: '时间', dataIndex: 'recordedAt', key: 't', width: 170 },
    { title: 'HR', dataIndex: 'hr', key: 'hr', width: 60, render: (v?: number) => v ?? '-' },
    { title: 'SBP', dataIndex: 'sbp', key: 'sbp', width: 70, render: (v?: number) => v ?? '-' },
    { title: 'DBP', dataIndex: 'dbp', key: 'dbp', width: 70, render: (v?: number) => v ?? '-' },
    { title: 'MAP', dataIndex: 'map', key: 'map', width: 70, render: (v?: number) => v ?? '-' },
    { title: 'RR', dataIndex: 'rr', key: 'rr', width: 60, render: (v?: number) => v ?? '-' },
    { title: 'T(℃)', dataIndex: 'temp', key: 't', width: 70, render: (v?: number) => v ?? '-' },
    { title: 'SpO₂', dataIndex: 'spo2', key: 's', width: 70, render: (v?: number) => (v != null ? `${v}%` : '-') },
    { title: 'GCS', dataIndex: 'gcs', key: 'g', width: 70, render: (v?: number) => v ?? '-' },
    { title: '意识', dataIndex: 'consciousness', key: 'c', width: 80 },
    { title: '尿量ml', dataIndex: 'urineMl', key: 'u', width: 80 },
    { title: '备注', dataIndex: 'note', key: 'n', ellipsis: true },
  ];

  const [tab, setTab] = useState<'all' | 'vitals' | 'scores'>('all');

  /** 趋势图数据：按时间升序的生命体征点 */
  const chartData = useMemo(() => {
    return [...vitals]
      .filter((v) => v.recordedAt)
      .sort((a, b) => new Date(a.recordedAt as string).getTime() - new Date(b.recordedAt as string).getTime())
      .map((v) => ({
        time: new Date(v.recordedAt as string).toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' }),
        hr: v.hr,
        rr: v.rr,
        temp: v.temp,
        spo2: v.spo2,
        sbp: v.sbp,
        dbp: v.dbp,
        map: v.map,
        gcs: v.gcs,
      }));
  }, [vitals]);

  return (
    <div>
      <Title level={3} style={{ marginTop: 0 }}>ICU 重症监护</Title>

      <Space style={{ marginBottom: 16 }}>
        <Text>选择患者：</Text>
        <Select
          value={patientId ?? undefined}
          onChange={(id) => { setPatientId(id); void load(id); }}
          style={{ width: 240 }}
          showSearch
          optionFilterProp="label"
          options={patients.map((p) => ({
            value: p.id,
            label: `${p.name}（${p.gender === 1 ? '男' : p.gender === 2 ? '女' : '-'}）`,
          }))}
        />
        <Button onClick={() => patientId && load(patientId)} loading={loading}>刷新</Button>
      </Space>

      {/* 最新评分面板 */}
      {score && (
        <Row gutter={16} style={{ marginBottom: 16 }}>
          <Col xs={6}>
            <Card size="small"><Statistic title="APACHE II" value={score.apacheIi ?? '-'} suffix="/71" /></Card>
          </Col>
          <Col xs={6}>
            <Card size="small"><Statistic title="SOFA" value={score.sofa ?? '-'} suffix="/24" /></Card>
          </Col>
          <Col xs={6}>
            <Card size="small"><Statistic title="qSOFA" value={score.qsofa ?? '-'} suffix="/3" /></Card>
          </Col>
          <Col xs={6}>
            <Card size="small">
              <Statistic title="脓毒症风险"
                value={sepsisText[score.sepsisRisk ?? 'LOW'] ?? '低风险'}
                prefix={<Tag color={sepsisColor[score.sepsisRisk ?? 'LOW']}>●</Tag>} />
            </Card>
          </Col>
        </Row>
      )}

      {score?.sepsisRisk === 'HIGH' && (
        <Alert type="error" showIcon closable
          message="⚠️ 高度疑似脓毒症"
          description="qSOFA ≥ 2 且 SOFA ≥ 2。请立即启动脓毒症 1 小时集束化治疗（抗生素、液体复苏、血培养、乳酸检测）。"
          style={{ marginBottom: 16 }} />
      )}
      {score?.sepsisRisk === 'MEDIUM' && (
        <Alert type="warning" showIcon closable
          message="疑似脓毒症"
          description="qSOFA ≥ 2。建议密切监护并复查血气/乳酸。"
          style={{ marginBottom: 16 }} />
      )}

      <Row gutter={16}>
        {/* 生命体征录入 */}
        <Col xs={24} lg={10}>
          <Card size="small" title="录入生命体征"
            extra={<Button size="small" type="primary" onClick={onSaveVital} loading={saving}>保存并自动评分</Button>}>
            <Form form={form} layout="vertical" initialValues={{ consciousness: '清醒' }}>
              <Row gutter={8}>
                <Col span={8}><Form.Item name="hr" label="心率 (次/分)"><InputNumber min={0} style={{ width: '100%' }} /></Form.Item></Col>
                <Col span={8}><Form.Item name="sbp" label="SBP mmHg"><InputNumber min={0} style={{ width: '100%' }} /></Form.Item></Col>
                <Col span={8}><Form.Item name="dbp" label="DBP mmHg"><InputNumber min={0} style={{ width: '100%' }} /></Form.Item></Col>
                <Col span={8}><Form.Item name="rr" label="呼吸 (次/分)"><InputNumber min={0} style={{ width: '100%' }} /></Form.Item></Col>
                <Col span={8}><Form.Item name="temp" label="体温 (℃)"><InputNumber step={0.1} style={{ width: '100%' }} /></Form.Item></Col>
                <Col span={8}><Form.Item name="spo2" label="SpO₂ (%)"><InputNumber min={0} max={100} style={{ width: '100%' }} /></Form.Item></Col>
                <Col span={8}><Form.Item name="gcs" label="GCS"><InputNumber min={3} max={15} style={{ width: '100%' }} /></Form.Item></Col>
                <Col span={8}>
                  <Form.Item name="consciousness" label="意识">
                    <Select options={[
                      { value: '清醒', label: '清醒' },
                      { value: '嗜睡', label: '嗜睡' },
                      { value: '昏睡', label: '昏睡' },
                      { value: '昏迷', label: '昏迷' },
                    ]} />
                  </Form.Item>
                </Col>
                <Col span={8}><Form.Item name="urineMl" label="尿量 ml"><InputNumber min={0} style={{ width: '100%' }} /></Form.Item></Col>
                <Col span={24}><Form.Item name="note" label="备注"><Input.TextArea rows={2} /></Form.Item></Col>
              </Row>
            </Form>
          </Card>
        </Col>

        {/* 最新体征 + 趋势 */}
        <Col xs={24} lg={14}>
          {latest && (
            <Card size="small" title="最新生命体征" style={{ marginBottom: 16 }}>
              <Descriptions size="small" bordered column={4}>
                <Descriptions.Item label="HR">{latest.hr ?? '-'}</Descriptions.Item>
                <Descriptions.Item label="SBP">{latest.sbp ?? '-'}</Descriptions.Item>
                <Descriptions.Item label="DBP">{latest.dbp ?? '-'}</Descriptions.Item>
                <Descriptions.Item label="MAP">{latest.map ?? '-'}</Descriptions.Item>
                <Descriptions.Item label="RR">{latest.rr ?? '-'}</Descriptions.Item>
                <Descriptions.Item label="T">{latest.temp ?? '-'} ℃</Descriptions.Item>
                <Descriptions.Item label="SpO₂">{latest.spo2 != null ? `${latest.spo2}%` : '-'}</Descriptions.Item>
                <Descriptions.Item label="GCS">{latest.gcs ?? '-'}</Descriptions.Item>
              </Descriptions>
            </Card>
          )}

          {/* 趋势折线图 */}
          {chartData.length >= 2 ? (
            <Card size="small" title="📈 生命体征趋势" style={{ marginBottom: 16 }}>
              <Row gutter={12}>
                <Col xs={24} md={12}>
                  <div style={{ height: 220 }}>
                    <ResponsiveContainer width="100%" height="100%">
                      <LineChart data={chartData} margin={{ top: 5, right: 10, bottom: 5, left: 0 }}>
                        <CartesianGrid strokeDasharray="3 3" stroke="#f0f0f0" />
                        <XAxis dataKey="time" fontSize={11} tick={{ fill: '#666' }} />
                        <YAxis fontSize={11} tick={{ fill: '#666' }} />
                        <Tooltip contentStyle={{ fontSize: 12 }} />
                        <Legend wrapperStyle={{ fontSize: 12 }} />
                        <Line type="monotone" dataKey="hr" name="心率" stroke="#ef4444" strokeWidth={2} dot={{ r: 3 }} />
                        <Line type="monotone" dataKey="rr" name="呼吸" stroke="#f59e0b" strokeWidth={2} dot={{ r: 3 }} />
                        <Line type="monotone" dataKey="temp" name="体温" stroke="#8b5cf6" strokeWidth={2} dot={{ r: 3 }} />
                        <Line type="monotone" dataKey="spo2" name="SpO₂" stroke="#10b981" strokeWidth={2} dot={{ r: 3 }} />
                      </LineChart>
                    </ResponsiveContainer>
                  </div>
                </Col>
                <Col xs={24} md={12}>
                  <div style={{ height: 220 }}>
                    <ResponsiveContainer width="100%" height="100%">
                      <LineChart data={chartData} margin={{ top: 5, right: 10, bottom: 5, left: 0 }}>
                        <CartesianGrid strokeDasharray="3 3" stroke="#f0f0f0" />
                        <XAxis dataKey="time" fontSize={11} tick={{ fill: '#666' }} />
                        <YAxis fontSize={11} tick={{ fill: '#666' }} />
                        <Tooltip contentStyle={{ fontSize: 12 }} />
                        <Legend wrapperStyle={{ fontSize: 12 }} />
                        <Line type="monotone" dataKey="sbp" name="SBP" stroke="#ef4444" strokeWidth={2} dot={{ r: 3 }} />
                        <Line type="monotone" dataKey="dbp" name="DBP" stroke="#3b82f6" strokeWidth={2} dot={{ r: 3 }} />
                        <Line type="monotone" dataKey="map" name="MAP" stroke="#8b5cf6" strokeWidth={2} strokeDasharray="4 2" dot={{ r: 3 }} />
                      </LineChart>
                    </ResponsiveContainer>
                  </div>
                </Col>
              </Row>
            </Card>
          ) : vitals.length > 0 ? (
            <Card size="small" title="📈 生命体征趋势" style={{ marginBottom: 16 }}>
              <div style={{ color: '#888', textAlign: 'center', padding: 20, fontSize: 12 }}>
                需要至少 2 条生命体征记录才能绘制趋势图（当前 {vitals.length} 条）
              </div>
            </Card>
          ) : null}

          <Card size="small" title="历史记录"
            extra={<Segmented size="small" value={tab} onChange={(v) => setTab(v as typeof tab)}
              options={[{ value: 'all', label: '全部' }, { value: 'vitals', label: '生命体征' }, { value: 'scores', label: '评分' }]} />}>
            {(tab === 'all' || tab === 'vitals') && (
              <Table rowKey="id" size="small" loading={loading} dataSource={vitals}
                columns={vitalsColumns} pagination={{ pageSize: 8 }} scroll={{ x: 1000 }} />
            )}
            {(tab === 'all' || tab === 'scores') && (
              <Table rowKey="id" size="small" loading={loading} dataSource={scores}
                pagination={{ pageSize: 8 }} style={{ marginTop: 12 }}
                columns={[
                  { title: '评分时间', dataIndex: 'scoredAt', key: 't', width: 170 },
                  { title: 'APACHE II', dataIndex: 'apacheIi', key: 'a', width: 100 },
                  { title: 'SOFA', dataIndex: 'sofa', key: 's', width: 100 },
                  { title: 'qSOFA', dataIndex: 'qsofa', key: 'q', width: 100 },
                  { title: 'GCS', dataIndex: 'gcs', key: 'g', width: 80 },
                  {
                    title: '脓毒症风险', dataIndex: 'sepsisRisk', key: 'r',
                    render: (v: string) => <Tag color={sepsisColor[v] ?? 'default'}>{sepsisText[v] ?? v}</Tag>,
                  },
                ]} />
            )}
          </Card>
        </Col>
      </Row>
    </div>
  );
}
