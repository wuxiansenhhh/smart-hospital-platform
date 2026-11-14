import { PlusOutlined, ReloadOutlined } from '@ant-design/icons';
import {
  Alert,
  Button,
  DatePicker,
  Form,
  Input,
  InputNumber,
  Modal,
  Popconfirm,
  Radio,
  Select,
  Space,
  Spin,
  Table,
  Tabs,
  Tag,
  Typography,
  message,
} from 'antd';
import dayjs, { Dayjs } from 'dayjs';
import { useCallback, useEffect, useState } from 'react';
import {
  createDepartment,
  createDoctor,
  createUser,
  generateSchedules,
  listAllDepartments,
  listAllDoctors,
  listSchedulesByDate,
  listUsers,
  resetPassword,
  toggleDepartment,
  toggleUser,
} from '../api/admin';
import type { Department, Doctor, Role, ScheduleVO, UserVO } from '../api/types';

const { Text } = Typography;

const roleMeta: Record<Role, { label: string; color: string }> = {
  ADMIN: { label: '管理员', color: 'magenta' },
  DOCTOR: { label: '医生', color: 'blue' },
  NURSE: { label: '护士', color: 'green' },
  REGISTRAR: { label: '挂号收费', color: 'orange' },
  PHARMACIST: { label: '药师', color: 'purple' },
  TECHNICIAN: { label: '医技', color: 'cyan' },
  PATIENT: { label: '患者', color: 'gold' },
};

const titleOptions = ['主任医师', '副主任医师', '主治医师', '住院医师'];

type DeptMap = Record<number, Department>;

