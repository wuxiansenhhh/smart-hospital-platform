import {
  AlertOutlined,
  ApartmentOutlined,
  BankOutlined,
  BarChartOutlined,
  BookOutlined,
  DashboardOutlined,
  SafetyCertificateOutlined,
  DatabaseOutlined,
  FileSearchOutlined,
  GlobalOutlined,
  HeartOutlined,
  HomeOutlined,
  InboxOutlined,
  LogoutOutlined,
  MedicineBoxOutlined,
  SettingOutlined,
  SolutionOutlined,
  ThunderboltOutlined,
  UserOutlined,
  WalletOutlined,
} from '@ant-design/icons';
import { Avatar, Dropdown, Layout, Menu, Space, Tag } from 'antd';
import type { MenuProps } from 'antd';
import { useMemo } from 'react';
import { Outlet, useLocation, useNavigate } from 'react-router-dom';
import { currentUser, logout } from '../api/auth';
import type { Role } from '../api/types';

const { Sider, Header, Content } = Layout;

type MenuItem = Required<MenuProps>['items'][number];

interface NavItem {
  key: string;
  icon: React.ReactNode;
  label: string;
  roles: Role[];
}

/** 一级导航与角色授权 */
const navItems: NavItem[] = [
  { key: '/', icon: <DashboardOutlined />, label: '数据驾驶舱', roles: ['ADMIN', 'DOCTOR', 'NURSE', 'REGISTRAR', 'PHARMACIST', 'TECHNICIAN'] },
  { key: '/workstation', icon: <SolutionOutlined />, label: '医生工作台', roles: ['ADMIN', 'DOCTOR'] },
  { key: '/internet-hospital', icon: <GlobalOutlined />, label: '互联网医院', roles: ['ADMIN', 'DOCTOR', 'PHARMACIST'] },
  { key: '/registration', icon: <ApartmentOutlined />, label: '预约挂号', roles: ['ADMIN', 'REGISTRAR'] },
  { key: '/billing', icon: <WalletOutlined />, label: '收费工作站', roles: ['ADMIN', 'REGISTRAR'] },
  { key: '/pharmacy', icon: <MedicineBoxOutlined />, label: '药房工作站', roles: ['ADMIN', 'PHARMACIST'] },
  { key: '/drug-warehouse', icon: <DatabaseOutlined />, label: '药库管理', roles: ['ADMIN', 'PHARMACIST'] },
  { key: '/exam-station', icon: <FileSearchOutlined />, label: '医技工作站', roles: ['ADMIN', 'TECHNICIAN'] },
  { key: '/inpatient', icon: <HomeOutlined />, label: '住院管理', roles: ['ADMIN', 'DOCTOR', 'NURSE', 'REGISTRAR'] },
  { key: '/ward-station', icon: <HomeOutlined />, label: '护士工作站', roles: ['ADMIN', 'NURSE'] },
  { key: '/emergency', icon: <HeartOutlined />, label: '急诊科', roles: ['ADMIN', 'DOCTOR', 'NURSE'] },
  { key: '/operating-room', icon: <ThunderboltOutlined />, label: '手术麻醉', roles: ['ADMIN', 'DOCTOR', 'NURSE'] },
  { key: '/icu', icon: <AlertOutlined />, label: 'ICU 重症监护', roles: ['ADMIN', 'DOCTOR', 'NURSE'] },
  { key: '/supply', icon: <InboxOutlined />, label: '物资耗材 SPD', roles: ['ADMIN', 'PHARMACIST', 'NURSE'] },
  { key: '/patients', icon: <UserOutlined />, label: '患者档案', roles: ['ADMIN', 'DOCTOR', 'NURSE', 'REGISTRAR'] },
  { key: '/patient-360', icon: <UserOutlined />, label: '患者 360', roles: ['ADMIN', 'DOCTOR', 'NURSE', 'REGISTRAR'] },
  { key: '/analytics', icon: <BarChartOutlined />, label: '运营决策分析', roles: ['ADMIN'] },
  { key: '/knowledge', icon: <BookOutlined />, label: '知识库 RAG', roles: ['ADMIN', 'DOCTOR', 'NURSE'] },
  { key: '/nl-query', icon: <BarChartOutlined />, label: '智能数据分析', roles: ['ADMIN', 'DOCTOR'] },
  { key: '/data-governance', icon: <SafetyCertificateOutlined />, label: '数据治理中心', roles: ['ADMIN'] },
  { key: '/digital-twin', icon: <BankOutlined />, label: '数字孪生医院', roles: ['ADMIN', 'DOCTOR'] },
  { key: '/system', icon: <SettingOutlined />, label: '系统管理', roles: ['ADMIN'] },
];

const roleText: Record<Role, string> = {
  ADMIN: '系统管理员',
  DOCTOR: '医生',
  NURSE: '护士',
  REGISTRAR: '挂号收费员',
  PHARMACIST: '药师',
  TECHNICIAN: '医技技师',
  PATIENT: '患者',
};

/**
 * 主框架：按角色显示菜单 + 顶部用户信息 + 退出登录。
 */
export default function MainLayout() {
  const navigate = useNavigate();
  const location = useLocation();
  const user = currentUser();

  const menus = useMemo<MenuItem[]>(
    () =>
      navItems
        .filter((it) => user && it.roles.includes(user.role))
        .map(({ key, icon, label }) => ({ key, icon, label })),
    [user],
  );

  const onLogout = () => {
    logout();
    navigate('/login', { replace: true });
  };

  const userMenu: MenuProps = {
    items: [
      { key: 'logout', icon: <LogoutOutlined />, label: '退出登录', onClick: onLogout },
    ],
  };

  // 无权访问当前路径时回退首页
  const allowedKeys = menus.map((m) => String(m?.key));
  const activeKey =
    location.pathname === '/' || allowedKeys.includes(location.pathname)
      ? location.pathname
      : '/';

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Sider breakpoint="lg" collapsible>
        <div
          style={{
            height: 56,
            margin: 12,
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            color: '#fff',
            fontSize: 18,
            fontWeight: 700,
            letterSpacing: 2,
          }}
        >
          智慧医院
        </div>
        <Menu
          theme="dark"
          mode="inline"
          selectedKeys={[activeKey]}
          items={menus}
          onClick={({ key }) => navigate(key)}
        />
      </Sider>
      <Layout>
        <Header
          style={{
            background: '#fff',
            padding: '0 24px',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
          }}
        >
          <Space>
            <strong>省级智慧医院信息系统</strong>
            <Tag color="blue">HIS · EMR · LIS/PACS · AI</Tag>
          </Space>
          <Dropdown menu={userMenu}>
            <Space style={{ cursor: 'pointer' }}>
              <Avatar style={{ background: '#1677ff' }} icon={<UserOutlined />} />
              <span>
                {user?.name ?? '未登录'}
                {user && (
                  <Tag style={{ marginLeft: 8 }} color="geekblue">
                    {roleText[user.role]}
                  </Tag>
                )}
              </span>
            </Space>
          </Dropdown>
        </Header>
        <Content
          style={{
            margin: 24,
            padding: 24,
            background: '#fff',
            borderRadius: 8,
            minHeight: 280,
            overflow: 'auto',
          }}
        >
          <Outlet />
        </Content>
      </Layout>
    </Layout>
  );
}
