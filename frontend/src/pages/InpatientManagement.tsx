import {
  ApartmentOutlined,
  HomeOutlined,
  LoginOutlined,
  LogoutOutlined,
  RobotOutlined,
  PlusOutlined,
  ReloadOutlined,
  SwapOutlined,
} from '@ant-design/icons';
import {
  Alert,
  Badge,
  Button,
  Card,
  Col,
  Descriptions,
  Empty,
  Form,
  Input,
  InputNumber,
  message,
  Modal,
  Row,
  Segmented,
  Select,
  Space,
  Spin,
  Statistic,
  Table,
  Tag,
  Typography,
} from 'antd';
import { useCallback, useEffect, useState } from 'react';
import { api } from '../api/client';
import {
  admit,
  discharge,
  listBeds,
  listInHospital,
  transferBed,
} from '../api/inpatient';
import { searchPatients } from '../api/his';
import type {
  Bed,
  BedStatus,
  Department,
  Doctor,
  InpatientAdmission,
  Patient,
} from '../api/types';

const { Paragraph, Title, Text } = Typography;

const statusMap: Record<BedStatus, { color: string; text: string }> = {
  EMPTY: { color: 'success', text: '空床' },
  OCCUPIED: { color: 'error', text: '占用' },
  CLEANING: { color: 'warning', text: '消毒' },
};

const admStatusTag = (s: InpatientAdmission['status']) => {
  const map = {
    ADMITTED: { color: 'processing', text: '在院' },
    IN_HOSPITAL: { color: 'processing', text: '在院' },
    DISCHARGED: { color: 'default', text: '已出院' },
  } as const;
  const v = map[s] ?? { color: 'default', text: s };
  return <Tag color={v.color}>{v.text}</Tag>;
};

/**
 * 住院管理：床位总览 + 入院登记 + 在院患者 + 转床/出院办理。
 */