export default function SystemAdmin() {
  const [users, setUsers] = useState<UserVO[]>([]);
  const [departments, setDepartments] = useState<Department[]>([]);
  const [doctors, setDoctors] = useState<Doctor[]>([]);
  const [schedules, setSchedules] = useState<ScheduleVO[]>([]);
  const [schedDate, setSchedDate] = useState<Dayjs>(dayjs());
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [userModal, setUserModal] = useState(false);
  const [deptModal, setDeptModal] = useState(false);
  const [doctorModal, setDoctorModal] = useState(false);
  const [schedModal, setSchedModal] = useState(false);

  const [userForm] = Form.useForm();
  const [deptForm] = Form.useForm();
  const [doctorForm] = Form.useForm();
  const [schedForm] = Form.useForm();
  const watchRole: Role = Form.useWatch('role', userForm) ?? 'DOCTOR';

  const loadAll = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [us, ds, drs] = await Promise.all([listUsers(), listAllDepartments(), listAllDoctors()]);
      setUsers(us);
      setDepartments(ds);
      setDoctors(drs);
      const sch = await listSchedulesByDate(dayjs().format('YYYY-MM-DD'));
      setSchedules(sch);
    } catch (e) {
      setError(e instanceof Error ? e.message : '加载失败');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  const deptMap: DeptMap = Object.fromEntries(departments.map((d) => [d.id, d]));
  const doctorName = (id: number) => doctors.find((d) => d.id === id)?.name ?? `医生#${id}`;

  const refreshSchedules = async (date: Dayjs) => {
    const sch = await listSchedulesByDate(date.format('YYYY-MM-DD'));
    setSchedules(sch);
  };

  // ---------- 用户操作 ----------

  const submitUser = async () => {
    const v = await userForm.validateFields();
    await createUser(v);
    message.success('用户已创建');
    setUserModal(false);
    userForm.resetFields();
    setUsers(await listUsers());
  };

  const submitDept = async () => {
    const v = await deptForm.validateFields();
    await createDepartment(v);
    message.success('科室已创建');
    setDeptModal(false);
    deptForm.resetFields();
    setDepartments(await listAllDepartments());
  };

  const submitDoctor = async () => {
    const v = await doctorForm.validateFields();
    await createDoctor({ ...v, gender: v.gender ?? 1 });
    message.success('医生已创建');
    setDoctorModal(false);
    doctorForm.resetFields();
    setDoctors(await listAllDoctors());
  };

  const submitSched = async () => {
    const v = await schedForm.validateFields();
    const created = await generateSchedules(v);
    message.success(`已生成 ${created} 条号源`);
    setSchedModal(false);
    schedForm.resetFields();
    refreshSchedules(schedDate);
  };

  const userColumns = [
    { title: 'ID', dataIndex: 'id', width: 60 },
    { title: '用户名', dataIndex: 'username' },
    { title: '姓名', dataIndex: 'name' },
    {
      title: '角色',
      dataIndex: 'role',
      render: (r: Role) => <Tag color={roleMeta[r]?.color}>{roleMeta[r]?.label ?? r}</Tag>,
    },
    { title: '关联医生ID', dataIndex: 'doctorId', render: (v: number | null) => v ?? '—' },
    {
      title: '状态',
      dataIndex: 'status',
      render: (s: number) => (s === 1 ? <Tag color="green">启用</Tag> : <Tag color="red">停用</Tag>),
    },
    { title: '创建时间', dataIndex: 'createdAt', render: (v: string) => v?.slice(0, 19).replace('T', ' ') },
    {
      title: '操作',
      render: (_: unknown, u: UserVO) => (
        <Space>
          <Popconfirm
            title={u.status === 1 ? '确认停用该账号？' : '确认启用该账号？'}
            onConfirm={async () => {
              await toggleUser(u.id);
              message.success('已更新');
              setUsers(await listUsers());
            }}
          >
            <Button size="small" type={u.status === 1 ? 'default' : 'primary'}>
              {u.status === 1 ? '停用' : '启用'}
            </Button>
          </Popconfirm>
          <Popconfirm title="确认重置密码为 123456？" onConfirm={async () => {
            await resetPassword(u.id);
            message.success('密码已重置为 123456');
          }}>
            <Button size="small">重置密码</Button>
          </Popconfirm>
        </Space>
      ),
    },
  ];

  const deptColumns = [
    { title: '编码', dataIndex: 'code', width: 90 },
    { title: '名称', dataIndex: 'name' },
    { title: '分类', dataIndex: 'category' },
    { title: '位置', dataIndex: 'location' },
    {
      title: '状态',
      dataIndex: 'status',
      render: (s: number) => (s === 1 ? <Tag color="green">启用</Tag> : <Tag color="red">停用</Tag>),
    },
    {
      title: '操作',
      render: (_: unknown, d: Department) => (
        <Popconfirm
          title={d.status === 1 ? '确认停用该科室？' : '确认启用该科室？'}
          onConfirm={async () => {
            await toggleDepartment(d.id);
            message.success('已更新');
            setDepartments(await listAllDepartments());
          }}
        >
          <Button size="small" type={d.status === 1 ? 'default' : 'primary'}>
            {d.status === 1 ? '停用' : '启用'}
          </Button>
        </Popconfirm>
      ),
    },
  ];

  const doctorColumns = [
    { title: 'ID', dataIndex: 'id', width: 60 },
    { title: '姓名', dataIndex: 'name' },
    { title: '职称', dataIndex: 'title' },
    { title: '所属科室', dataIndex: 'deptId', render: (id: number) => deptMap[id]?.name ?? `#${id}` },
    { title: '性别', dataIndex: 'gender', render: (g: number) => (g === 2 ? '女' : '男') },
    {
      title: '状态',
      dataIndex: 'status',
      render: (s: number) => (s === 1 ? <Tag color="green">执业中</Tag> : <Tag>停诊</Tag>),
    },
  ];

  const schedColumns = [
    { title: '医生', dataIndex: 'doctorId', render: doctorName },
    { title: '科室', dataIndex: 'deptId', render: (id: number) => deptMap[id]?.name ?? `#${id}` },
    {
      title: '时段',
      dataIndex: 'timeSlot',
      render: (s: string) => (s === 'MORNING' ? <Tag color="orange">上午</Tag> : <Tag color="geekblue">下午</Tag>),
    },
    { title: '总号源', dataIndex: 'totalQuota' },
    { title: '已约', dataIndex: 'bookedCount' },
    {
      title: '剩余',
      render: (_: unknown, s: ScheduleVO) => (
        <Text type={s.available <= 0 ? 'danger' : undefined}>{s.available}</Text>
      ),
    },
    { title: '挂号费', dataIndex: 'fee', render: (f: number) => `¥${Number(f).toFixed(2)}` },
  ];

  if (loading) {
    return <div style={{ textAlign: 'center', padding: 64 }}><Spin size="large" /></div>;
  }

  return (
    <div>
      <h2 style={{ marginTop: 0 }}>系统管理
        <Text type="secondary" style={{ fontSize: 13, marginLeft: 12, fontWeight: 400 }}>
          用户 / 科室 / 医生 / 排班
        </Text>
      </h2>
      {error && <Alert type="error" showIcon message={error} style={{ marginBottom: 16 }} />}

      <Tabs
        items={[
          {
            key: 'users',
            label: '用户管理',
            children: (
              <>
                <Space style={{ marginBottom: 12 }}>
                  <Button type="primary" icon={<PlusOutlined />} onClick={() => { userForm.resetFields(); userForm.setFieldsValue({ role: 'DOCTOR', password: '' }); setUserModal(true); }}>
                    新建用户
                  </Button>
                  <Button icon={<ReloadOutlined />} onClick={() => loadAll()}>刷新</Button>
                </Space>
                <Table rowKey="id" size="small" columns={userColumns} dataSource={users} pagination={{ pageSize: 10 }} />
              </>
            ),
          },
          {
            key: 'departments',
            label: '科室管理',
            children: (
              <>
                <Space style={{ marginBottom: 12 }}>
                  <Button type="primary" icon={<PlusOutlined />} onClick={() => { deptForm.resetFields(); setDeptModal(true); }}>
                    新建科室
                  </Button>
                </Space>
                <Table rowKey="id" size="small" columns={deptColumns} dataSource={departments} pagination={false} />
              </>
            ),
          },
          {
            key: 'doctors',
            label: '医生管理',
            children: (
              <>
                <Space style={{ marginBottom: 12 }}>
                  <Button type="primary" icon={<PlusOutlined />} onClick={() => { doctorForm.resetFields(); setDoctorModal(true); }}>
                    新建医生
                  </Button>
                </Space>
                <Table rowKey="id" size="small" columns={doctorColumns} dataSource={doctors} pagination={{ pageSize: 10 }} />
              </>
            ),
          },
          {
            key: 'schedules',
            label: '排班管理',
            children: (
              <>
                <Space style={{ marginBottom: 12 }} wrap>
                  <DatePicker
                    value={schedDate}
                    allowClear={false}
                    onChange={(d) => { if (d) { setSchedDate(d); refreshSchedules(d); } }}
                  />
                  <Button type="primary" icon={<PlusOutlined />} onClick={() => { schedForm.resetFields(); setSchedModal(true); }}>
                    生成排班
                  </Button>
                  <Text type="secondary">为医生批量生成未来 N 天上午/下午号源（已有排班自动跳过）</Text>
                </Space>
                <Table rowKey="id" size="small" columns={schedColumns} dataSource={schedules} pagination={{ pageSize: 10 }} />
              </>
            ),
          },
        ]}
      />

      {/* 新建用户 */}
      <Modal title="新建用户" open={userModal} onOk={submitUser} onCancel={() => setUserModal(false)} destroyOnClose>
        <Form form={userForm} layout="vertical">
          <Form.Item name="username" label="用户名（登录账号）" rules={[{ required: true, message: '请输入用户名' }]}>
            <Input placeholder="如 doctor3" />
          </Form.Item>
          <Form.Item name="name" label="姓名">
            <Input placeholder="如 张三" />
          </Form.Item>
          <Form.Item name="role" label="角色" rules={[{ required: true }]}>
            <Select
              options={Object.entries(roleMeta).map(([value, m]) => ({ value, label: `${m.label}（${value}）` }))}
            />
          </Form.Item>
          {watchRole === 'DOCTOR' && (
            <Form.Item name="doctorId" label="关联医生（用于医生工作台身份）">
              <Select allowClear placeholder="选择医生" options={doctors.map((d) => ({ value: d.id, label: `${d.name}（${deptMap[d.deptId]?.name ?? d.deptId}）` }))} />
            </Form.Item>
          )}
          <Form.Item name="password" label="初始密码（留空默认 123456）">
            <Input.Password placeholder="123456" />
          </Form.Item>
        </Form>
      </Modal>

      {/* 新建科室 */}
      <Modal title="新建科室" open={deptModal} onOk={submitDept} onCancel={() => setDeptModal(false)} destroyOnClose>
        <Form form={deptForm} layout="vertical">
          <Form.Item name="code" label="科室编码" rules={[{ required: true, message: '请输入编码，如 CARDIO2' }]}>
            <Input placeholder="CARDIO2" />
          </Form.Item>
          <Form.Item name="name" label="科室名称" rules={[{ required: true, message: '请输入名称' }]}>
            <Input placeholder="心血管内科二病区" />
          </Form.Item>
          <Form.Item name="category" label="分类">
            <Input placeholder="内科 / 外科 / 医技 ..." />
          </Form.Item>
          <Form.Item name="location" label="门诊位置">
            <Input placeholder="门诊楼 3 层东区" />
          </Form.Item>
          <Form.Item name="intro" label="简介">
            <Input.TextArea rows={2} />
          </Form.Item>
        </Form>
      </Modal>

      {/* 新建医生 */}
      <Modal title="新建医生" open={doctorModal} onOk={submitDoctor} onCancel={() => setDoctorModal(false)} destroyOnClose>
        <Form form={doctorForm} layout="vertical">
          <Form.Item name="deptId" label="所属科室" rules={[{ required: true, message: '请选择科室' }]}>
            <Select options={departments.map((d) => ({ value: d.id, label: d.name }))} placeholder="选择科室" />
          </Form.Item>
          <Form.Item name="name" label="姓名" rules={[{ required: true, message: '请输入姓名' }]}>
            <Input />
          </Form.Item>
          <Form.Item name="title" label="职称" initialValue="主治医师">
            <Select options={titleOptions.map((t) => ({ value: t, label: t }))} />
          </Form.Item>
          <Form.Item name="gender" label="性别" initialValue={1}>
            <Radio.Group options={[{ value: 1, label: '男' }, { value: 2, label: '女' }]} optionType="button" />
          </Form.Item>
          <Form.Item name="intro" label="简介">
            <Input.TextArea rows={2} />
          </Form.Item>
        </Form>
      </Modal>

      {/* 生成排班 */}
      <Modal title="批量生成排班号源" open={schedModal} onOk={submitSched} onCancel={() => setSchedModal(false)} destroyOnClose>
        <Form form={schedForm} layout="vertical" initialValues={{ days: 7, quota: 20, fee: 50 }}>
          <Form.Item name="doctorId" label="医生" rules={[{ required: true, message: '请选择医生' }]}>
            <Select showSearch optionFilterProp="label" options={doctors.map((d) => ({ value: d.id, label: `${d.name}（${deptMap[d.deptId]?.name ?? d.deptId}）` }))} placeholder="选择医生" />
          </Form.Item>
          <Form.Item name="days" label="生成天数（今天起）" rules={[{ required: true }]}>
            <InputNumber min={1} max={30} style={{ width: '100%' }} />
          </Form.Item>
          <Form.Item name="quota" label="每时段号源量" rules={[{ required: true }]}>
            <InputNumber min={1} max={100} style={{ width: '100%' }} />
          </Form.Item>
          <Form.Item name="fee" label="挂号费（元）" rules={[{ required: true }]}>
            <InputNumber min={0} style={{ width: '100%' }} />
          </Form.Item>
        </Form>
      </Modal>
    </div>
  );
}
