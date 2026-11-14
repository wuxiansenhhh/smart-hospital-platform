import { LockOutlined, SafetyCertificateOutlined, UserOutlined } from '@ant-design/icons';
import { Button, Card, Form, Input, message, Tabs, Typography } from 'antd';
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { login } from '../api/auth';
import type { Role } from '../api/types';

const { Text, Title } = Typography;

interface DemoAccount {
  username: string;
  role: string;
  desc: string;
}

/** 各角色登录后的默认落地页 */
export const roleHome: Record<Role, string> = {
  ADMIN: '/',
  DOCTOR: '/workstation',
  NURSE: '/ward-station',
  REGISTRAR: '/registration',
  PHARMACIST: '/pharmacy',
  TECHNICIAN: '/exam-station',
  PATIENT: '/patient',
};

/** 演示账号（与后端 DataSeeder 一致） */
const demoAccounts: DemoAccount[] = [
  { username: 'admin', role: '管理员', desc: '全院功能' },
  { username: 'doctor1', role: '医生', desc: '门诊工作台' },
  { username: 'nurse1', role: '护士', desc: '护理站' },
  { username: 'reg1', role: '挂号收费员', desc: '挂号 / 收费' },
  { username: 'pharm1', role: '药师', desc: '药房发药' },
  { username: 'tech1', role: '医技技师', desc: '检查检验报告' },
  { username: 'patient1', role: '患者', desc: '移动端 · 预约/报告/处方' },
];

/**
 * 登录页：真实调用后端认证接口，令牌存 localStorage。
 */
export default function Login() {
  const nav = useNavigate();
  const [loading, setLoading] = useState(false);

  const onFinish = async (values: { username: string; password: string }) => {
    setLoading(true);
    try {
      const user = await login(values.username, values.password);
      message.success(`欢迎，${user.name}（${user.role}）`);
      nav(roleHome[user.role as Role] ?? '/', { replace: true });
    } catch (e) {
      message.error(e instanceof Error ? e.message : '登录失败');
    } finally {
      setLoading(false);
    }
  };

  const quickFill = (username: string) => {
    return onFinish({ username, password: '123456' });
  };

  return (
    <div
      style={{
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
        minHeight: '100vh',
        background: 'linear-gradient(135deg,#1677ff 0%,#13c2c2 100%)',
        padding: 16,
      }}
    >
      <div style={{ width: 860, maxWidth: '100%' }}>
        <div style={{ textAlign: 'center', color: '#fff', marginBottom: 24 }}>
          <SafetyCertificateOutlined style={{ fontSize: 42 }} />
          <Title level={2} style={{ color: '#fff', margin: '8px 0 4px' }}>
            省级智慧医院信息系统
          </Title>
          <Text style={{ color: 'rgba(255,255,255,0.85)' }}>
            Provincial Smart Hospital Information System · HIS / EMR / LIS / PACS / AI
          </Text>
        </div>

        <Card style={{ boxShadow: '0 8px 24px rgba(0,0,0,0.15)' }}>
          <Tabs
            items={[
              {
                key: 'login',
                label: '账号登录',
                children: (
                  <Form
                    layout="vertical"
                    onFinish={onFinish}
                    initialValues={{ username: '', password: '' }}
                    size="large"
                  >
                    <Form.Item
                      name="username"
                      label="用户名"
                      rules={[{ required: true, message: '请输入用户名' }]}
                    >
                      <Input prefix={<UserOutlined />} placeholder="工号 / 用户名" autoFocus />
                    </Form.Item>
                    <Form.Item
                      name="password"
                      label="密码"
                      rules={[{ required: true, message: '请输入密码' }]}
                    >
                      <Input.Password prefix={<LockOutlined />} placeholder="密码" />
                    </Form.Item>
                    <Button type="primary" htmlType="submit" block loading={loading}>
                      登 录
                    </Button>
                    <Text
                      type="secondary"
                      style={{ display: 'block', marginTop: 12, fontSize: 12 }}
                    >
                      登录即代表同意《医院信息系统使用规范》；所有操作均记录审计日志。
                    </Text>
                  </Form>
                ),
              },
              {
                key: 'demo',
                label: '演示账号',
                children: (
                  <div>
                    <Text type="secondary">
                      以下账号由系统初始化生成，密码均为 <Text code>123456</Text>，点击快速登录：
                    </Text>
                    <div style={{ marginTop: 12 }}>
                      {demoAccounts.map((a) => (
                        <Button
                          key={a.username}
                          block
                          style={{ marginBottom: 8, textAlign: 'left' }}
                          onClick={() => quickFill(a.username)}
                        >
                          <Text strong>{a.role}</Text>
                          <Text type="secondary">（{a.username}）· {a.desc}</Text>
                        </Button>
                      ))}
                    </div>
                  </div>
                ),
              },
            ]}
          />
        </Card>

        <div style={{ textAlign: 'center', color: 'rgba(255,255,255,0.75)', marginTop: 16, fontSize: 12 }}>
          © 2026 省级智慧医院信息系统 · 等保三级 · 数据脱敏 · 全程审计
        </div>
      </div>
    </div>
  );
}
