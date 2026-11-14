import { PlusOutlined, SearchOutlined } from '@ant-design/icons';
import {
  Alert,
  Button,
  Card,
  Form,
  Input,
  message,
  Modal,
  Radio,
  Space,
  Table,
  Tag,
  Typography,
} from 'antd';
import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from '../api/client';
import { searchPatients } from '../api/his';
import type { Patient } from '../api/types';

const { Title, Text } = Typography;

/**
 * 患者档案管理：建档（身份证号幂等）、搜索、进入患者360。
 */
export default function Patients() {
  const nav = useNavigate();
  const [list, setList] = useState<Patient[]>([]);
  const [live, setLive] = useState(false);
  const [loading, setLoading] = useState(true);
  const [keyword, setKeyword] = useState('');

  const [createOpen, setCreateOpen] = useState(false);
  const [saving, setSaving] = useState(false);
  const [form] = Form.useForm();

  const load = useCallback(async (kw?: string) => {
    setLoading(true);
    try {
      const data = await searchPatients(kw);
      setList(data);
      setLive(true);
    } catch {
      setList([]);
      setLive(false);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const onCreate = async () => {
    try {
      const values = await form.validateFields();
      setSaving(true);
      await api.post<Patient>('/patients', values);
      message.success(`建档成功：${values.name}`);
      setCreateOpen(false);
      form.resetFields();
      load(keyword.trim() || undefined);
    } catch (e) {
      if (e && typeof e === 'object' && 'errorFields' in e) return;
      message.error(e instanceof Error ? e.message : '建档失败');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div>
      <Title level={3} style={{ marginTop: 0 }}>
        患者档案（EMPI 主索引）
      </Title>
      {!live && (
        <Alert
          type="warning"
          showIcon
          message="后端未连接；启动后端后自动加载真实患者档案。"
          style={{ marginBottom: 16 }}
        />
      )}

      <Card
        size="small"
        extra={
          <Space>
            <Space.Compact>
              <Input
                placeholder="姓名 / 身份证号"
                value={keyword}
                onChange={(e) => setKeyword(e.target.value)}
                onPressEnter={() => load(keyword.trim() || undefined)}
                allowClear
              />
              <Button icon={<SearchOutlined />} onClick={() => load(keyword.trim() || undefined)}>
                搜索
              </Button>
            </Space.Compact>
            <Button type="primary" icon={<PlusOutlined />} onClick={() => setCreateOpen(true)}>
              患者建档
            </Button>
          </Space>
        }
      >
        <Table
          rowKey="id"
          size="small"
          loading={loading}
          dataSource={list}
          pagination={{ pageSize: 10, showTotal: (t) => `共 ${t} 条` }}
          columns={[
            { title: 'ID', dataIndex: 'id', key: 'id', width: 70 },
            { title: '姓名', dataIndex: 'name', key: 'name' },
            {
              title: '性别',
              dataIndex: 'gender',
              key: 'gender',
              width: 70,
              render: (g: number) => (g === 1 ? '男' : '女'),
            },
            {
              title: '身份证号（脱敏）',
              dataIndex: 'idCard',
              key: 'idCard',
              render: (v: string) => <Text code>{v}</Text>,
            },
            {
              title: '手机号（脱敏）',
              dataIndex: 'phone',
              key: 'phone',
              render: (v: string) => <Text code>{v}</Text>,
            },
            { title: '出生日期', dataIndex: 'birthDate', key: 'birth', render: (v?: string | null) => v ?? '-' },
            { title: '建档时间', dataIndex: 'createdAt', key: 'created', render: (v: string) => (v ?? '').slice(0, 19).replace('T', ' ') },
            {
              title: '操作',
              key: 'action',
              render: (_: unknown, p: Patient) => (
                <Space>
                  <Button size="small" type="link" onClick={() => nav(`/patient-360?patientId=${p.id}`)}>
                    患者360
                  </Button>
                </Space>
              ),
            },
          ]}
          locale={{ emptyText: '暂无患者档案，请先建档或检查后端连接' }}
        />
        <Space style={{ marginTop: 8 }}>
          <Tag color="blue">EMPI 全局唯一主索引</Tag>
          <Tag color="blue">身份证号幂等建档</Tag>
          <Tag color="blue">敏感信息按权限脱敏</Tag>
        </Space>
      </Card>

      <Modal
        title="患者建档"
        open={createOpen}
        okText="保存建档"
        cancelText="取消"
        confirmLoading={saving}
        onOk={onCreate}
        onCancel={() => setCreateOpen(false)}
        destroyOnClose
      >
        <Form form={form} layout="vertical" initialValues={{ gender: 1 }}>
          <Form.Item
            name="name"
            label="姓名"
            rules={[{ required: true, message: '请输入姓名' }]}
          >
            <Input placeholder="患者姓名" />
          </Form.Item>
          <Form.Item name="gender" label="性别">
            <Radio.Group>
              <Radio value={1}>男</Radio>
              <Radio value={2}>女</Radio>
            </Radio.Group>
          </Form.Item>
          <Form.Item
            name="idCard"
            label="身份证号"
            rules={[
              { required: true, message: '请输入身份证号' },
              { len: 18, message: '身份证号须为18位' },
            ]}
          >
            <Input placeholder="18 位身份证号（作为唯一索引）" maxLength={18} />
          </Form.Item>
          <Form.Item
            name="phone"
            label="手机号"
            rules={[{ required: true, message: '请输入手机号' }]}
          >
            <Input placeholder="11 位手机号" maxLength={11} />
          </Form.Item>
          <Form.Item name="address" label="住址">
            <Input placeholder="现居住地址（选填）" />
          </Form.Item>
          <Text type="secondary" style={{ fontSize: 12 }}>
            已存在相同身份证号时自动复用既有档案（幂等）；出生日期由身份证号自动解析。
          </Text>
        </Form>
      </Modal>
    </div>
  );
}