export default function InpatientManagement() {
  const [tab, setTab] = useState<'beds' | 'admissions' | 'admit'>('beds');
  const [beds, setBeds] = useState<Bed[]>([]);
  const [admissions, setAdmissions] = useState<InpatientAdmission[]>([]);
  const [loading, setLoading] = useState(true);

  // 入院表单
  const [form] = Form.useForm();
  const [depts, setDepts] = useState<Department[]>([]);
  const [doctors, setDoctors] = useState<Doctor[]>([]);
  const [patients, setPatients] = useState<Patient[]>([]);
  const [saving, setSaving] = useState(false);

  // 转床/出院弹窗
  const [transferTarget, setTransferTarget] = useState<InpatientAdmission | null>(null);
  const [dischargeTarget, setDischargeTarget] = useState<InpatientAdmission | null>(null);
  const [dischargeForm] = Form.useForm();

  // AI 康复与随访
  const [rehabPlans, setRehabPlans] = useState<any[]>([]);
  const [followupTasks, setFollowupTasks] = useState<any[]>([]);
  const [abnormalAlerts, setAbnormalAlerts] = useState<any[]>([]);

  const loadRehab = async () => {
    try {
      const [plans, tasks, alerts] = await Promise.all([
        api.get<any[]>('/rehab/plans'),
        api.get<any[]>('/rehab/followups'),
        api.get<any[]>('/rehab/alerts'),
      ]);
      setRehabPlans(plans ?? []);
      setFollowupTasks(tasks ?? []);
      setAbnormalAlerts(alerts ?? []);
    } catch {
      // AI 服务不可用时静默失败
    }
  };

  const load = useCallback(async () => {
    setLoading(true);
    try {
      if (tab === 'beds') {
        setBeds(await listBeds());
      } else if (tab === 'admissions') {
        setAdmissions(await listInHospital());
      } else if (tab === 'admit') {
        if (depts.length === 0) setDepts(await api.get<Department[]>('/departments'));
        if (patients.length === 0) {
          try {
            setPatients(await searchPatients());
          } catch {
            setPatients([]);
          }
        }
      }
    } catch {
      if (tab === 'beds') setBeds([]);
      if (tab === 'admissions') setAdmissions([]);
    } finally {
      setLoading(false);
    }
  }, [tab, depts.length, patients.length]);

  useEffect(() => {
    load();
    loadRehab();
  }, [load]);

  const onDeptChange = async (deptId: number) => {
    form.setFieldValue('doctorId', undefined);
    try {
      setDoctors(await api.get<Doctor[]>('/doctors', { deptId }));
    } catch {
      setDoctors([]);
    }
  };

  const onAdmit = async () => {
    try {
      const values = await form.validateFields();
      setSaving(true);
      const adm = await admit(values);
      message.success(`入院登记成功：${adm.admissionNo}，床位 ${adm.bedNo ?? '-'}`);
      form.resetFields();
      setTab('admissions');
    } catch (e) {
      if (e && typeof e === 'object' && 'errorFields' in e) return;
      message.error(e instanceof Error ? e.message : '入院登记失败');
    } finally {
      setSaving(false);
    }
  };

  const onTransfer = async (bedId: number) => {
    if (!transferTarget) return;
    try {
      const adm = await transferBed(transferTarget.id, bedId);
      message.success(`转床成功：${adm.bedNo}`);
      setTransferTarget(null);
      load();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '转床失败');
    }
  };

  const onDischarge = async (values: { dischargeDiagnosis: string; dischargeSummary?: string }) => {
    if (!dischargeTarget) return;
    try {
      const adm = await discharge(dischargeTarget.id, values);
      message.success(`出院办理完成：${adm.admissionNo}，床位已释放消毒`);
      setDischargeTarget(null);
      load();

      // 自动触发 AI 生成康复计划
      try {
        const plan = await api.post<any>(`/rehab/generate?admissionId=${adm.id}`, {});
        message.success(`🤖 AI 康复计划已生成（${plan?.result?.mode ?? '规则引擎'}），含 3/7/14/30 天随访任务`);
      } catch (aiErr) {
        message.info('AI 康复计划生成服务暂不可用，可稍后手动触发生成');
      }
    } catch (e) {
      message.error(e instanceof Error ? e.message : '出院办理失败');
    }
  };

  // 床位统计
  const bedStats = {
    total: beds.length,
    empty: beds.filter((b) => b.status === 'EMPTY').length,
    occupied: beds.filter((b) => b.status === 'OCCUPIED').length,
    cleaning: beds.filter((b) => b.status === 'CLEANING').length,
  };

  return (
    <div>
      <Title level={3} style={{ marginTop: 0 }}>
        住院管理
      </Title>
      <Segmented
        value={tab}
        onChange={(v) => setTab(v as typeof tab)}
        options={[
          { label: '床位总览', value: 'beds' },
          { label: '在院患者', value: 'admissions' },
          { label: '入院登记', value: 'admit' },
        ]}
        style={{ marginBottom: 16 }}
      />

      {tab === 'beds' && (
        <>
          <Row gutter={16} style={{ marginBottom: 16 }}>
            <Col span={6}>
              <Card size="small">
                <Statistic title="总床位" value={bedStats.total} prefix={<HomeOutlined />} />
              </Card>
            </Col>
            <Col span={6}>
              <Card size="small">
                <Statistic title="空床" value={bedStats.empty} valueStyle={{ color: '#52c41a' }} />
              </Card>
            </Col>
            <Col span={6}>
              <Card size="small">
                <Statistic title="占用" value={bedStats.occupied} valueStyle={{ color: '#ff4d4f' }} />
              </Card>
            </Col>
            <Col span={6}>
              <Card size="small">
                <Statistic title="消毒中" value={bedStats.cleaning} valueStyle={{ color: '#faad14' }} />
              </Card>
            </Col>
          </Row>
          <Card
            size="small"
            title={<Space><ApartmentOutlined /> 全院床位一览 <Badge count={bedStats.occupied} overflowCount={99} /></Space>}
            extra={<Button icon={<ReloadOutlined />} onClick={load} loading={loading}>刷新</Button>}
          >
            {loading ? (
              <div style={{ textAlign: 'center', padding: 32 }}><Spin /></div>
            ) : (
              <Row gutter={[12, 12]}>
                {beds.map((b) => (
                  <Col key={b.id} xs={12} md={6} lg={3}>
                    <Card
                      size="small"
                      hoverable
                      style={{
                        borderColor: statusMap[b.status].color === 'success' ? '#52c41a' : statusMap[b.status].color === 'error' ? '#ff4d4f' : '#faad14',
                      }}
                    >
                      <div style={{ textAlign: 'center' }}>
                        <div style={{ fontSize: 16, fontWeight: 600 }}>{b.bedNo}</div>
                        <Text type="secondary" style={{ fontSize: 12 }}>{b.wardName}</Text>
                        <div style={{ marginTop: 6 }}>
                          <Tag color={statusMap[b.status].color}>{statusMap[b.status].text}</Tag>
                        </div>
                        <div style={{ marginTop: 4, fontSize: 12, color: '#666' }}>
                          {b.patientName ?? '—'}
                        </div>
                      </div>
                    </Card>
                  </Col>
                ))}
              </Row>
            )}
            {!loading && beds.length === 0 && <Empty description="暂无床位数据" />}
          </Card>
        </>
      )}

      {tab === 'admissions' && (
        <Card
          size="small"
          title="在院患者"
          extra={<Button icon={<ReloadOutlined />} onClick={load} loading={loading}>刷新</Button>}
        >
          <Table
            rowKey="id"
            size="small"
            loading={loading}
            dataSource={admissions}
            pagination={false}
            locale={{ emptyText: <Empty description="暂无在院患者" /> }}
            scroll={{ x: 1000 }}
            columns={[
              { title: '住院号', dataIndex: 'admissionNo', key: 'no', width: 180 },
              { title: '患者', dataIndex: 'patientName', key: 'patient', render: (v?: string) => v ?? '-' },
              { title: '床位', dataIndex: 'bedNo', key: 'bed', render: (v?: string) => v ?? '-' },
              { title: '病区', dataIndex: 'wardName', key: 'ward', render: (v?: string) => v ?? '-' },
              { title: '科室', dataIndex: 'deptName', key: 'dept', render: (v?: string) => v ?? '-' },
              { title: '主管医生', dataIndex: 'doctorName', key: 'doctor', render: (v?: string) => v ?? '-' },
              { title: '入院诊断', dataIndex: 'admissionDiagnosis', key: 'diag', ellipsis: true },
              {
                title: '押金',
                dataIndex: 'deposit',
                key: 'deposit',
                render: (v: number) => `¥${Number(v ?? 0).toFixed(2)}`,
              },
              { title: '状态', dataIndex: 'status', key: 'status', render: (s: InpatientAdmission['status']) => admStatusTag(s) },
              {
                title: '操作',
                key: 'action',
                render: (_: unknown, adm: InpatientAdmission) => (
                  <Space>
                    <Button size="small" icon={<SwapOutlined />} onClick={() => setTransferTarget(adm)}>转床</Button>
                    <Button size="small" danger icon={<LogoutOutlined />} onClick={() => setDischargeTarget(adm)}>出院</Button>
                  </Space>
                ),
              },
            ]}
          />
        </Card>
      )}

      {tab === 'admit' && (
        <Card size="small" title={<Space><LoginOutlined /> 入院登记</Space>}>
          <Form form={form} layout="vertical" style={{ maxWidth: 720 }} initialValues={{ deposit: 2000 }}>
            <Form.Item label="选择患者" name="patientId" rules={[{ required: true, message: '请选择患者' }]}>
              <Select
                showSearch
                placeholder="选择患者（可先在患者档案建档）"
                optionFilterProp="label"
                options={patients.map((p) => ({
                  value: p.id,
                  label: `${p.name}（${p.idCard}）`,
                }))}
              />
            </Form.Item>
            <Row gutter={12}>
              <Col span={12}>
                <Form.Item label="科室" name="deptId" rules={[{ required: true, message: '请选择科室' }]}>
                  <Select
                    placeholder="选择科室"
                    onChange={(v: number) => onDeptChange(v)}
                    options={depts.map((d) => ({ value: d.id, label: d.name }))}
                  />
                </Form.Item>
              </Col>
              <Col span={12}>
                <Form.Item label="主管医生" name="doctorId" rules={[{ required: true, message: '请选择医生' }]}>
                  <Select
                    placeholder="选择主管医生"
                    options={doctors.map((d) => ({ value: d.id, label: `${d.name}（${d.title}）` }))}
                  />
                </Form.Item>
              </Col>
            </Row>
            <Form.Item label="分配床位" name="bedId" rules={[{ required: true, message: '请选择床位' }]}>
              <Select
                placeholder="仅显示空床"
                options={beds
                  .filter((b) => b.status === 'EMPTY')
                  .map((b) => ({ value: b.id, label: `${b.bedNo}（${b.wardName}/${b.deptName}）` }))}
              />
            </Form.Item>
            <Form.Item label="入院诊断" name="admissionDiagnosis" rules={[{ required: true, message: '请输入入院诊断' }]}>
              <Input.TextArea rows={2} placeholder="如：高血压病3级（极高危）" />
            </Form.Item>
            <Form.Item label="押金（元）" name="deposit">
              <InputNumber min={0} step={100} style={{ width: '100%' }} addonAfter="元" />
            </Form.Item>
            <Space>
              <Button type="primary" icon={<PlusOutlined />} loading={saving} onClick={onAdmit}>
                确认入院
              </Button>
              <Text type="secondary">入院后自动占用床位，押金记录在案。</Text>
            </Space>
          </Form>
        </Card>
      )}

      {/* 转床弹窗 */}
      <Modal
        title={`转床 · ${transferTarget?.patientName ?? ''}（当前床位 ${transferTarget?.bedNo ?? '-'}）`}
        open={!!transferTarget}
        footer={null}
        onCancel={() => setTransferTarget(null)}
        width={600}
      >
        <Alert type="info" showIcon message="选择一张空床，原床位将进入消毒状态。" style={{ marginBottom: 12 }} />
        {transferTarget && (
          <Space wrap>
            {beds.filter((b) => b.status === 'EMPTY').map((b) => (
              <Button key={b.id} onClick={() => onTransfer(b.id)}>
                {b.bedNo}（{b.wardName}）
              </Button>
            ))}
            {beds.filter((b) => b.status === 'EMPTY').length === 0 && (
              <Empty description="暂无空床，请先释放或消毒床位" />
            )}
          </Space>
        )}
      </Modal>

      {/* AI 康复与随访卡片 */}
      <Card
        size="small"
        style={{ marginTop: 16 }}
        title={
          <Space>
            <RobotOutlined style={{ color: '#722ed1' }} />
            <span>AI 康复计划 · 智能随访</span>
            <Tag color="purple">规则引擎 + 定时任务</Tag>
          </Space>
        }
        extra={
          <Button size="small" onClick={loadRehab} icon={<ReloadOutlined />}>
            刷新
          </Button>
        }
      >
        <Row gutter={16}>
          {/* 异常预警 */}
          <Col xs={24} md={8}>
            <Card size="small" type="inner" title={
              <Space>
                {abnormalAlerts.length > 0 && <Tag color="red">{abnormalAlerts.length}</Tag>}
                <span>🚨 异常预警</span>
              </Space>
            }>
              {abnormalAlerts.length === 0 ? (
                <div style={{ color: '#888', fontSize: 13 }}>暂无异常，所有患者随访反馈正常 ✅</div>
              ) : (
                <div style={{ maxHeight: 200, overflowY: 'auto' }}>
                  {abnormalAlerts.slice(0, 5).map((alert) => (
                    <div key={alert.id} style={{ padding: '6px 0', borderBottom: '1px solid #f0f0f0' }}>
                      <div>
                        <Tag color="red">异常</Tag>
                        <Text strong>患者#{alert.patientId}</Text>
                      </div>
                      <div style={{ fontSize: 12, color: '#555', marginTop: 4 }}>
                        反馈：{alert.patientResponse?.slice(0, 60)}...
                      </div>
                      {alert.abnormalKeywords && (
                        <div style={{ fontSize: 11, color: '#cf1322', marginTop: 2 }}>
                          关键词：{alert.abnormalKeywords}
                        </div>
                      )}
                    </div>
                  ))}
                </div>
              )}
            </Card>
          </Col>

          {/* 康复计划列表 */}
          <Col xs={24} md={8}>
            <Card size="small" type="inner" title={`📋 康复计划 (${rehabPlans.length})`}>
              {rehabPlans.length === 0 ? (
                <div style={{ color: '#888', fontSize: 13 }}>暂无康复计划，出院时自动生成 🤖</div>
              ) : (
                <div style={{ maxHeight: 200, overflowY: 'auto' }}>
                  {rehabPlans.slice(0, 5).map((p) => (
                    <div key={p.id} style={{ padding: '6px 0', borderBottom: '1px solid #f0f0f0' }}>
                      <div>
                        <Tag color="blue">{p.mode ?? 'rule_engine'}</Tag>
                        <Text strong>出院诊断</Text>
                      </div>
                      <div style={{ fontSize: 12, color: '#333', marginTop: 2 }}>
                        {p.dischargeDiagnosis?.slice(0, 40)}
                      </div>
                      <div style={{ fontSize: 11, color: '#888', marginTop: 2 }}>
                        复诊建议：{p.revisitDate ?? '-'}{p.revisitDept ? ` · ${p.revisitDept}` : ''}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </Card>
          </Col>

          {/* 随访任务 */}
          <Col xs={24} md={8}>
            <Card size="small" type="inner" title={
              <Space>
                <span>📨 随访任务 ({followupTasks.length})</span>
                {followupTasks.filter((t: any) => t.status === 'PENDING').length > 0 && (
                  <Tag color="orange">
                    {followupTasks.filter((t: any) => t.status === 'PENDING').length} 待发送
                  </Tag>
                )}
              </Space>
            }>
              {followupTasks.length === 0 ? (
                <div style={{ color: '#888', fontSize: 13 }}>暂无随访任务</div>
              ) : (
                <div style={{ maxHeight: 200, overflowY: 'auto' }}>
                  {followupTasks.slice(0, 6).map((t: any) => (
                    <div key={t.id} style={{ padding: '6px 0', borderBottom: '1px solid #f0f0f0' }}>
                      <div>
                        <Tag color={t.status === 'PENDING' ? 'orange' : t.status === 'EXECUTED' ? 'green' : 'default'}>
                          {t.status}
                        </Tag>
                        <Text strong>出院后第 {t.daysAfterDischarge} 天</Text>
                      </div>
                      <div style={{ fontSize: 12, color: '#555', marginTop: 2 }}>
                        计划时间：{t.scheduledTime?.replace('T', ' ')}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </Card>
          </Col>
        </Row>
        <Paragraph type="secondary" style={{ marginTop: 8, fontSize: 12 }}>
          💡 提示：患者办理出院时系统自动调用 AI 生成康复计划，并创建出院后 3/7/14/30 天四节点随访任务。定时任务每分钟扫描到期 PENDING 任务并"发送"消息（生产环境接入短信/微信）。患者反馈包含异常关键词（发热/疼痛/胸闷等）时自动生成红色预警。
        </Paragraph>
      </Card>

      {/* 出院弹窗 */}
      <Modal
        title={`出院办理 · ${dischargeTarget?.patientName ?? ''}`}
        open={!!dischargeTarget}
        okText="确认出院"
        cancelText="取消"
        onCancel={() => setDischargeTarget(null)}
        onOk={() => dischargeForm.submit()}
      >
        <Descriptions size="small" column={1} bordered style={{ marginBottom: 12 }}>
          <Descriptions.Item label="住院号">{dischargeTarget?.admissionNo}</Descriptions.Item>
          <Descriptions.Item label="入院诊断">{dischargeTarget?.admissionDiagnosis}</Descriptions.Item>
          <Descriptions.Item label="床位">{dischargeTarget?.bedNo}（{dischargeTarget?.wardName}）</Descriptions.Item>
        </Descriptions>
        <Form
          form={dischargeForm}
          layout="vertical"
          onFinish={onDischarge}
          initialValues={{ dischargeDiagnosis: dischargeTarget?.admissionDiagnosis }}
        >
          <Form.Item name="dischargeDiagnosis" label="出院诊断" rules={[{ required: true, message: '请输入出院诊断' }]}>
            <Input.TextArea rows={2} />
          </Form.Item>
          <Form.Item name="dischargeSummary" label="出院小结">
            <Input.TextArea rows={3} placeholder="诊疗经过、出院医嘱、复诊建议等" />
          </Form.Item>
        </Form>
      </Modal>
    </div>
  );
}
